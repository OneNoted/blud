#define _DEFAULT_SOURCE
#define _POSIX_C_SOURCE 200809L
#include <malloc.h>
#include <fcntl.h>
#include <sys/stat.h>
#include "ui_linux.h"
#include "../ui_utf8.h"
#include "../ui_inbox.h"

UI_LINUX_DEP_LIB("wayland-client");
UI_LINUX_DEP_LIB("xkbcommon");
UI_LINUX_DEP_LIB("xcb");
#include "../ui_clips.h"
#include "../ui_host_table.h"
#include "../ui_shell_core.h"

#include "shell_linux.h"

_Static_assert(EV_TICK == UI_INBOX_EV_TICK, "EV_TICK must match UI_INBOX_EV_TICK");
_Static_assert(EV_RESIZE == UI_INBOX_EV_RESIZE, "EV_RESIZE must match UI_INBOX_EV_RESIZE");
_Static_assert(EV_MOVE == UI_INBOX_EV_MOVE, "EV_MOVE must match UI_INBOX_EV_MOVE");
_Static_assert(EV_DOWN == UI_INBOX_EV_DOWN, "EV_DOWN must match UI_INBOX_EV_DOWN");
_Static_assert(EV_UP == UI_INBOX_EV_UP, "EV_UP must match UI_INBOX_EV_UP");
_Static_assert(EV_SCROLL == UI_INBOX_EV_SCROLL, "EV_SCROLL must match UI_INBOX_EV_SCROLL");
_Static_assert(EV_KEY == UI_INBOX_EV_KEY, "EV_KEY must match UI_INBOX_EV_KEY");
_Static_assert(EV_TEXT == UI_INBOX_EV_TEXT, "EV_TEXT must match UI_INBOX_EV_TEXT");
_Static_assert(EV_QUIT == UI_INBOX_EV_QUIT, "EV_QUIT must match UI_INBOX_EV_QUIT");

static UiHostTable g_shells = UI_HOST_TABLE_INIT;

#define BORROW_SHELL(var, host) UI_HOST_BORROW(LinuxShell, var, &g_shells, (host))

static bool ring_has_resize(const HostEvent *ring, uint32_t head, uint32_t tail) {
    for (uint32_t i = head; i != tail; i = (i + 1u) % INBOX_CAP) {
        if (ring[i].kind == EV_RESIZE) return true;
    }
    return false;
}

static void stamp_ring_resizes(HostEvent *ring, uint32_t head, uint32_t tail, int32_t a, int32_t b) {
    for (uint32_t i = head; i != tail; i = (i + 1u) % INBOX_CAP) {
        if (ring[i].kind != EV_RESIZE) continue;
        ring[i].a = a;
        ring[i].b = b;
    }
}

static void stamp_resizes_locked(LinuxShell *s, int32_t a, int32_t b) {
    stamp_ring_resizes(s->inbox, s->head, s->tail, a, b);
    stamp_ring_resizes(s->posts.ring, s->posts.head, s->posts.tail, a, b);
}

static void order_resize_locked(LinuxShell *s, HostEvent ev) {
    if (ring_has_resize(s->inbox, s->head, s->tail)
        && ring_has_resize(s->posts.ring, s->posts.head, s->posts.tail)) {
        stamp_resizes_locked(s, ev.a, ev.b);
    }
}

UI_LINUX_INTERNAL uint64_t mono_ns(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000000000uLL + (uint64_t)ts.tv_nsec;
}

static bool push_ring_locked(HostEvent *ring, uint32_t head, uint32_t *tail, HostEvent ev) {
    if (head != *tail) {
        HostEvent *prev = &ring[(*tail + INBOX_CAP - 1u) % INBOX_CAP];
        if (ev.kind == EV_RESIZE && prev->kind == EV_RESIZE && prev->mods == ev.mods) {
            prev->a = ev.a;
            prev->b = ev.b;
            prev->t_ns = ev.t_ns;
            return true;
        }
        if (ev.kind == EV_MOVE && prev->kind == EV_MOVE && prev->mods == ev.mods) {
            prev->a = ev.a;
            prev->b = ev.b;
            prev->t_ns = ev.t_ns;
            return true;
        }
        if (ev.kind == EV_SCROLL && (ev.mods & UI_WHEEL_PRECISE)) {
            for (uint32_t i = 1u; i <= 2u; i++) {
                uint32_t at = (*tail + INBOX_CAP - i) % INBOX_CAP;
                HostEvent *old = &ring[at];
                if (old->kind != EV_SCROLL || old->mods != ev.mods) break;
                if ((old->a == 0) == (ev.a == 0) && (old->b == 0) == (ev.b == 0)) {
                    old->a += ev.a;
                    old->b += ev.b;
                    old->t_ns = ev.t_ns;
                    return true;
                }
                if (at == head) break;
            }
        }
        if (ev.kind == EV_TICK
            && prev->kind == EV_TICK && prev->mods == ev.mods && prev->a == ev.a && prev->b == ev.b) {
            prev->t_ns = ev.t_ns;
            return true;
        }
    }
    uint32_t next = (*tail + 1u) % INBOX_CAP;
    if (next == head) {
        if (ev.kind == EV_QUIT) return false;
        if (!ui_inbox_is_never_drop(ev.kind)) return false;
        if (!ui_inbox_evict_one(ring, INBOX_CAP, head, tail)) return false;
        next = (*tail + 1u) % INBOX_CAP;
    }
    ring[*tail] = ev;
    *tail = next;
    return true;
}

static bool push_core_locked(LinuxShell *s, HostEvent ev) {
    bool queued = push_ring_locked(s->inbox, s->head, &s->tail, ev);
    if (ev.kind == EV_RESIZE) {
        if (!queued) stamp_resizes_locked(s, ev.a, ev.b);
        else order_resize_locked(s, ev);
    }
    return queued;
}

static bool push_locked(LinuxShell *s, HostEvent ev) {
    if (ev.kind == EV_QUIT) {
        if (!s->quit_pending && push_core_locked(s, ev)) return true;
        ui_inbox_latch_quit(&s->quit_pending, &s->quit_pending_mods, &s->quit_pending_ns, ev.mods, ev.t_ns);
        return true;
    }
    return push_core_locked(s, ev);
}

static bool flush_quit_locked(LinuxShell *s) {
    if (!s->quit_pending) return false;
    if (push_core_locked(s, (HostEvent){ .kind = EV_QUIT, .mods = s->quit_pending_mods, .t_ns = s->quit_pending_ns })) {
        s->quit_pending = false;
        s->quit_pending_mods = 0u;
        s->quit_pending_ns = 0uLL;
        return true;
    }
    return false;
}

static bool repaint_live_locked(const LinuxShell *s) {
    return s->repaint_pending && !atomic_load_explicit(&s->dead, memory_order_acquire)
        && s->w_pt > 0u && s->h_pt > 0u;
}

static bool repaint_ready_locked(const LinuxShell *s) {
    return repaint_live_locked(s);
}

static bool resize_queued_locked(const LinuxShell *s) {
    return ring_has_resize(s->inbox, s->head, s->tail)
        || ring_has_resize(s->posts.ring, s->posts.head, s->posts.tail);
}

static bool repaint_due_locked(const LinuxShell *s) {
    return repaint_ready_locked(s) && !resize_queued_locked(s);
}

static void sync_post_lead_locked(LinuxShell *s) {
    if (s->head != s->tail || s->repaint_pending) return;
    LinuxPosts *p = &s->posts;
    p->lead = (p->tail + INBOX_CAP - p->head) % INBOX_CAP + (p->quit_pending ? 1u : 0u);
}

static bool post_locked(LinuxShell *s, HostEvent ev) {
    LinuxPosts *p = &s->posts;
    if ((ev.kind == EV_QUIT && p->quit_pending) || !push_ring_locked(p->ring, p->head, &p->tail, ev)) {
        if (ev.kind != EV_QUIT) return false;
        ui_inbox_latch_quit(&p->quit_pending, &p->quit_pending_mods, &p->quit_pending_ns, ev.mods, ev.t_ns);
    } else if (ev.kind == EV_RESIZE) {
        order_resize_locked(s, ev);
    }
    sync_post_lead_locked(s);
    return true;
}

static HostEvent pop_post_locked(LinuxShell *s) {
    LinuxPosts *p = &s->posts;
    HostEvent ev = p->ring[p->head];
    p->head = (p->head + 1u) % INBOX_CAP;
    if (p->lead > 0u) p->lead--;
    if (p->quit_pending) {
        (void)push_ring_locked(p->ring, p->head, &p->tail, (HostEvent){
            .kind = EV_QUIT, .mods = p->quit_pending_mods, .t_ns = p->quit_pending_ns });
        p->quit_pending = false;
    }
    return ev;
}

