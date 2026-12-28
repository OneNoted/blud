#pragma once
#include <math.h>
#include <stdbool.h>
#include <stdint.h>
#include <string.h>

#define FLOW_LAG_NS    4000000uLL
#define FLOW_AHEAD_NS  8000000uLL
#define FLOW_SPAN_NS   50000000uLL
#define FLOW_STILL_NS  45000000uLL
#define FLOW_NEW_NS    150000000uLL
#define FLOW_FLICK_NS  250000000uLL
#define FLOW_TAU       0.325
#define FLOW_DRAG      60.0
#define FLOW_LEAST     80.0
#define FLOW_MOST      12000.0
#define FLOW_POINTS    24u
#define FLOW_WHEEL     22.4
#define FLOW_NOTCH     8.4

typedef struct { uint64_t t; double x, y; } FlowPoint;

typedef struct {
    FlowPoint at[FLOW_POINTS];
    uint32_t  n;
    uint32_t  mods;
    int64_t   skew;
    uint64_t  begun, told;
    double    out_x, out_y;
    bool      coasting, lifted, at_once;
    uint64_t  from;
    double    base_x, base_y, way_x, way_y, speed;
    double    kept_x, kept_y;
    bool      turning;
    double    gap[2], pace[2], rest[2];
} ScrollFlow;

static inline double flow_distance(double speed, double t) {
    return (speed + FLOW_DRAG) * FLOW_TAU * (1.0 - exp(-t / FLOW_TAU)) - FLOW_DRAG * t;
}

static inline double flow_length(double speed) { return FLOW_TAU * log((speed + FLOW_DRAG) / FLOW_DRAG); }

static inline double flow_speed(const ScrollFlow *f, uint64_t now) {
    if (!f->coasting || now <= f->from) return f->coasting ? f->speed : 0.0;
    double v = (f->speed + FLOW_DRAG) * exp(-(double)(now - f->from) / 1e9 / FLOW_TAU) - FLOW_DRAG;
    return v > 0.0 ? v : 0.0;
}

static inline void flow_stop(ScrollFlow *f) {
    bool at_once = f->at_once;
    memset(f, 0, sizeof(*f));
    f->at_once = at_once;
}

static inline bool flow_busy(const ScrollFlow *f) {
    if (f->coasting || f->turning) return true;
    if (f->n == 0u) return false;
    return fabs(f->at[f->n - 1u].x - f->out_x) >= 0.0625 || fabs(f->at[f->n - 1u].y - f->out_y) >= 0.0625;
}

static inline uint64_t flow_time(ScrollFlow *f, uint32_t ms, uint64_t now) {
    int64_t gap = (int64_t)now - (int64_t)ms * 1000000;
    if (f->n == 0u || gap < f->skew) f->skew = gap;
    return (uint64_t)((int64_t)ms * 1000000 + f->skew);
}

static inline void flow_feed(ScrollFlow *f, uint32_t ms, uint64_t now, double dx, double dy, uint32_t mods) {
    if (f->turning) flow_stop(f);
    if (f->coasting) {
        double v = flow_speed(f, now), kx = f->way_x * v, ky = f->way_y * v;
        flow_stop(f);
        f->kept_x = kx;
        f->kept_y = ky;
    } else if (f->n > 0u && (f->lifted || now > f->at[f->n - 1u].t + FLOW_NEW_NS)) {
        dx += f->at[f->n - 1u].x - f->out_x;
        dy += f->at[f->n - 1u].y - f->out_y;
        flow_stop(f);
    }
    uint64_t t = flow_time(f, ms, now);
    if (f->n == 0u) {
        f->begun = t;
        f->mods = mods;
        f->at[f->n++] = (FlowPoint){ t - FLOW_AHEAD_NS, 0.0, 0.0 };
        f->at[f->n++] = (FlowPoint){ t, dx, dy };
        return;
    }
    FlowPoint last = f->at[f->n - 1u];
    if (t <= last.t) {
        f->at[f->n - 1u].x += dx;
        f->at[f->n - 1u].y += dy;
        return;
    }
    if (f->n == FLOW_POINTS) {
        memmove(f->at, f->at + 1, (FLOW_POINTS - 1u) * sizeof(FlowPoint));
        f->n--;
    }
    f->at[f->n++] = (FlowPoint){ t, last.x + dx, last.y + dy };
}

