#define _GNU_SOURCE
#include <dlfcn.h>
#include <link.h>
#include <poll.h>
#include <stdint.h>
#include <stdlib.h>
#include <time.h>
#include <unistd.h>
#include <sys/syscall.h>
#include <string.h>
#include <wayland-client.h>

static struct wl_display *d;
static struct wl_proxy *mouse;

static void seat(void *unused, struct wl_registry *registry, uint32_t name, const char *type, uint32_t version) {
    static const struct wl_message moves[] = {
        [1] = {"motion_absolute", "uuuuu", NULL}, [2] = {"button", "uuu", NULL},
        [3] = {"axis", "uuf", NULL}, [4] = {"frame", "", NULL},
        [5] = {"axis_source", "u", NULL}, [6] = {"axis_stop", "uu", NULL}
    };
    static const struct wl_interface pointer = {"zwlr_virtual_pointer_v1", 1, 7, moves};
    static const struct wl_interface *types[] = {&wl_seat_interface, &pointer};
    static const struct wl_message create = {"create_virtual_pointer", "?on", types};
    static const struct wl_interface manager = {"zwlr_virtual_pointer_manager_v1", 1, 1, &create};
    if (strcmp(type, manager.name) != 0) return;
    struct wl_proxy *p = wl_registry_bind(registry, name, &manager, 1);
    mouse = wl_proxy_marshal_constructor(p, 0, &pointer, NULL, NULL);
}

static void gone(void *unused, struct wl_registry *registry, uint32_t name) {}

static void pointer(void) {
    static const struct wl_registry_listener listener = {seat, gone};
    d = wl_display_connect(NULL);
    if (!d) _exit(1);
    wl_registry_add_listener(wl_display_get_registry(d), &listener, NULL);
    if (wl_display_roundtrip(d) < 0 || !mouse || wl_display_roundtrip(d) < 0) _exit(1);
}

struct step {
    uint64_t now;
    uint32_t op, value, x, y, width, height;
};

static void send_pointer(struct step s) {
    uint32_t time = s.now / 1000000;
    if (s.op == 1) wl_proxy_marshal(mouse, 1, time, s.x, s.y, s.width, s.height);
    else if (s.op == 2) wl_proxy_marshal(mouse, 2, time, 0x110u, s.value);
    else {
        wl_proxy_marshal(mouse, 5, WL_POINTER_AXIS_SOURCE_FINGER);
        if (s.value) wl_proxy_marshal(mouse, 3, time, 0, wl_fixed_from_int(s.value));
        else wl_proxy_marshal(mouse, 6, time, 0);
    }
    wl_proxy_marshal(mouse, 4);
    if (wl_display_roundtrip(d) < 0) _exit(1);
}

static uintptr_t lo, hi;
static uint64_t now = 60000000000;
static int fd;
static uint64_t frames;

static int executable(struct dl_phdr_info *p, size_t n, void *u) {
    for (unsigned i = 0; i < p->dlpi_phnum; i++) {
        const ElfW(Phdr) *h = p->dlpi_phdr + i;
        if (h->p_type == PT_LOAD && (h->p_flags & PF_X)) {
            lo = p->dlpi_addr + h->p_vaddr;
            hi = lo + h->p_memsz;
            return 1;
        }
    }
    return 0;
}

__attribute__((constructor)) static void start(void) {
    if (getenv("BLUD_DEMO") && getenv("BLUD_STEP_FD")) {
        fd = atoi(getenv("BLUD_STEP_FD"));
        dl_iterate_phdr(executable, NULL);
        unsetenv("LD_PRELOAD");
        pointer();
    }
}

#define APP ((uintptr_t)__builtin_return_address(0) >= lo && (uintptr_t)__builtin_return_address(0) < hi && gettid() == getpid())

static int done(const void *impl, void *target, uint32_t op, const struct wl_message *msg, union wl_argument *args) {
    const struct wl_callback_listener *listener = impl;
    listener->done(wl_proxy_get_user_data(target), target, now / 1000000);
    return 0;
}

int wl_proxy_add_listener(struct wl_proxy *p, void (**impl)(void), void *data) {
    if (APP && !strcmp(wl_proxy_get_class(p), "wl_callback"))
        return wl_proxy_add_dispatcher(p, done, impl, data);
    int (*next)(struct wl_proxy *, void (**)(void), void *) = dlsym(RTLD_NEXT, "wl_proxy_add_listener");
    return next(p, impl, data);
}

int clock_gettime(clockid_t id, struct timespec *t) {
    if ((id == CLOCK_PROCESS_CPUTIME_ID || id == CLOCK_THREAD_CPUTIME_ID) && APP) {
        *t = (struct timespec){0};
        return 0;
    }
    if ((id == CLOCK_MONOTONIC || id == CLOCK_REALTIME) && APP) {
        t->tv_sec = now / 1000000000 + (id == CLOCK_REALTIME ? 1798118400 : 0);
        t->tv_nsec = now % 1000000000;
        return 0;
    }
    return syscall(SYS_clock_gettime, id, t);
}

int wgpuSurfacePresent(void *s) {
    int (*next)(void *) = dlsym(RTLD_NEXT, "wgpuSurfacePresent");
    int ret = next(s);
    frames++;
    return ret;
}

int poll(struct pollfd *p, nfds_t n, int timeout) {
    if (n == 2 && APP) {
        if (frames || (timeout && !syscall(SYS_poll, p, n, 0))) {
            struct step msg;
            if (write(fd, &frames, sizeof frames) != sizeof frames || read(fd, &msg, sizeof msg) != sizeof msg) _exit(1);
            now = msg.now;
            if (msg.op) send_pointer(msg);
            frames = 0;
        }
        timeout = 0;
    }
    return syscall(SYS_poll, p, n, timeout);
}