static void push(LinuxShell *s, HostEvent ev) {
    pthread_mutex_lock(&s->mu);
    (void)push_locked(s, ev);
    pthread_mutex_unlock(&s->mu);
}

UI_LINUX_INTERNAL void signal_wake(LinuxShell *s) {
    if (!s || s->wake_fds[1] < 0) return;
    if (!ui_shell_wake_claim(&s->core.wake)) return;
    uint8_t one = 1u;
    for (;;) {
        ssize_t wr = write(s->wake_fds[1], &one, 1);
        if (wr == 1) return;
        if (wr < 0 && errno == EINTR) continue;
        if (!(wr < 0 && (errno == EAGAIN || errno == EWOULDBLOCK))) {
            ui_shell_wake_cancel(&s->core.wake);
        }
        return;
    }
}

static void wake_shell_for_close(void *ptr) {
    LinuxShell *s = (LinuxShell *)ptr;
    if (!s) return;
    if (s->mu_init) {
        pthread_mutex_lock(&s->mu);
        (void)ui_shell_core_begin_close(&s->core);
        pthread_mutex_unlock(&s->mu);
    } else {
        (void)ui_shell_core_begin_close(&s->core);
    }
    if (s->wake_fds[1] >= 0) {
        uint8_t one = 1u;
        for (;;) {
            ssize_t wr = write(s->wake_fds[1], &one, 1);
            if (wr == 1 || (wr < 0 && errno != EINTR)) break;
        }
    }
}

UI_LINUX_INTERNAL void drain_wake(LinuxShell *s) {
    if (!s) return;
    if (s->wake_fds[0] >= 0) {
        uint8_t buf[64];
        for (;;) {
            ssize_t rd = read(s->wake_fds[0], buf, sizeof(buf));
            if (rd > 0) continue;
            if (rd < 0 && errno == EINTR) continue;
            break;
        }
    }
    ui_shell_wake_clear(&s->core.wake);
}

UI_LINUX_INTERNAL void set_focus(LinuxShell *s, bool on) {
    compose_reset(s);
    if (s->focused == on) return;
    s->focused = on;
    push(s, (HostEvent){ .kind = on ? EV_FOCUS : EV_BLUR, .t_ns = mono_ns() });
}

UI_LINUX_INTERNAL int32_t clamp_fp16(double v) {
    if (!isfinite(v)) return 0;
    double scaled = v * 16.0;
    if (scaled < -160000000.0) return -160000000;
    if (scaled > 160000000.0) return 160000000;
    return (int32_t)llround(scaled);
}

UI_LINUX_INTERNAL void push_point(LinuxShell *s, uint32_t kind, uint32_t mods, double x_pt, double y_pt) {
    push(s, (HostEvent){ .kind = kind, .mods = mods, .a = clamp_fp16(x_pt), .b = clamp_fp16(y_pt), .t_ns = mono_ns() });
}

UI_LINUX_INTERNAL float ui_scale_of(const LinuxShell *s) {
    return (s && s->ui_scale > 0.0f) ? s->ui_scale : 1.0f;
}

UI_LINUX_INTERNAL float effective_scale(const LinuxShell *s) {
    float bs = (s && s->scale > 0.0f) ? s->scale : 1.0f;
    return bs * ui_scale_of(s);
}

static uint32_t gpu_px_for_pt(uint32_t pt, float es, uint32_t max_dim) {
    float f = roundf((float)pt * es);
    if (!(f >= 1.0f)) return 1u;
    if (f > (float)max_dim) return max_dim;
    return (uint32_t)f;
}

static uint32_t snap_pt_for_buffer_scale(uint32_t pt, float es, uint32_t bs, uint32_t max_dim) {
    if (pt < 1u) pt = 1u;
    if (pt > 16384u) pt = 16384u;
    if (bs <= 1u || gpu_px_for_pt(pt, es, max_dim) % bs == 0u) return pt;
    for (uint32_t d = 1u; d <= bs * 4u; d++) {
        if (pt <= 16384u - d && gpu_px_for_pt(pt + d, es, max_dim) % bs == 0u) return pt + d;
        if (pt > d && gpu_px_for_pt(pt - d, es, max_dim) % bs == 0u) return pt - d;
    }
    return pt;
}

static void compute_wayland_gpu_dims(
    uint32_t w_pt, uint32_t h_pt, float es, uint32_t comp_ver, float out_scale, uint32_t max_dim,
    uint32_t *gw_out, uint32_t *gh_out, float *es_out, int32_t *bs_out
) {
    uint32_t gw = w_pt < 1u ? 1u : (w_pt > 16384u ? 16384u : w_pt);
    uint32_t gh = h_pt < 1u ? 1u : (h_pt > 16384u ? 16384u : h_pt);
    float out_es = es;
    float px_scale = (isfinite(es) && es >= 0.25f) ? es : 1.0f;
    int32_t want_bs = (comp_ver >= 3u && out_scale >= 1.0f) ? (int32_t)out_scale : 1;
    if (want_bs < 1) want_bs = 1;
    if (want_bs > 4) want_bs = 4;
    if (want_bs > 1) {
        uint32_t ubs = (uint32_t)want_bs;
        gw = snap_pt_for_buffer_scale(gw, px_scale, ubs, max_dim);
        gh = snap_pt_for_buffer_scale(gh, px_scale, ubs, max_dim);
        if (gpu_px_for_pt(gw, px_scale, max_dim) % ubs != 0u || gpu_px_for_pt(gh, px_scale, max_dim) % ubs != 0u) {
            uint32_t max_pt = max_dim / ubs;
            gw = w_pt < 1u ? 1u : (w_pt > max_pt ? max_pt : w_pt);
            gh = h_pt < 1u ? 1u : (h_pt > max_pt ? max_pt : h_pt);
            out_es = (float)want_bs;
        }
    }
    *gw_out = gw;
    *gh_out = gh;
    *es_out = out_es;
    *bs_out = want_bs;
}

static void wayland_gpu_dims(LinuxShell *s, float es, uint32_t *gw_out, uint32_t *gh_out, float *es_out) {
    int32_t want_bs = 1;
    compute_wayland_gpu_dims(s->w_pt, s->h_pt, es, s->wl_comp_ver, s->scale, ui_gpu_max_dim(s->gpu), gw_out, gh_out, es_out, &want_bs);
    if (s->wl_surf && s->wl_comp_ver >= 3u && s->wl_buffer_scale != want_bs) {
        wl_surface_set_buffer_scale(s->wl_surf, want_bs);
        s->wl_buffer_scale = want_bs;
        s->wl_scale_pending = true;
    }
}

UI_LINUX_INTERNAL void resize_gpu_for_shell(LinuxShell *s) {
    if (!s || !s->gpu) return;
    float es = effective_scale(s);
    uint32_t gw = s->w_pt;
    uint32_t gh = s->h_pt;
    if (s->kind == UI_SURFACE_WAYLAND) wayland_gpu_dims(s, es, &gw, &gh, &es);
    ui_gpu_resize(s->gpu, gw, gh, es);
}

UI_LINUX_INTERNAL void ui_linux_push(LinuxShell *s, HostEvent ev) {
    push(s, ev);
}

static void push_scroll(LinuxShell *s, uint32_t mods, int32_t a, int32_t b) {
    uint64_t now = mono_ns();
    if (a != 0) push(s, (HostEvent){ .kind = EV_SCROLL, .mods = mods, .a = a, .t_ns = now });
    if (b != 0) push(s, (HostEvent){ .kind = EV_SCROLL, .mods = mods, .b = b, .t_ns = now });
}

UI_LINUX_INTERNAL void step_scroll(LinuxShell *s, uint64_t now) {
    uint32_t mods = blood_ui_flow_mods(s->flow) | UI_WHEEL_PRECISE;
    uint64_t by = blood_ui_flow_step(s->flow, now);
    push_scroll(s, mods, (int32_t)(by >> 32), (int32_t)by);
    s->flow_next_ns = now + TICK_NS;
}

UI_LINUX_INTERNAL void turn_wheel(LinuxShell *s, uint32_t mods, double dx, double dy) {
    if ((mods & MOD_PRIMARY) != 0u) {
        blood_ui_flow_stop(s->flow);
        push_scroll(s, mods, clamp_fp16(dx * 36.0), clamp_fp16(dy * 36.0));
    } else {
        blood_ui_flow_turn(s->flow, mono_ns(), dx, dy, mods);
    }
}

UI_LINUX_INTERNAL void ui_linux_request_repaint(LinuxShell *s) {
    if (!s) return;
    bool wake = false;
    pthread_mutex_lock(&s->mu);
    if (!atomic_load_explicit(&s->dead, memory_order_acquire)) {
        wake = !s->repaint_pending && s->w_pt > 0u && s->h_pt > 0u;
        s->repaint_pending = true;
        if (repaint_live_locked(s)) stamp_resizes_locked(s, (int32_t)(s->w_pt * 16u), (int32_t)(s->h_pt * 16u));
    }
    pthread_mutex_unlock(&s->mu);
    if (wake) signal_wake(s);
}

