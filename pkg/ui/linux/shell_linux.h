#pragma once
#ifndef _POSIX_C_SOURCE
#define _POSIX_C_SOURCE 200809L
#endif
#include "ui_linux.h"
#include "../ui_utf8.h"
#include "../ui_inbox.h"

#include "third_party/xdg-shell-client-protocol.h"
#include "third_party/xdg-decoration-unstable-v1-client-protocol.h"
#include "third_party/cursor-shape-v1-client-protocol.h"
#include "third_party/pointer-gestures-unstable-v1-client-protocol.h"
#include "../ui_host_table.h"
#include "../ui_shell_core.h"
#include <errno.h>
#include <fcntl.h>
#include <limits.h>
#include <math.h>
#include <poll.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <sys/uio.h>
#include <time.h>
#include <unistd.h>
#include <wayland-client.h>
#include <xcb/xcb.h>
#include <xcb/xcbext.h>
#include <xkbcommon/xkbcommon.h>
#include <xkbcommon/xkbcommon-compose.h>
#include <xkbcommon/xkbcommon-keysyms.h>

#  define UI_LINUX_INTERNAL static

#define INBOX_CAP   256u
#define MAX_OUTPUTS 8u
#define TICK_NS     8333333uLL
#define CALM_TICK_NS 33000000uLL
#define WL_FRAME_WAIT_NS 100000000uLL

#define EV_TICK   1u
#define EV_RESIZE 2u
#define EV_MOVE   3u
#define EV_DOWN   4u
#define EV_UP     5u
#define EV_SCROLL 6u
#define EV_KEY    7u
#define EV_TEXT   8u
#define EV_QUIT   10u
#define EV_BLUR   12u
#define EV_FOCUS  13u
#define EV_MODS   14u

#define MOD_PRIMARY 1u
#define MOD_SHIFT   2u
#define MOD_ALT     4u
#define MOD_SUPER   8u
#define MOD_REPEAT  16u
_Static_assert(MOD_REPEAT == UI_MOD_REPEAT, "MOD_REPEAT must match UI_MOD_REPEAT");

typedef struct LinuxPosts {
    HostEvent ring[INBOX_CAP];
    uint32_t  head, tail;
    uint32_t  lead;
    bool      quit_pending;
    uint32_t  quit_pending_mods;
    uint64_t  quit_pending_ns;
} LinuxPosts;

uint64_t blood_ui_shown_ns(uint64_t previous, uint64_t beat, uint64_t gap, uint64_t now);
uint64_t blood_ui_flow_open(void);
bool     blood_ui_flow_close(uint64_t flow);
void     blood_ui_flow_at_once(uint64_t flow, bool on);
void     blood_ui_flow_stop(uint64_t flow);
bool     blood_ui_flow_busy(uint64_t flow);
bool     blood_ui_flow_coasts(uint64_t flow);
uint32_t blood_ui_flow_mods(uint64_t flow);
void     blood_ui_flow_feed(uint64_t flow, uint32_t ms, uint64_t now, double dx, double dy, uint32_t mods);
void     blood_ui_flow_lift(uint64_t flow, uint32_t ms, uint64_t now, bool coasts);
void     blood_ui_flow_turn(uint64_t flow, uint64_t now, double dx, double dy, uint32_t mods);
uint64_t blood_ui_flow_step(uint64_t flow, uint64_t now);

