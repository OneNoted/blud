#pragma once
#include <stdatomic.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

typedef struct UiShellWake {
    atomic_bool pending;
} UiShellWake;

#define UI_SHELL_WAKE_INIT { false }

static inline void ui_shell_wake_init(UiShellWake *w) {
    if (w) atomic_init(&w->pending, false);
}

static inline bool ui_shell_wake_claim(UiShellWake *w) {
    return w && !atomic_exchange_explicit(&w->pending, true, memory_order_seq_cst);
}

static inline void ui_shell_wake_cancel(UiShellWake *w) {
    if (w) atomic_store_explicit(&w->pending, false, memory_order_seq_cst);
}

static inline void ui_shell_wake_clear(UiShellWake *w) {
    if (w) atomic_store_explicit(&w->pending, false, memory_order_seq_cst);
}

static inline bool ui_shell_wake_is_pending(const UiShellWake *w) {
    return w && atomic_load_explicit(&w->pending, memory_order_acquire);
}

typedef struct UiShellCore {
    atomic_bool   closing;
    UiShellWake   wake;
} UiShellCore;

static inline void ui_shell_core_init(UiShellCore *c) {
    if (!c) return;
    atomic_init(&c->closing, false);
    ui_shell_wake_init(&c->wake);
}

static inline bool ui_shell_core_begin_close(UiShellCore *c) {
    return c && !atomic_exchange_explicit(&c->closing, true, memory_order_acq_rel);
}

static inline bool ui_shell_core_is_closing(const UiShellCore *c) {
    return c && atomic_load_explicit(&c->closing, memory_order_acquire);
}