UI_LINUX_INTERNAL void ui_linux_wayland_gpu_dims(LinuxShell *s, float es, uint32_t *gw_out, uint32_t *gh_out, float *es_out) {
    wayland_gpu_dims(s, es, gw_out, gh_out, es_out);
}

UI_LINUX_INTERNAL void set_size(LinuxShell *s, uint32_t w, uint32_t h) {
    if (w < 1u || h < 1u) return;
    if (w > 16384u) w = 16384u;
    if (h > 16384u) h = 16384u;
    if (w == s->w_pt && h == s->h_pt) return;
    s->w_pt = w;
    s->h_pt = h;
    resize_gpu_for_shell(s);
    push(s, (HostEvent){ .kind = EV_RESIZE, .a = (int32_t)(w * 16u), .b = (int32_t)(h * 16u), .t_ns = mono_ns() });
}

UI_LINUX_INTERNAL void shell_die(LinuxShell *s) {
    pthread_mutex_lock(&s->mu);
    if (atomic_load_explicit(&s->dead, memory_order_acquire)) {
        pthread_mutex_unlock(&s->mu);
        return;
    }
    atomic_store_explicit(&s->dead, true, memory_order_release);
    HostEvent quit = { .kind = EV_QUIT, .t_ns = mono_ns() };
    (void)push_locked(s, quit);
    pthread_mutex_unlock(&s->mu);
}

static int32_t named_key_code(xkb_keysym_t sym) {
    switch (sym) {
        case XKB_KEY_Tab: case XKB_KEY_ISO_Left_Tab: return 9;
        case XKB_KEY_Return: case XKB_KEY_KP_Enter: return 13;
        case XKB_KEY_Escape: return 27;
        case XKB_KEY_BackSpace: return 127;
        case XKB_KEY_space: return 32;
        case XKB_KEY_Up: case XKB_KEY_KP_Up: return UI_KEY_UP;
        case XKB_KEY_Down: case XKB_KEY_KP_Down: return UI_KEY_DOWN;
        case XKB_KEY_Left: case XKB_KEY_KP_Left: return UI_KEY_LEFT;
        case XKB_KEY_Right: case XKB_KEY_KP_Right: return UI_KEY_RIGHT;
        case XKB_KEY_F1:  return UI_KEY_F1;
        case XKB_KEY_F2:  return UI_KEY_F2;
        case XKB_KEY_F3:  return UI_KEY_F3;
        case XKB_KEY_F4:  return UI_KEY_F4;
        case XKB_KEY_F5:  return UI_KEY_F5;
        case XKB_KEY_F6:  return UI_KEY_F6;
        case XKB_KEY_F7:  return UI_KEY_F7;
        case XKB_KEY_F8:  return UI_KEY_F8;
        case XKB_KEY_F9:  return UI_KEY_F9;
        case XKB_KEY_F10: return UI_KEY_F10;
        case XKB_KEY_F11: return UI_KEY_F11;
        case XKB_KEY_F12: return UI_KEY_F12;
        case XKB_KEY_Insert: case XKB_KEY_KP_Insert: return 0xF727;
        case XKB_KEY_Delete: case XKB_KEY_KP_Delete: return 0xF728;
        case XKB_KEY_Home: case XKB_KEY_KP_Home: return 0xF729;
        case XKB_KEY_End: case XKB_KEY_KP_End: return 0xF72B;
        case XKB_KEY_Page_Up: case XKB_KEY_KP_Page_Up: return 0xF72C;
        case XKB_KEY_Page_Down: case XKB_KEY_KP_Page_Down: return 0xF72D;
        default: return 0;
    }
}

UI_LINUX_INTERNAL uint32_t xkb_mods(struct xkb_state *st) {
    if (!st) return 0u;
    uint32_t m = 0;
    if (xkb_state_mod_name_is_active(st, XKB_MOD_NAME_CTRL, XKB_STATE_MODS_EFFECTIVE) > 0) m |= MOD_PRIMARY;
    if (xkb_state_mod_name_is_active(st, XKB_MOD_NAME_SHIFT, XKB_STATE_MODS_EFFECTIVE) > 0) m |= MOD_SHIFT;
    if (xkb_state_mod_name_is_active(st, XKB_MOD_NAME_ALT, XKB_STATE_MODS_EFFECTIVE) > 0) m |= MOD_ALT;
    if (xkb_state_mod_name_is_active(st, XKB_MOD_NAME_LOGO, XKB_STATE_MODS_EFFECTIVE) > 0) m |= MOD_SUPER;
    return m;
}

static uint64_t toggle_fullscreen(LinuxShell *s);
static void push_text(LinuxShell *s, uint32_t ch, uint32_t mods, uint64_t ts);

static void compose_open(LinuxShell *s) {
    if (!s->xkb_ctx || s->compose) return;
    const char *loc = getenv("LC_ALL");
    if (!loc || !loc[0]) loc = getenv("LC_CTYPE");
    if (!loc || !loc[0]) loc = getenv("LANG");
    struct xkb_compose_table *table = NULL;
    if (loc && loc[0] && strcmp(loc, "C") != 0 && strcmp(loc, "POSIX") != 0) {
        table = xkb_compose_table_new_from_locale(s->xkb_ctx, loc, XKB_COMPOSE_COMPILE_NO_FLAGS);
    }
    if (!table) table = xkb_compose_table_new_from_locale(s->xkb_ctx, "en_US.UTF-8", XKB_COMPOSE_COMPILE_NO_FLAGS);
    if (!table) return;
    s->compose = xkb_compose_state_new(table, XKB_COMPOSE_STATE_NO_FLAGS);
    xkb_compose_table_unref(table);
}

static void compose_close(LinuxShell *s) {
    if (s->compose) xkb_compose_state_unref(s->compose);
    s->compose = NULL;
    s->compose_held = false;
}

UI_LINUX_INTERNAL void compose_reset(LinuxShell *s) {
    if (s->compose) xkb_compose_state_reset(s->compose);
}

static bool compose_key(LinuxShell *s, xkb_keysym_t sym, uint32_t mods, bool is_repeat, uint64_t ts) {
    if (!s->compose) return false;
    if (is_repeat) return s->compose_held;
    if (xkb_compose_state_feed(s->compose, sym) == XKB_COMPOSE_FEED_IGNORED) return false;
    if ((mods & (MOD_PRIMARY | MOD_ALT | MOD_SUPER)) != 0) {
        compose_reset(s);
        s->compose_held = false;
        return false;
    }
    enum xkb_compose_status status = xkb_compose_state_get_status(s->compose);
    if (status == XKB_COMPOSE_COMPOSED) {
        char out[256];
        int need = xkb_compose_state_get_utf8(s->compose, out, sizeof(out));
        size_t len = need > 0 ? strnlen(out, sizeof(out)) : 0u;
        len = ui_utf8_clamp((const uint8_t *)out, len, len);
        for (size_t i = 0u; i < len; i++) {
            if (((uint8_t)out[i] & 0xC0u) == 0x80u) continue;
            push_text(s, ui_utf8_scalar_at((const uint8_t *)out, len, i), mods, ts);
        }
    }
    if (status == XKB_COMPOSE_COMPOSED || status == XKB_COMPOSE_CANCELLED) compose_reset(s);
    s->compose_held = status != XKB_COMPOSE_NOTHING;
    return s->compose_held;
}

static bool linux_is_chord_scalar(uint32_t u) {
    return u >= 32u && u != 127u && (u < 0xD800u || u > 0xDFFFu) && u < 0xF700u;
}

static bool linux_is_ascii_letter(xkb_keysym_t sym) {
    return (sym >= 'a' && sym <= 'z') || (sym >= 'A' && sym <= 'Z');
}

static bool linux_xkb_sym_is_dead(xkb_keysym_t sym) {
    return (sym >= 0xFE50u && sym <= 0xFE6Fu) || (sym >= 0xFE80u && sym <= 0xFE8Du);
}

static bool linux_xkb_sym_is_chord_target(xkb_keysym_t sym) {
    if (sym == XKB_KEY_NoSymbol || sym == XKB_KEY_VoidSymbol || named_key_code(sym) != 0) {
        return false;
    }
    if (sym >= 0x10000000u || (sym >= 0xFF00u && sym <= 0xFFFFu)) return false;
    if (linux_xkb_sym_is_dead(sym)) return false;
    return linux_is_chord_scalar(xkb_keysym_to_utf32(sym));
}