typedef struct LinuxShell {
    UiSurfaceKind kind;
    UiGpu        *gpu;
    uint32_t      w_pt, h_pt;
    float         scale;
    float         ui_scale;
    bool          fullscreen;
    bool          animating;
    atomic_bool   dead;
    bool          focused;
    uint64_t      next_tick_ns;
    uint64_t      calm_ns;
    char          title[256];

    struct wl_display    *wl_dpy;
    struct wl_registry   *wl_reg;
    struct wl_compositor *wl_comp;
    uint32_t              wl_comp_ver;
    int32_t               wl_buffer_scale;
    bool                  wl_scale_pending;
    struct xdg_wm_base   *xdg_base;
    struct zxdg_decoration_manager_v1 *deco_mgr;
    struct zxdg_toplevel_decoration_v1 *deco;
    struct wl_seat       *wl_seat;
    uint32_t              wl_seat_ver;
    struct wl_keyboard   *wl_kbd;
    struct wl_pointer    *wl_ptr;
    struct wp_cursor_shape_manager_v1 *cur_mgr;
    struct wp_cursor_shape_device_v1 *cur_dev;
    struct zwp_pointer_gestures_v1 *gestures;
    struct zwp_pointer_gesture_pinch_v1 *pinch;
    double pinch_scale;
    uint32_t              cur_kind;
    uint32_t              ptr_serial;
    bool                  ptr_inside;
    bool                  ptr_down;
    struct wl_output     *wl_out[MAX_OUTPUTS];
    int32_t               out_x[MAX_OUTPUTS];
    int32_t               out_y[MAX_OUTPUTS];
    int32_t               out_w_px[MAX_OUTPUTS];
    int32_t               out_h_px[MAX_OUTPUTS];
    int32_t               out_scale[MAX_OUTPUTS];
    uint64_t              out_period[MAX_OUTPUTS];
    uint32_t              out_name[MAX_OUTPUTS];
    bool                  out_shows[MAX_OUTPUTS];
    uint32_t              out_n;
    uint32_t              active_out;
    bool                  has_active_out;
    struct wl_surface    *wl_surf;
    struct xdg_surface   *xdg_surf;
    struct xdg_toplevel  *xdg_top;
    struct wl_callback   *frame_cb;
    bool                  calm;
    bool                  frame_skipped;
    bool                  configured;
    bool                  pending_suspended;
    atomic_bool           suspended;
    struct wl_callback   *probe_cb;
    uint64_t              probe_ns;
    bool                  unseen;
    int32_t               pending_w, pending_h;
    bool                  pending_full;
    bool                  acked_full;
    double                ptr_x, ptr_y;
    bool                  axis_fine;
    double                axis_x, axis_y;
    uint32_t              axis_ms;
    bool                  axis_lift, axis_any;
    uint64_t              flow;
    uint64_t              flow_next_ns;
    double                flow_moved;
    uint32_t              heard, hushed;
    bool                  stirred;
    uint64_t              sent_ns, shown_ns, beat_ns, frame_ns;
    uint32_t              callback_ms;
    bool                  awaited, repeat, repeated;
    uint64_t              repeat_cost, repeat_at, weighed_ns;
    uint32_t              repeats, skipped, skip;
    struct zwp_pointer_gesture_hold_v1 *hold;

    struct xkb_context   *xkb_ctx;
    struct xkb_keymap    *xkb_map;
    struct xkb_state     *xkb_st;
    struct xkb_compose_state *compose;
    bool                  compose_held;
    int32_t               rep_rate;
    int32_t               rep_delay_ms;
    bool                  rep_active;
    uint32_t              rep_key;
    uint64_t              rep_next_ns;
    xcb_connection_t *xcb;
    xcb_window_t      xwin;
    xcb_window_t      xroot;
    uint16_t          xscr_w, xscr_h;
    xcb_atom_t        wm_protocols, wm_delete, net_state, net_full;
    uint32_t          x11_last_rel_time;
    uint8_t           x11_last_rel_detail;
    bool              x11_has_rel;
    bool              repaint_pending;
    uint32_t          repaint_turn;
    bool              x11_has_xkb;
    bool              x11_mods_valid;
    bool              x11_mods_dirty;
    bool              x11_lock_map_empty;
    bool              x11_xkb_shifted_caps_only;
    uint8_t           x11_xkb_ev;
    uint8_t           x11_xkb_core_dev;
    uint8_t           x11_xkb_raw_mods;
    uint32_t          x11_last_mods;
    xcb_atom_t        xkb_rules_names;
    xcb_keysym_t     *x11_syms;
    uint8_t           x11_min_kc;
    uint8_t           x11_max_kc;
    uint8_t           x11_syms_per_kc;
    uint8_t           x11_mod_num_lock;
    uint8_t           x11_mod_mode_switch;
    uint8_t           x11_mod_level3;
    uint8_t           x11_mod_level5;
    uint8_t           x11_mod_preserve;
    uint8_t           x11_lock_mode;
    uint8_t           x11_xkb_mod_num;
    uint8_t           x11_xkb_mod_level3;
    uint8_t           x11_xkb_mod_level5;
    uint64_t          x11_mod_kc_bits[4];
    char             *x11_xkb_names;
    uint16_t          x11_xkb_names_len;

    pthread_mutex_t mu;
    bool            mu_init;
    int             wake_fds[2];
    UiShellCore     core;
    HostEvent inbox[INBOX_CAP];
    uint32_t  head, tail;
    bool      quit_pending;
    uint32_t  quit_pending_mods;
    uint64_t  quit_pending_ns;
    LinuxPosts posts;
    char      shoots[4096];
    uint32_t  shoots_cut[4];
} LinuxShell;