static inline FlowPoint flow_where(const ScrollFlow *f, uint64_t now) {
    FlowPoint last = f->at[f->n - 1u];
    if (f->n < 2u || f->lifted) return last;
    uint64_t when = now > FLOW_LAG_NS ? now - FLOW_LAG_NS : 0u;
    if (when >= last.t) {
        FlowPoint prev = f->at[f->n - 2u];
        uint64_t gap = last.t - prev.t, late = when - last.t;
        if (late > gap + FLOW_LAG_NS || gap > FLOW_STILL_NS) return last;
        uint64_t most = gap / 2u < FLOW_AHEAD_NS ? gap / 2u : FLOW_AHEAD_NS;
        double k = (double)(late < most ? late : most) / (double)gap;
        return (FlowPoint){ when, last.x + (last.x - prev.x) * k, last.y + (last.y - prev.y) * k };
    }
    for (uint32_t i = f->n - 1u; i > 0u; i--) {
        FlowPoint a = f->at[i - 1u], b = f->at[i];
        if (when < a.t) continue;
        double k = (double)(when - a.t) / (double)(b.t - a.t);
        return (FlowPoint){ when, a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k };
    }
    return f->at[0];
}

static inline void flow_lift(ScrollFlow *f, uint32_t ms, uint64_t now, bool coasts) {
    if (f->coasting || f->n == 0u) return;
    f->lifted = true;
    uint64_t t = flow_time(f, ms, now);
    FlowPoint last = f->at[f->n - 1u], first = last;
    for (uint32_t i = f->n; i-- > 0u && f->at[i].t + FLOW_SPAN_NS >= last.t;) first = f->at[i];
    double span = (double)(last.t - first.t) / 1e9;
    if (!coasts || span < 0.008 || t > last.t + FLOW_STILL_NS) return;
    double vx = (last.x - first.x) / span, vy = (last.y - first.y) / span;
    if (fabs(vx) < fabs(vy) * 0.4) vx = 0.0;
    if (fabs(vy) < fabs(vx) * 0.4) vy = 0.0;
    double v = hypot(vx, vy);
    if (v < FLOW_LEAST) return;
    double kept = hypot(f->kept_x, f->kept_y);
    if (kept > 0.0 && t < f->begun + FLOW_FLICK_NS && (vx * f->kept_x + vy * f->kept_y) > 0.9 * v * kept) v += kept;
    f->way_x = vx / hypot(vx, vy);
    f->way_y = vy / hypot(vx, vy);
    f->speed = v < FLOW_MOST ? v : FLOW_MOST;
    f->base_x = f->out_x;
    f->base_y = f->out_y;
    f->from = f->told != 0u && f->told + 40000000uLL > now ? f->told : now;
    f->coasting = true;
}

static inline void flow_turn(ScrollFlow *f, uint64_t now, double dx, double dy, uint32_t mods) {
    if (!f->turning) {
        flow_stop(f);
        f->turning = true;
        f->told = now - FLOW_AHEAD_NS;
    }
    f->mods = mods;
    double by[2] = { dx, dy };
    for (int i = 0; i < 2; i++) {
        if (by[i] * f->gap[i] < 0.0) f->gap[i] = f->pace[i] = 0.0;
        f->gap[i] += by[i];
    }
}

static inline bool flow_glide(ScrollFlow *f, uint64_t now, int32_t out[2]) {
    double t = now > f->told ? (double)(now - f->told) / 1e9 : 0.0, fade = exp(-FLOW_WHEEL * t);
    f->told = now;
    bool over = true;
    for (int i = 0; i < 2; i++) {
        double k = f->pace[i] - FLOW_WHEEL * f->gap[i], left = f->gap[i] - k * t;
        double gap = f->at_once ? 0.0 : left * fade;
        f->pace[i] = (k + FLOW_WHEEL * left) * fade;
        if (fabs(gap) < 0.5) gap = f->pace[i] = 0.0;
        else over = false;
        f->rest[i] += f->gap[i] - gap;
        f->gap[i] = gap;
        out[i] = (int32_t)lround(f->rest[i] * 16.0);
        f->rest[i] -= out[i] / 16.0;
    }
    if (over) flow_stop(f);
    return out[0] != 0 || out[1] != 0;
}

static inline bool flow_step(ScrollFlow *f, uint64_t now, int32_t *a, int32_t *b) {
    double x, y;
    bool over = false;
    *a = *b = 0;
    if (f->turning) {
        int32_t out[2];
        bool any = flow_glide(f, now, out);
        *a = out[0];
        *b = out[1];
        return any;
    }
    if (f->coasting) {
        double t = now > f->from ? (double)(now - f->from) / 1e9 : 0.0, whole = flow_length(f->speed);
        over = f->at_once || t >= whole;
        double d = flow_distance(f->speed, over ? whole : t);
        x = f->base_x + f->way_x * d;
        y = f->base_y + f->way_y * d;
    } else {
        if (f->n == 0u) return false;
        FlowPoint p = flow_where(f, now);
        x = p.x;
        y = p.y;
    }
    *a = (int32_t)lround((x - f->out_x) * 16.0);
    *b = (int32_t)lround((y - f->out_y) * 16.0);
    f->out_x += *a / 16.0;
    f->out_y += *b / 16.0;
    f->told = now;
    if (over) flow_stop(f);
    return *a != 0 || *b != 0;
}