static bool linux_xkb_sym_is_chord_source(xkb_keysym_t sym) {
    if (sym == XKB_KEY_NoSymbol || sym == XKB_KEY_VoidSymbol) return true;
    if (named_key_code(sym) != 0) return false;
    if (sym >= 0x10000000u || (sym >= 0xFF00u && sym <= 0xFFFFu)) return false;
    if (linux_xkb_sym_is_dead(sym)) return true;
    uint32_t u = xkb_keysym_to_utf32(sym);
    return u >= 32u && u != 127u && (u < 0xD800u || u > 0xDFFFu)
        && (u < 0xF700u || u > 0xF8FFu) && u <= 0x10FFFFu;
}

typedef struct LinuxLatinScan {
    xkb_layout_index_t lay;
    uint32_t           mask;
    uint32_t           count;
} LinuxLatinScan;

static void linux_xkb_latin_iter(struct xkb_keymap *map, xkb_keycode_t kc, void *data) {
    LinuxLatinScan *scan = (LinuxLatinScan *)data;
    if (scan->count >= 20u || scan->lay >= xkb_keymap_num_layouts_for_key(map, kc)) return;
    const xkb_keysym_t *syms = NULL;
    if (xkb_keymap_key_get_syms_by_level(map, kc, scan->lay, 0u, &syms) != 1 || !syms) return;
    xkb_keysym_t ls = syms[0];
    uint32_t idx = 26u;
    if (ls >= 'a' && ls <= 'z') idx = (uint32_t)(ls - 'a');
    else if (ls >= 'A' && ls <= 'Z') idx = (uint32_t)(ls - 'A');
    if (idx < 26u) {
        uint32_t bit = 1u << idx;
        if ((scan->mask & bit) == 0u) {
            scan->mask |= bit;
            scan->count++;
        }
    }
}

static bool linux_xkb_layout_is_latin(struct xkb_keymap *map, xkb_layout_index_t lay) {
    if (!map || lay >= xkb_keymap_num_layouts(map)) return false;
    LinuxLatinScan scan = { .lay = lay, .mask = 0u, .count = 0u };
    xkb_keymap_key_for_each(map, linux_xkb_latin_iter, &scan);
    return scan.count >= 20u;
}

static xkb_keysym_t linux_evdev_us_sym(uint32_t key) {
    static const char map[54] = {
        [2]  = '1', '2', '3', '4', '5', '6', '7', '8', '9', '0', '-', '=',
        [16] = 'q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p', '[', ']',
        [30] = 'a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l', ';', '\'', '`',
        [43] = '\\', 'z', 'x', 'c', 'v', 'b', 'n', 'm', ',', '.', '/',
    };
    if (key < 8u) return XKB_KEY_NoSymbol;
    uint32_t ev = key - 8u;
    if (ev >= sizeof(map) || map[ev] == '\0') return XKB_KEY_NoSymbol;
    return (xkb_keysym_t)(unsigned char)map[ev];
}

static xkb_keysym_t linux_chord_sym(struct xkb_state *st, uint32_t key, xkb_keysym_t sym) {
    if (!st) return sym;
    uint32_t mods = xkb_mods(st);
    if ((mods & (MOD_PRIMARY | MOD_SUPER)) == 0u || named_key_code(sym) != 0) return sym;
    struct xkb_keymap *map = xkb_state_get_keymap(st);
    if (!map) return sym;
    xkb_layout_index_t key_lay = xkb_state_key_get_layout(st, key);
    xkb_level_index_t lvl = key_lay != XKB_LAYOUT_INVALID
        ? xkb_state_key_get_level(st, key, key_lay)
        : XKB_LEVEL_INVALID;
    if (lvl != XKB_LEVEL_INVALID && lvl >= 2u) return sym;
    bool wanted = (sym >= XKB_KEY_0 && sym <= XKB_KEY_9) || sym == XKB_KEY_slash;
    if ((mods & MOD_SHIFT) != 0u && sym != XKB_KEY_NoSymbol && lvl == 1u && !wanted) {
        xkb_mod_index_t shift = xkb_keymap_mod_get_index(map, XKB_MOD_NAME_SHIFT);
        if (shift != XKB_MOD_INVALID
            && xkb_state_mod_index_is_consumed(st, key, shift) == 1) {
            const xkb_keysym_t *syms = NULL;
            if (xkb_keymap_key_get_syms_by_level(map, key, key_lay, 0u, &syms) == 1
                && syms && syms[0] != XKB_KEY_NoSymbol
                && linux_is_chord_scalar(xkb_keysym_to_utf32(syms[0]))) {
                sym = syms[0];
            }
        }
    }
    if (!linux_xkb_sym_is_chord_source(sym)) return sym;
    xkb_layout_index_t n_lay = xkb_keymap_num_layouts(map);
    xkb_layout_index_t active = xkb_state_serialize_layout(st, XKB_STATE_LAYOUT_EFFECTIVE);
    if (active == XKB_LAYOUT_INVALID || active >= n_lay) active = key_lay;
    if (active == XKB_LAYOUT_INVALID || active >= n_lay) return sym;
    if (linux_xkb_layout_is_latin(map, active)) return sym;
    for (xkb_layout_index_t lay = 0u; lay < n_lay; lay++) {
        if (lay == active || !linux_xkb_layout_is_latin(map, lay)) continue;
        if (lay < xkb_keymap_num_layouts_for_key(map, key)) {
            const xkb_keysym_t *syms = NULL;
            if (xkb_keymap_key_get_syms_by_level(map, key, lay, 0u, &syms) == 1 && syms
                && linux_xkb_sym_is_chord_target(syms[0])) {
                bool keep_ascii = sym >= 0x20u && sym <= 0x7Eu
                    && !linux_is_ascii_letter(sym) && !linux_is_ascii_letter(syms[0]);
                return keep_ascii ? sym : syms[0];
            }
        }
        return sym;
    }
    xkb_keysym_t us = linux_evdev_us_sym(key);
    return us != XKB_KEY_NoSymbol ? us : sym;
}

UI_LINUX_INTERNAL void key_up(LinuxShell *s, uint32_t key) {
    if (!s->xkb_st) return;
    if (xkb_state_key_get_one_sym(s->xkb_st, key) == XKB_KEY_space)
        push(s, (HostEvent){ .kind = UI_EV_KEY_UP, .mods = xkb_mods(s->xkb_st), .a = 32, .t_ns = mono_ns() });
}

static inline uint32_t linux_key_event_mods(uint32_t mods, bool is_repeat) {
    return is_repeat ? (mods | MOD_REPEAT) : mods;
}

static void push_text(LinuxShell *s, uint32_t ch, uint32_t mods, uint64_t ts) {
    if (ch >= 32u && ch != 127u && (ch < 0xD800u || ch > 0xDFFFu) && (ch < 0xF700u || ch > 0xF8FFu) && ch <= 0x10FFFFu) {
        push(s, (HostEvent){ .kind = EV_TEXT, .mods = mods, .b = (int32_t)ch, .t_ns = ts });
    }
}

UI_LINUX_INTERNAL void key_down_sym_repeat(LinuxShell *s, xkb_keysym_t sym, uint32_t text_ch, bool is_repeat) {
    if (!s->xkb_st) return;
    uint32_t mods = xkb_mods(s->xkb_st);
    uint32_t ev_mods = linux_key_event_mods(mods, is_repeat);
    uint64_t ts = mono_ns();
    if (compose_key(s, sym, mods, is_repeat, ts)) return;
    int32_t named = named_key_code(sym);
    bool primary = (mods & MOD_PRIMARY) != 0;
    if (primary && (mods & MOD_SUPER) == 0 && (sym == XKB_KEY_q || sym == XKB_KEY_Q)) {
        push(s, (HostEvent){ .kind = EV_QUIT, .t_ns = ts });
    } else if ((sym == XKB_KEY_F11 && mods == 0u) || ((mods & (MOD_PRIMARY | MOD_SUPER)) == (MOD_PRIMARY | MOD_SUPER) && (sym == XKB_KEY_f || sym == XKB_KEY_F))) {
        if (!is_repeat) (void)toggle_fullscreen(s);
    } else if (named != 0) {
        push(s, (HostEvent){ .kind = EV_KEY, .mods = ev_mods, .a = named, .t_ns = ts });
    } else if ((mods & (MOD_PRIMARY | MOD_SUPER)) != 0) {
        uint32_t ch = xkb_keysym_to_utf32(sym);
        if (ch >= 'A' && ch <= 'Z') ch += 32u;
        if (linux_is_chord_scalar(ch)) {
            push(s, (HostEvent){ .kind = EV_KEY, .mods = ev_mods, .a = (int32_t)ch, .t_ns = ts });
        }
    } else {
        push_text(s, text_ch, ev_mods, ts);
    }
}

UI_LINUX_INTERNAL void key_down_repeat(LinuxShell *s, uint32_t key, bool is_repeat) {
    if (!s->xkb_st) return;
    xkb_keysym_t sym = linux_chord_sym(s->xkb_st, key, xkb_state_key_get_one_sym(s->xkb_st, key));
    key_down_sym_repeat(s, sym, xkb_state_key_get_utf32(s->xkb_st, key), is_repeat);
}