static inline void ui_linux_scrub(uint8_t *buf, size_t len) {
    if (!buf || len == 0u) return;
    volatile uint8_t *p = (volatile uint8_t *)buf;
    for (size_t i = 0u; i < len; i++) p[i] = 0u;
}

UI_LINUX_INTERNAL uint64_t mono_ns(void);
UI_LINUX_INTERNAL void     ui_linux_push(LinuxShell *s, HostEvent ev);
UI_LINUX_INTERNAL void     ui_linux_request_repaint(LinuxShell *s);
UI_LINUX_INTERNAL int      ui_linux_poll_fds(LinuxShell *s, struct pollfd *display, int timeout);
UI_LINUX_INTERNAL void     drain_wake(LinuxShell *s);
UI_LINUX_INTERNAL void     signal_wake(LinuxShell *s);
UI_LINUX_INTERNAL void     set_focus(LinuxShell *s, bool on);
UI_LINUX_INTERNAL int32_t  clamp_fp16(double v);
UI_LINUX_INTERNAL void     push_point(LinuxShell *s, uint32_t kind, uint32_t mods, double x_pt, double y_pt);
UI_LINUX_INTERNAL float    ui_scale_of(const LinuxShell *s);
UI_LINUX_INTERNAL float    effective_scale(const LinuxShell *s);
UI_LINUX_INTERNAL void     ui_linux_wayland_gpu_dims(LinuxShell *s, float es, uint32_t *gw_out, uint32_t *gh_out, float *es_out);
UI_LINUX_INTERNAL void     resize_gpu_for_shell(LinuxShell *s);
UI_LINUX_INTERNAL void     set_size(LinuxShell *s, uint32_t w, uint32_t h);
UI_LINUX_INTERNAL void     shell_die(LinuxShell *s);
UI_LINUX_INTERNAL uint32_t xkb_mods(struct xkb_state *st);
UI_LINUX_INTERNAL void     compose_reset(LinuxShell *s);
UI_LINUX_INTERNAL void     key_down(LinuxShell *s, uint32_t key);
UI_LINUX_INTERNAL void     key_down_sym_repeat(LinuxShell *s, xkb_keysym_t sym, uint32_t text_ch, bool is_repeat);
UI_LINUX_INTERNAL void     key_up(LinuxShell *s, uint32_t key);
UI_LINUX_INTERNAL void     key_down_repeat(LinuxShell *s, uint32_t key, bool is_repeat);

UI_LINUX_INTERNAL void     teardown_wayland(LinuxShell *s);
UI_LINUX_INTERNAL bool     open_wayland(LinuxShell *s);
UI_LINUX_INTERNAL bool     wayland_wait(LinuxShell *s, int timeout);
UI_LINUX_INTERNAL void     wayland_dispatch_pending(LinuxShell *s);
UI_LINUX_INTERNAL void     wayland_request_frame(LinuxShell *s);
UI_LINUX_INTERNAL void     wayland_drop_frame(LinuxShell *s);
UI_LINUX_INTERNAL bool     wayland_frame_ready(LinuxShell *s);
UI_LINUX_INTERNAL void     step_scroll(LinuxShell *s, uint64_t now);
UI_LINUX_INTERNAL void     turn_wheel(LinuxShell *s, uint32_t mods, double dx, double dy);
UI_LINUX_INTERNAL bool     wayland_unseen(LinuxShell *s);
UI_LINUX_INTERNAL uint64_t wayland_toggle_fullscreen(LinuxShell *s);
UI_LINUX_INTERNAL void     wayland_set_title(LinuxShell *s);
UI_LINUX_INTERNAL uint64_t wayland_set_cursor(LinuxShell *s, uint32_t kind);

UI_LINUX_INTERNAL bool     open_x11(LinuxShell *s);
UI_LINUX_INTERNAL void     teardown_x11(LinuxShell *s);
UI_LINUX_INTERNAL void     pump_x11(LinuxShell *s);
UI_LINUX_INTERNAL void     x11_wait(LinuxShell *s, int timeout);
UI_LINUX_INTERNAL uint64_t x11_toggle_fullscreen(LinuxShell *s);
UI_LINUX_INTERNAL void     x11_set_title(LinuxShell *s);

