#include "scroll_flow.h"
#include <stdio.h>
#include <stdlib.h>

#define MS 1000000uLL
#define FRAME 16000000uLL
#define MUST(x) do { if (!(x)) { printf("scroll_flow_test.c:%d: %s\n", __LINE__, #x); exit(1); } } while (0)

typedef struct { double all, step[400]; int n, coasts_at; } Run;

static Run swipe(double speed, uint32_t every, uint32_t down, uint32_t rest, bool at_once) {
    ScrollFlow f = { .at_once = at_once };
    Run r = { .coasts_at = -1 };
    uint64_t begun = 5000 * MS, next = begun;
    for (uint32_t ms = 0; ms < 3000; ms++) {
        uint64_t now = begun + ms * MS;
        int32_t a, b;
        if (ms <= down && ms % every == 0) flow_feed(&f, 70 + ms, now, 0.0, speed * every / 1000.0, 0);
        if (ms == down + rest) {
            flow_lift(&f, 70 + ms, now, true);
            if (f.coasting) r.coasts_at = r.n;
        }
        if (now < next || !flow_busy(&f)) continue;
        next = now + FRAME;
        flow_step(&f, now, &a, &b);
        MUST(a == 0 && r.n < 400);
        r.step[r.n++] = b / 16.0;
        r.all += b / 16.0;
    }
    MUST(!flow_busy(&f));
    return r;
}

int main(void) {
    for (int side = -1; side <= 1; side += 2) {
        for (uint32_t every = 5; every <= 11; every += 2) {
            Run r = swipe(side * 1500.0, every, 220, 6, false);
            MUST(r.coasts_at > 8);
            for (int i = 3; i < r.coasts_at; i++) MUST(fabs(r.step[i] - side * 24.0) < 2.5);
            for (int i = r.coasts_at; i + 1 < r.n; i++) MUST(side * r.step[i] >= side * r.step[i + 1] - 0.2 && side * r.step[i] >= 0.0);
            MUST(fabs(r.step[r.coasts_at] - r.step[r.coasts_at - 1]) < 4.0);
            MUST(side * r.all > 700.0 && side * r.all < 850.0);
        }
    }
    Run held = swipe(1500.0, 7, 224, 120, false);
    MUST(held.coasts_at < 0 && fabs(held.all - 33 * 10.5) < 0.2);
    Run slow = swipe(40.0, 7, 224, 6, false);
    MUST(slow.coasts_at < 0 && fabs(slow.all - 33 * 0.28) < 0.2);
    Run whole = swipe(1500.0, 7, 224, 6, true), eased = swipe(1500.0, 7, 224, 6, false);
    MUST(whole.n < eased.n / 2 && fabs(whole.all - eased.all) < 1.0);
    ScrollFlow wheel = { 0 };
    double all = 0.0, last = 0.0, most = 0.0;
    for (int i = 0; i < 80; i++) {
        uint64_t now = 9000 * MS + (uint64_t)i * FRAME;
        int32_t a = 0, b = 0;
        if (i < 9 && i % 3 == 0) flow_turn(&wheel, now, 0.0, -126.0, 0);
        if (flow_busy(&wheel)) flow_step(&wheel, now, &a, &b);
        MUST(a == 0 && b <= 0 && fabs(b / 16.0 - last) < 24.0);
        last = b / 16.0;
        all += last;
        if (-last > most) most = -last;
    }
    MUST(fabs(all + 378.0) < 0.2 && most < 45.0 && !flow_busy(&wheel));
    flow_turn(&wheel, 20000 * MS, 0.0, -126.0, 0);
    flow_turn(&wheel, 20001 * MS, 0.0, 126.0, 0);
    int32_t a, b;
    MUST(flow_step(&wheel, 20016 * MS, &a, &b) && b > 0);
    puts("scroll_flow: ok");
    return 0;
}