UI_LINUX_INTERNAL void key_down(LinuxShell *s, uint32_t key) {
    key_down_repeat(s, key, false);
}

#include "wayland_linux.c"
#include "x11_linux.c"

static uint64_t toggle_fullscreen(LinuxShell *s) {
    if (s->kind == UI_SURFACE_WAYLAND) return wayland_toggle_fullscreen(s);
    if (s->kind == UI_SURFACE_XCB) return x11_toggle_fullscreen(s);
    return 0;
}

static void destroy_shell(LinuxShell *s);
uint64_t blood_ui_open(uint64_t w, uint64_t h, const uint8_t *title, uint64_t title_len, uint64_t kind) {
    LinuxShell *s = calloc(1, sizeof(LinuxShell));
    if (!s) return 0;
    s->wake_fds[0] = -1;
    s->wake_fds[1] = -1;
    ui_shell_core_init(&s->core);
    atomic_init(&s->dead, false);
    if (pthread_mutex_init(&s->mu, NULL) != 0) { free(s); return 0; }
    s->flow = blood_ui_flow_open();
    s->mu_init = true;
    if (pipe(s->wake_fds) == 0) {
        for (int i = 0; i < 2; i++) {
            int fl = fcntl(s->wake_fds[i], F_GETFL, 0);
            if (fl >= 0) (void)fcntl(s->wake_fds[i], F_SETFL, fl | O_NONBLOCK);
            int fdfl = fcntl(s->wake_fds[i], F_GETFD, 0);
            if (fdfl >= 0) (void)fcntl(s->wake_fds[i], F_SETFD, fdfl | FD_CLOEXEC);
        }
    }
    s->w_pt = w == 0uLL ? 800u : (w > 16384uLL ? 16384u : (uint32_t)w);
    s->h_pt = h == 0uLL ? 600u : (h > 16384uLL ? 16384u : (uint32_t)h);
    s->ui_scale = 1.0f;
    s->rep_rate = 25;
    s->rep_delay_ms = 400;
    size_t tl = 0u;
    if (title && title_len > 0uLL) {
        size_t max_t = title_len < (uint64_t)(sizeof(s->title) - 1u) ? (size_t)title_len : (sizeof(s->title) - 1u);
        const uint8_t *nul = memchr(title, 0, max_t);
        if (nul) max_t = (size_t)(nul - title);
        tl = ui_utf8_clamp(title, max_t, max_t);
        if (tl > 0u) memcpy(s->title, title, tl);
    }
    if (tl == 0) {
        FILE *f = fopen("/proc/self/comm", "rb");
        size_t n = f ? fread(s->title, 1, sizeof(s->title) - 1, f) : 0;
        if (f) fclose(f);
        while (n > 0 && (s->title[n - 1] == '\n' || s->title[n - 1] == 0)) n--;
        s->title[n] = 0;
    }
    s->xkb_ctx = xkb_context_new(XKB_CONTEXT_NO_FLAGS);
    bool ok = false;
    if ((kind & UI_WINDOW_HEADLESS_DAEMON) != 0) {
        s->kind = UI_SURFACE_HEADLESS;
        s->scale = 2.0f;
        s->gpu = ui_gpu_create(NULL, s->w_pt, s->h_pt, s->scale);
        ok = s->gpu != NULL;
    } else {
        compose_open(s);
        const char *wl = getenv("WAYLAND_DISPLAY");
        const char *x = getenv("DISPLAY");
        ok = (wl && wl[0] && open_wayland(s)) || (x && x[0] && open_x11(s));
        if (!ok) fprintf(stderr, "ui linux: no Wayland (WAYLAND_DISPLAY) or X11 (DISPLAY) display to open a window on\n");
    }
    if (!ok) {
        destroy_shell(s);
        return 0uLL;
    }
    uint64_t handle = ui_host_table_alloc(&g_shells, s);
    if (handle == 0uLL) destroy_shell(s);
    return handle;
}

static int ms_until(uint64_t when, uint64_t now) {
    if (when <= now) return 0;
    uint64_t ms = (when - now + 999999uLL) / 1000000uLL;
    return ms > 2000u ? 2000 : (int)ms;
}

UI_LINUX_INTERNAL int ui_linux_poll_fds(LinuxShell *s, struct pollfd *display, int timeout) {
    struct pollfd fds[2] = { display ? *display : (struct pollfd){ .fd = -1 }, { .fd = s->wake_fds[0], .events = POLLIN } };
    int ready = poll(fds, 2, timeout);
    if (ready > 0 && fds[1].revents) s->stirred = true;
    if (ready > 0 && (fds[1].revents & POLLIN)) drain_wake(s);
    if (display && ready >= 0) display->revents = fds[0].revents;
    return ready;
}

static inline uint64_t linux_finish_drain_repaint(
    bool *pending, bool dead, bool visible, uint32_t w_pt, uint32_t h_pt,
    bool ring_empty, HostEvent *ev_buf, uint64_t written, uint64_t ev_cap, uint64_t now_ns
) {
    if (!pending || !*pending) return written;
    if (dead || w_pt == 0u || h_pt == 0u) {
        *pending = false;
        return written;
    }
    if (!ev_buf && written > 0u) return written;
    int32_t cur_a = (int32_t)(w_pt * 16u);
    int32_t cur_b = (int32_t)(h_pt * 16u);
    if (ring_empty) {
        if (!visible) {
            *pending = false;
        } else if (ev_buf && written < ev_cap) {
            ev_buf[written++] = (HostEvent){
                .kind = EV_RESIZE,
                .a = cur_a,
                .b = cur_b,
                .t_ns = now_ns,
            };
            *pending = false;
        }
    }
    return written;
}

static uint64_t drain_inbox(LinuxShell *s, HostEvent *ev_buf, uint64_t ev_cap) {
    uint64_t written = 0;
    pthread_mutex_lock(&s->mu);
    (void)flush_quit_locked(s);
    while (written < ev_cap) {
        bool shell_event = s->head != s->tail;
        bool post = s->posts.head != s->posts.tail;
        HostEvent popped;
        if (post && (s->posts.lead > 0u || !(shell_event || repaint_due_locked(s)))) {
            popped = pop_post_locked(s);
        } else if (s->repaint_turn == 1u && repaint_due_locked(s)) {
            written = linux_finish_drain_repaint(
                &s->repaint_pending, false, true, s->w_pt, s->h_pt, true, ev_buf, written, ev_cap, mono_ns()
            );
            s->posts.lead = 1u;
            continue;
        } else if (shell_event) {
            popped = s->inbox[s->head];
            s->head = (s->head + 1u) % INBOX_CAP;
            s->posts.lead = 1u;
            if (s->repaint_turn > 1u) s->repaint_turn--;
        } else {
            break;
        }
        if (popped.kind == EV_RESIZE) {
            if (repaint_live_locked(s)) s->repaint_pending = resize_queued_locked(s);
        }
        ev_buf[written++] = popped;
    }
    written = ui_inbox_finish_drain_quit(&s->quit_pending, &s->quit_pending_mods, &s->quit_pending_ns, s->head, s->tail, ev_buf, written, ev_cap);
    if (s->quit_pending) (void)flush_quit_locked(s);
    if (s->repaint_pending && !(repaint_live_locked(s) && resize_queued_locked(s))) {
        written = linux_finish_drain_repaint(
            &s->repaint_pending,
            atomic_load_explicit(&s->dead, memory_order_acquire),
            true,
            s->w_pt, s->h_pt, s->head == s->tail,
            ev_buf, written, ev_cap, mono_ns()
        );
    }
    uint32_t turn = 1u + (s->tail + INBOX_CAP - s->head) % INBOX_CAP;
    if (!s->repaint_pending) s->repaint_turn = 0u;
    else if (s->repaint_turn == 0u || s->repaint_turn > turn) s->repaint_turn = turn;
    sync_post_lead_locked(s);
    pthread_mutex_unlock(&s->mu);
    return written;
}

uint64_t blood_ui_post_event(uint64_t host, uint64_t kind, uint64_t mods, int64_t a, int64_t b) {
    BORROW_SHELL(s, host);
    if (!s) return 0;
    HostEvent ev = { .kind = (uint32_t)kind, .mods = (uint32_t)mods, .a = (int32_t)a, .b = (int32_t)b, .t_ns = mono_ns() };
    pthread_mutex_lock(&s->mu);
    bool ok = post_locked(s, ev);
    pthread_mutex_unlock(&s->mu);
    if (ok) signal_wake(s);
    return ok ? 1u : 0u;
}

static uint64_t frame_time(LinuxShell *s, uint64_t now) {
    uint64_t since = now > s->shown_ns ? now - s->shown_ns : 0, at = now;
    if (s->beat_ns && since < s->beat_ns * 4u) at = s->shown_ns + (1 + since / s->beat_ns) * s->beat_ns;
    if (at > s->frame_ns || s->frame_ns > now + 50000000uLL) s->frame_ns = at;
    return s->frame_ns;
}

static bool pointer_only_locked(const LinuxShell *s) {
    uint32_t n = 0u;
    for (uint32_t i = s->head; i != s->tail; i = (i + 1u) % INBOX_CAP, n++) if (s->inbox[i].kind != EV_MOVE && s->inbox[i].kind != EV_SCROLL) return false;
    return n > 0u && n < INBOX_CAP / 4u;
}

static bool between_frames(const LinuxShell *s, uint64_t now) {
    return s->kind == UI_SURFACE_WAYLAND && s->frame_cb && !s->frame_skipped && now < s->sent_ns + WL_FRAME_WAIT_NS;
}

static uint64_t flow_due_ns(const LinuxShell *s) {
    return s->frame_cb ? s->flow_next_ns + WL_FRAME_WAIT_NS : s->flow_next_ns;
}

static uint64_t calm_pace(const LinuxShell *s) { return s->calm_ns ? s->calm_ns : CALM_TICK_NS; }

static uint64_t tick_due_ns(const LinuxShell *s) {
    bool shown = s->calm || s->kind != UI_SURFACE_WAYLAND || !s->frame_cb;
    return shown ? s->next_tick_ns : s->next_tick_ns + WL_FRAME_WAIT_NS;
}

static bool can_repeat(const LinuxShell *s) {
    return s->repeat && (!s->animating || s->calm) && !s->frame_cb && !s->awaited &&
        !s->unseen && !s->suspended && !s->wl_scale_pending && ui_gpu_moves(s->gpu);
}

static uint64_t thread_ns(void) {
    struct timespec t;
    clock_gettime(CLOCK_THREAD_CPUTIME_ID, &t);
    return (uint64_t)t.tv_sec * 1000000000ull + t.tv_nsec;
}

static void weigh_repeat(LinuxShell *s, uint64_t now, uint64_t cost) {
    s->repeat_cost += cost;
    s->repeats++;
    if (now - s->weighed_ns >= 1000000000ull) {
        if (s->repeats >= 8 && s->beat_ns) {
            uint64_t mean = s->repeat_cost / s->repeats;
            if (s->skipped < 3 && mean * 100 >= 20 * (s->skipped + 1) * s->beat_ns) s->skipped++;
            else if (s->skipped && mean * 100 < 12 * s->skipped * s->beat_ns) s->skipped--;
        }
        s->weighed_ns = now;
        s->repeats = 0;
        s->repeat_cost = 0;
    }
    s->skip = s->skipped;
}

static void repeat_frame(LinuxShell *s, uint64_t now) {
    bool wl = s->kind == UI_SURFACE_WAYLAND;
    if (wl) {
        wayland_request_frame(s);
        if (!s->frame_cb) { s->repeat = false; return; }
        if (s->skip) {
            s->skip--;
            wl_surface_commit(s->wl_surf);
            return;
        }
    }
    uint64_t at = wl ? frame_time(s, now) : now;
    uint64_t began = wl ? thread_ns() : 0;
    if (!ui_gpu_repeat(s->gpu, at)) {
        s->repeat = false;
        if (wl) wayland_drop_frame(s);
        ui_linux_request_repaint(s);
        return;
    }
    s->repeated = true;
    if (wl) weigh_repeat(s, now, thread_ns() - began);
    else s->repeat_at = now + calm_pace(s);
}

static uint64_t poll_once(LinuxShell *s, uint64_t wait_ms, HostEvent *ev_buf, uint64_t ev_cap) {
    s->heard = s->hushed = 0u;
    s->stirred = false;
    if (!s->dead && s->kind == UI_SURFACE_XCB) {
        pump_x11(s);
        if (xcb_connection_has_error(s->xcb)) shell_die(s);
    }

    uint64_t now = mono_ns();
    pthread_mutex_lock(&s->mu);
    bool inbox_empty = (s->head == s->tail || (between_frames(s, now) && pointer_only_locked(s))) && !s->quit_pending;
    bool empty = inbox_empty && s->posts.head == s->posts.tail && !repaint_ready_locked(s);
    bool drive_ticks = s->animating;
    pthread_mutex_unlock(&s->mu);
    if (drive_ticks && s->next_tick_ns == 0uLL) s->next_tick_ns = now;
    bool read_wayland = s->kind == UI_SURFACE_WAYLAND && inbox_empty;
    if ((empty || read_wayland) && !ui_shell_core_is_closing(&s->core)) {
        int timeout = !empty ? 0 : (wait_ms > 2000u ? 2000 : (int)wait_ms);
        if (can_repeat(s)) {
            int t = s->kind == UI_SURFACE_WAYLAND ? 0 : ms_until(s->repeat_at, now);
            if (t < timeout) timeout = t;
        }
        if (drive_ticks) {
            int t = ms_until(tick_due_ns(s), now);
            if (t < timeout) timeout = t;
        }
        if (s->rep_active) {
            int t = ms_until(s->rep_next_ns, now);
            if (t < timeout) timeout = t;
        }
        if (blood_ui_flow_busy(s->flow)) {
            int t = ms_until(flow_due_ns(s), now);
            if (t < timeout) timeout = t;
        }
        if (s->awaited) {
            int t = ms_until(s->sent_ns + WL_FRAME_WAIT_NS, now);
            if (t < timeout) timeout = t;
        }
        if (s->dead) {
            (void)ui_linux_poll_fds(s, NULL, timeout);
        } else if (s->kind == UI_SURFACE_WAYLAND) {
            if (!wayland_wait(s, timeout)) shell_die(s);
        } else {
            x11_wait(s, timeout);
        }
    } else {
        (void)ui_linux_poll_fds(s, NULL, 0);
    }
    if (!s->dead) {
        if (s->kind == UI_SURFACE_WAYLAND) {
            if (read_wayland) wayland_dispatch_pending(s);
        } else {
            pump_x11(s);
            if (xcb_connection_has_error(s->xcb)) shell_die(s);
        }
    }
    now = mono_ns();
    if (s->awaited && !between_frames(s, now)) {
        s->awaited = false;
        s->stirred = true;
    }
    if (s->rep_active && inbox_empty && now >= s->rep_next_ns) {
        if (s->rep_rate <= 0) {
            s->rep_active = false;
        } else {
            key_down_repeat(s, s->rep_key, true);
            s->rep_next_ns = now + 1000000000uLL / (uint64_t)s->rep_rate;
        }
    }
    if (!s->dead && blood_ui_flow_busy(s->flow) && now >= flow_due_ns(s)) step_scroll(s, now);
    if (drive_ticks && now >= tick_due_ns(s)) {
        push(s, (HostEvent){ .kind = EV_TICK, .t_ns = now });
        s->next_tick_ns = now + (s->calm ? calm_pace(s) : TICK_NS);
    }
    pthread_mutex_lock(&s->mu);
    bool waits = between_frames(s, now) && pointer_only_locked(s) && !s->quit_pending && s->posts.head == s->posts.tail && !repaint_ready_locked(s);
    pthread_mutex_unlock(&s->mu);
    if (waits && !s->stirred) return 0;
    return drain_inbox(s, ev_buf, ev_cap);
}

uint64_t blood_ui_poll(uint64_t host, uint64_t wait_ms, HostEvent *ev_buf, uint64_t ev_cap) {
    BORROW_SHELL(s, host);
    if (!s || !ev_buf || ev_cap == 0) return 0;
    if (s->kind == UI_SURFACE_HEADLESS) {
        pthread_mutex_lock(&s->mu);
        bool empty = s->head == s->tail && !s->quit_pending && s->posts.head == s->posts.tail;
        pthread_mutex_unlock(&s->mu);
        if (ui_shell_core_is_closing(&s->core)) return 0;
        int timeout = wait_ms > 2000u ? 2000 : (int)wait_ms;
        (void)ui_linux_poll_fds(s, NULL, empty ? timeout : 0);
        return drain_inbox(s, ev_buf, ev_cap);
    }
    uint64_t until = mono_ns() + (wait_ms > 2000u ? 2000u : wait_ms) * 1000000uLL, n = 0;
    for (;;) {
        if (ui_shell_core_is_closing(&s->core)) return 0;
        uint64_t now = mono_ns();
        n = poll_once(s, until > now ? (until - now + 999999uLL) / 1000000uLL : 0u, ev_buf, ev_cap);
        now = mono_ns();
        if (n || s->dead || s->stirred || (!s->repeat && s->heard != s->hushed) || now >= until || ui_shell_core_is_closing(&s->core)) return n;
        if (can_repeat(s) && now >= s->repeat_at) repeat_frame(s, now);
        else if (s->kind != UI_SURFACE_WAYLAND && !s->repeat) return n;
    }
}

uint64_t blood_ui_present_frame(
    uint64_t host,
    const QuadInst *quads, uint64_t quad_count,
    const TextRun *runs, uint64_t run_count,
    const uint8_t *text_bytes, uint64_t text_len,
    const ImageInst *images, uint64_t image_count,
    const ClipRect *clips, uint64_t clip_count,
    uint64_t flags
) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu || atomic_load_explicit(&s->dead, memory_order_acquire) || ui_shell_core_is_closing(&s->core)) return 0;
    s->repeat = s->repeated = false;
    s->skip = 0;
    if (s->shoots[0]) {
        uint64_t frame_ns = s->kind == UI_SURFACE_WAYLAND ? frame_time(s, mono_ns()) : mono_ns();
        bool aside = ui_gpu_aside(s->gpu, true);
        bool ok = ui_gpu_render_scene(s->gpu, frame_ns, quads, (uint32_t)quad_count, runs, (uint32_t)run_count, text_bytes, text_len, images, (uint32_t)image_count, clips, (uint32_t)clip_count) != 0u
            && ui_gpu_save_png(s->gpu, s->shoots, s->shoots_cut);
        if (aside) ui_gpu_aside(s->gpu, false);
        s->shoots[0] = '\0';
        return ok ? 1u : 0u;
    }
    bool active = (flags & 1uLL) != 0;
    s->calm = active && (flags & UI_PRESENT_CALM) != 0uLL;
    if (s->calm) s->next_tick_ns = mono_ns() + calm_pace(s);
    else if (active && !s->animating) s->next_tick_ns = mono_ns() + TICK_NS;
    s->animating = active;
    if (s->kind == UI_SURFACE_WAYLAND) {
        uint32_t w = s->w_pt, h = s->h_pt;
        if (!wayland_frame_ready(s) || s->w_pt != w || s->h_pt != h) return 0;
        wayland_request_frame(s);
    }
    uint32_t qn = (uint32_t)(quad_count < UINT32_MAX ? quad_count : UINT32_MAX);
    uint32_t rn = (uint32_t)(run_count < UINT32_MAX ? run_count : UINT32_MAX);
    uint32_t in = (uint32_t)(image_count < UINT32_MAX ? image_count : UINT32_MAX);
    uint32_t cn = (uint32_t)(clip_count < UINT32_MAX ? clip_count : UINT32_MAX);
    uint64_t frame_ns = s->kind == UI_SURFACE_WAYLAND ? frame_time(s, mono_ns()) : mono_ns();
    uint64_t us = ui_gpu_render_scene(s->gpu, frame_ns, quads, qn, runs, rn, text_bytes, text_len, images, in, clips, cn);
    if (us == 0 && s->kind == UI_SURFACE_WAYLAND) wayland_drop_frame(s);
    if (us > 0) {
        s->wl_scale_pending = false;
        s->repeat = ui_gpu_moves(s->gpu);
        s->repeat_at = s->kind == UI_SURFACE_XCB ? frame_ns + calm_pace(s) : 0;
    }
    if (s->kind == UI_SURFACE_WAYLAND && wl_display_flush(s->wl_dpy) < 0 && errno != EAGAIN) {
        shell_die(s);
    }
    return us;
}

uint64_t blood_ui_font(uint64_t host, uint64_t face, const uint8_t *spec, uint64_t spec_len, uint64_t weight) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu || face > 255u) return 0;
    return ui_gpu_register_face(s->gpu, (uint32_t)face, spec, spec_len, (uint32_t)(weight > 3u ? 3u : weight)) ? 1u : 0u;
}

uint64_t blood_ui_image(uint64_t host, uint64_t image, const uint8_t *rgba, uint64_t rgba_len, uint64_t w, uint64_t h) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu || image > UINT32_MAX || w > UINT32_MAX || h > UINT32_MAX) return 0;
    return ui_gpu_upload_image(s->gpu, (uint32_t)image, rgba, rgba_len, (uint32_t)w, (uint32_t)h);
}

uint64_t blood_ui_image_release(uint64_t host, uint64_t image) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu || image == 0 || image > UINT32_MAX) return 0;
    ui_gpu_release_image(s->gpu, (uint32_t)image);
    return 1;
}

uint64_t blood_ui_screenshot(uint64_t host, const uint8_t *path, uint64_t path_len) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu || !path || path_len == 0 || path_len >= 4096u) return 0;
    if (memchr(path, 0, (size_t)path_len) != NULL) return 0;
    char cpath[4096];
    memcpy(cpath, path, (size_t)path_len);
    cpath[path_len] = '\0';
    return ui_gpu_save_png(s->gpu, cpath, NULL) ? 1u : 0u;
}

uint64_t blood_ui_shoot(uint64_t host, const uint8_t *path, uint64_t path_len, uint64_t at, uint64_t size) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu || !path || path_len == 0 || path_len >= sizeof(s->shoots)) return 0;
    if (memchr(path, 0, (size_t)path_len) != NULL) return 0;
    memcpy(s->shoots, path, (size_t)path_len);
    s->shoots[path_len] = '\0';
    s->shoots_cut[0] = (uint32_t)(at >> 32); s->shoots_cut[1] = (uint32_t)at;
    s->shoots_cut[2] = (uint32_t)(size >> 32); s->shoots_cut[3] = (uint32_t)size;
    return 1;
}

static void destroy_shell(LinuxShell *s) {
    if (!s) return;
    ui_gpu_destroy(s->gpu);
    teardown_wayland(s);
    teardown_x11(s);
    compose_close(s);
    if (s->xkb_ctx) xkb_context_unref(s->xkb_ctx);
    if (s->wake_fds[0] >= 0) close(s->wake_fds[0]);
    if (s->wake_fds[1] >= 0) close(s->wake_fds[1]);
    if (s->mu_init) pthread_mutex_destroy(&s->mu);
    blood_ui_flow_close(s->flow);
    free(s);
}

static void close_shell_deferred(void *ptr) {
    destroy_shell((LinuxShell *)ptr);
}

uint64_t blood_ui_close(uint64_t host) {
    (void)ui_host_table_close(&g_shells, host, wake_shell_for_close, close_shell_deferred);
    return 0;
}

uint64_t blood_ui_now_ns(void) { return mono_ns(); }

uint64_t blood_ui_set_title(uint64_t host, const uint8_t *title, uint64_t title_len) {
    BORROW_SHELL(s, host);
    if (!s || s->dead || (title_len > 0uLL && !title)) return 0u;
    size_t tl = 0u;
    if (title && title_len > 0uLL) {
        size_t max_t = title_len < (uint64_t)(sizeof(s->title) - 1u) ? (size_t)title_len : (sizeof(s->title) - 1u);
        const uint8_t *nul = memchr(title, 0, max_t);
        if (nul) max_t = (size_t)(nul - title);
        tl = ui_utf8_clamp(title, max_t, max_t);
        if (tl > 0u) memcpy(s->title, title, tl);
    }
    s->title[tl] = '\0';
    if (s->kind == UI_SURFACE_WAYLAND) wayland_set_title(s);
    else if (s->kind == UI_SURFACE_XCB) x11_set_title(s);
    return s->dead ? 0u : 1u;
}

uint64_t blood_ui_set_cursor(uint64_t host, uint32_t kind) {
    if (kind > UI_CURSOR_CROSSHAIR) return 0u;
    BORROW_SHELL(s, host);
    if (!s || s->dead) return 0u;
    if (s->kind == UI_SURFACE_WAYLAND) return wayland_set_cursor(s, kind);
    return s->kind == UI_SURFACE_HEADLESS ? 1u : 0u;
}

float blood_ui_measure_text(
    uint64_t host, const uint8_t *text, uint64_t text_len, float size_pt, uint64_t weight,
    const uint8_t *family, uint64_t family_len
) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu) return 0.0f;
    return ui_text_measure(
        ui_gpu_text(s->gpu), effective_scale(s), text, text_len, size_pt,
        (uint32_t)(weight < UI_FACE_SLOTS ? weight : 0u), family, family_len
    );
}
uint64_t blood_ui_font_metrics(uint64_t host, float size_pt, uint64_t face, float *out, uint64_t out_cap) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu || !out || out_cap < 4uLL || face > (uint64_t)UINT32_MAX) return 0uLL;
    UiText *t = ui_gpu_text(s->gpu);
    if (!t) return 0uLL;
    float m[4] = { 0 };
    if (!ui_text_font_metrics(t, size_pt, (uint32_t)face, m)) return 0uLL;
    memcpy(out, m, sizeof m);
    return 4uLL;
}
uint64_t blood_ui_picture(
    uint64_t host, uint64_t id, const QuadInst *quads, uint64_t quad_count,
    const TextRun *runs, uint64_t run_count, const uint8_t *bytes, uint64_t byte_len
) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu || id > UINT32_MAX || quad_count > UINT32_MAX || run_count > UINT32_MAX) return 0;
    return ui_gpu_picture(s->gpu, (uint32_t)id, quads, (uint32_t)quad_count, runs, (uint32_t)run_count, bytes, byte_len);
}
uint64_t blood_ui_layer(
    uint64_t host, uint64_t id, const QuadInst *quads, uint64_t quad_count,
    const TextRun *runs, uint64_t run_count, const uint8_t *bytes, uint64_t byte_len,
    const ImageInst *images, uint64_t image_count, const ClipRect *clips, uint64_t clip_count
) {
    BORROW_SHELL(s, host);
    if (!s || !s->gpu || id > UINT32_MAX || quad_count > UINT32_MAX || run_count > UINT32_MAX ||
        image_count > UINT32_MAX || clip_count > UINT32_MAX) return 0;
    return ui_gpu_layer(s->gpu, (uint32_t)id, quads, (uint32_t)quad_count, runs, (uint32_t)run_count, bytes, byte_len,
                        images, (uint32_t)image_count, clips, (uint32_t)clip_count);
}
float blood_ui_scale(uint64_t host) {
    BORROW_SHELL(s, host);
    return s ? s->scale : 0.0f;
}

uint64_t blood_ui_set_ui_scale(uint64_t host, uint64_t scale_milli) {
    BORROW_SHELL(s, host);
    if (!s || s->dead || scale_milli == 0uLL) return 0u;
    if (scale_milli < 750uLL) scale_milli = 750uLL;
    if (scale_milli > 1600uLL) scale_milli = 1600uLL;
    float next_ui = (float)scale_milli / 1000.0f;
    float had = ui_scale_of(s);
    if (fabsf(next_ui - had) < 0.0005f) return 1u;
    s->ui_scale = next_ui;
    uint32_t w = (uint32_t)lroundf((float)s->w_pt * had / next_ui);
    uint32_t h = (uint32_t)lroundf((float)s->h_pt * had / next_ui);
    if (w == s->w_pt && h == s->h_pt) resize_gpu_for_shell(s);
    else set_size(s, w, h);
    return 1u;
}

uint64_t blood_ui_scroll_at_once(uint64_t host, uint64_t on) {
    BORROW_SHELL(s, host);
    if (!s) return 0uLL;
    blood_ui_flow_at_once(s->flow, on != 0uLL);
    return 1uLL;
}

uint64_t blood_ui_calm_pace(uint64_t host, uint64_t ms) {
    BORROW_SHELL(s, host);
    if (!s) return 0uLL;
    s->calm_ns = ms * 1000000uLL;
    return 1uLL;
}

uint64_t blood_ui_spent_ns(void) {
    struct timespec t;
    return clock_gettime(CLOCK_PROCESS_CPUTIME_ID, &t) == 0 ? (uint64_t)t.tv_sec * 1000000000uLL + (uint64_t)t.tv_nsec : 0uLL;
}

__asm__(".symver fmodf_before, fmodf@GLIBC_2.2.5");
__asm__(".symver hypot_before, hypot@GLIBC_2.2.5");
extern float fmodf_before(float a, float b);
extern double hypot_before(double a, double b);
float __wrap_fmodf(float a, float b) { return fmodf_before(a, b); }
double __wrap_hypot(double a, double b) { return hypot_before(a, b); }

uint64_t blood_ui_lean(void) {
    return (uint64_t)(mallopt(M_ARENA_MAX, 2) & mallopt(M_MMAP_THRESHOLD, 256 * 1024) & mallopt(M_TRIM_THRESHOLD, 1024 * 1024));
}

uint64_t blood_ui_lost(uint64_t host) {
    BORROW_SHELL(s, host);
    return s && s->gpu && ui_gpu_lost(s->gpu) ? 1uLL : 0uLL;
}

uint64_t blood_ui_log(const uint8_t *path, uint64_t len) {
    struct stat now, none;
    char to[1024], old[1032];
    if (len == 0 || len >= sizeof(to) || fstat(2, &now) != 0 || stat("/dev/null", &none) != 0 || now.st_rdev != none.st_rdev || !S_ISCHR(now.st_mode)) return 0uLL;
    memcpy(to, path, (size_t)len);
    to[len] = '\0';
    snprintf(old, sizeof(old), "%s.old", to);
    struct stat was;
    if (stat(to, &was) == 0 && was.st_size > 0) rename(to, old);
    int fd = open(to, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0600);
    if (fd < 0) return 0uLL;
    bool ok = dup2(fd, 2) == 2;
    close(fd);
    return ok ? 1uLL : 0uLL;
}

uint64_t blood_ui_frame_busy(uint64_t host) {
    BORROW_SHELL(s, host);
    if (!s || s->dead) return 0uLL;
    s->awaited = !s->repeated && between_frames(s, mono_ns());
    return s->awaited ? 1uLL : 0uLL;
}

uint64_t blood_ui_frame_ns(uint64_t host) {
    uint64_t now = mono_ns();
    BORROW_SHELL(s, host);
    return s && !s->dead && s->kind == UI_SURFACE_WAYLAND ? frame_time(s, now) : now;
}

uint64_t blood_ui_suspended(uint64_t host) {
    BORROW_SHELL(s, host);
    if (!s || s->dead) return 0;
    return s->kind == UI_SURFACE_WAYLAND && wayland_unseen(s);
}

uint64_t blood_ui_ime_preedit(uint64_t host, uint8_t *out, uint64_t out_cap) {
    (void)host; (void)out; (void)out_cap;
    return 0u;
}
uint64_t blood_ui_ime_commit(uint64_t host, uint8_t *out, uint64_t out_cap) {
    (void)host; (void)out; (void)out_cap;
    return 0u;
}
#ifndef UI_LINUX_SHELL_UNITY
UI_LINUX_INTERNAL uint64_t wayland_clipboard_read(LinuxShell *s, uint8_t *out, uint64_t cap);
UI_LINUX_INTERNAL uint64_t wayland_clipboard_write(LinuxShell *s, const uint8_t *text, size_t len);
UI_LINUX_INTERNAL uint64_t wayland_clipboard_beside(LinuxShell *s, uint64_t kind, const uint8_t *bytes, size_t len);
UI_LINUX_INTERNAL uint64_t wayland_drag(LinuxShell *s, float *at);
UI_LINUX_INTERNAL uint64_t wayland_dropped(LinuxShell *s, uint8_t *out, uint64_t cap);
UI_LINUX_INTERNAL uint64_t x11_clipboard_read(LinuxShell *s, uint8_t *out, uint64_t cap);
UI_LINUX_INTERNAL uint64_t x11_clipboard_write(LinuxShell *s, const uint8_t *text, size_t len);
#endif

uint64_t blood_ui_clipboard_read(uint64_t host, uint8_t *out, uint64_t cap) {
    BORROW_SHELL(s, host);
    if (!s || s->dead) return 0uLL;
    if (s->kind == UI_SURFACE_WAYLAND) return wayland_clipboard_read(s, out, cap);
    if (s->kind == UI_SURFACE_XCB) return x11_clipboard_read(s, out, cap);
    return 0uLL;
}

uint64_t blood_ui_clipboard_beside(uint64_t host, uint64_t kind, const uint8_t *bytes, uint64_t len) {
    BORROW_SHELL(s, host);
    if (!s || s->dead || !bytes || len == 0uLL || len > (64uLL * 1024uLL * 1024uLL)) return 0uLL;
    return s->kind == UI_SURFACE_WAYLAND ? wayland_clipboard_beside(s, kind, bytes, (size_t)len) : 0uLL;
}

uint64_t blood_ui_clipboard_write(uint64_t host, const uint8_t *text, uint64_t len) {
    BORROW_SHELL(s, host);
    if (!s || s->dead || (len > 0uLL && !text) || len > (4uLL * 1024uLL * 1024uLL)) return 0uLL;
    if (len > 0uLL && ui_utf8_clamp(text, (size_t)len, (size_t)len) != (size_t)len) return 0uLL;
    if (s->kind == UI_SURFACE_WAYLAND) return wayland_clipboard_write(s, text, (size_t)len);
    if (s->kind == UI_SURFACE_XCB) return x11_clipboard_write(s, text, (size_t)len);
    return 0uLL;
}

uint64_t blood_ui_drag(uint64_t host, float *at, uint64_t len) {
    BORROW_SHELL(s, host);
    if (!s || s->dead || len < 2uLL || s->kind != UI_SURFACE_WAYLAND) return 0uLL;
    return wayland_drag(s, at);
}

uint64_t blood_ui_dropped(uint64_t host, uint8_t *out, uint64_t cap) {
    BORROW_SHELL(s, host);
    if (!s || s->dead || s->kind != UI_SURFACE_WAYLAND) return 0uLL;
    return wayland_dropped(s, out, cap);
}

