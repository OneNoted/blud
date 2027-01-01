#define _GNU_SOURCE
#include <dlfcn.h>
#include <fcntl.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <sys/epoll.h>
#include <sys/eventfd.h>
#include <unistd.h>
#include <wayland-client.h>

enum { MOST = 1 << 20, OFFERS = 8 };

static const char FILES[] = "text/uri-list";
static const struct wl_data_device_listener *device_under;
static const struct wl_data_offer_listener *offer_under;
static struct wl_data_offer *with_files[OFFERS], *offer;
static struct wl_data_device *device;
static void *device_data;
static int watch = -1, bell = -1, from = -1;
static bool leaves, done;
static uint32_t over, way;
static wl_fixed_t at_x, at_y;
static char *text;
static size_t size;

static void ring(void) {
    uint64_t one = 1;
    if (bell >= 0) (void)!write(bell, &one, sizeof one);
}

static void hang_up(void) {
    if (from >= 0) {
        epoll_ctl(watch, EPOLL_CTL_DEL, from, NULL);
        close(from);
    }
    from = -1;
}

static void let_go(bool well) {
    hang_up();
    if (offer && well && way && wl_data_offer_get_version(offer) >= WL_DATA_OFFER_FINISH_SINCE_VERSION) wl_data_offer_finish(offer);
    offer = NULL;
    if (leaves && device_under) device_under->leave(device_data, device);
    leaves = false;
}

static bool has_files(struct wl_data_offer *o, bool forget) {
    for (int i = 0; i < OFFERS; i++) if (o && with_files[i] == o) {
        if (forget) with_files[i] = NULL;
        return true;
    }
    return false;
}

static void on_kind(void *data, struct wl_data_offer *o, const char *kind) {
    static int next;
    if (kind && strcmp(kind, FILES) == 0 && !has_files(o, false)) with_files[next++ % OFFERS] = o;
    if (offer_under->offer) offer_under->offer(data, o, kind);
}

static void on_ways(void *data, struct wl_data_offer *o, uint32_t ways) { if (offer_under->source_actions) offer_under->source_actions(data, o, ways); }
static void on_way(void *data, struct wl_data_offer *o, uint32_t is) {
    if (o == offer) way = is;
    if (offer_under->action) offer_under->action(data, o, is);
}
static const struct wl_data_offer_listener offer_own = { .offer = on_kind, .source_actions = on_ways, .action = on_way };

static void on_offer(void *data, struct wl_data_device *d, struct wl_data_offer *o) {
    (void)has_files(o, true);
    device_under->data_offer(data, d, o);
}

static void on_enter(void *data, struct wl_data_device *d, uint32_t serial, struct wl_surface *s, wl_fixed_t x, wl_fixed_t y, struct wl_data_offer *o) {
    let_go(false);
    done = false;
    bool files = has_files(o, true);
    device_under->enter(data, d, serial, s, x, y, o);
    over = 0;
    if (!files) return;
    wl_data_offer_accept(o, serial, FILES);
    if (wl_data_offer_get_version(o) >= WL_DATA_OFFER_SET_ACTIONS_SINCE_VERSION) wl_data_offer_set_actions(o, WL_DATA_DEVICE_MANAGER_DND_ACTION_COPY, WL_DATA_DEVICE_MANAGER_DND_ACTION_COPY);
    offer = o;
    way = 0;
    over = 1;
    at_x = x;
    at_y = y;
    ring();
}

static void on_leave(void *data, struct wl_data_device *d) {
    if (from >= 0) {
        leaves = true;
        return;
    }
    offer = NULL;
    if (!done) {
        if (over) ring();
        over = 0;
    }
    device_under->leave(data, d);
}

static void on_motion(void *data, struct wl_data_device *d, uint32_t time, wl_fixed_t x, wl_fixed_t y) {
    if (over) {
        at_x = x;
        at_y = y;
        ring();
    }
    device_under->motion(data, d, time, x, y);
}

static void on_drop(void *data, struct wl_data_device *d) {
    int ends[2];
    if (offer && from < 0 && pipe2(ends, O_CLOEXEC) == 0) {
        fcntl(ends[0], F_SETFL, O_NONBLOCK);
        wl_data_offer_receive(offer, FILES, ends[1]);
        close(ends[1]);
        from = ends[0];
        size = 0;
        done = false;
        struct epoll_event e = { .events = EPOLLIN | EPOLLHUP };
        epoll_ctl(watch, EPOLL_CTL_ADD, from, &e);
        over = 2;
        leaves = true;
        ring();
    }
    device_under->drop(data, d);
}

static void on_selection(void *data, struct wl_data_device *d, struct wl_data_offer *o) {
    (void)has_files(o, true);
    device_under->selection(data, d, o);
}

static const struct wl_data_device_listener device_own = { .data_offer = on_offer, .enter = on_enter, .leave = on_leave, .motion = on_motion, .drop = on_drop, .selection = on_selection };

static const struct wl_pointer_listener *pointer_under;
static struct wl_pointer_listener pointer_own;
static bool fine;
static int32_t notches;
static double side;

static void on_source(void *data, struct wl_pointer *p, uint32_t source) {
    fine = source == WL_POINTER_AXIS_SOURCE_FINGER || source == WL_POINTER_AXIS_SOURCE_CONTINUOUS;
    pointer_under->axis_source(data, p, source);
}

static void on_notch(void *data, struct wl_pointer *p, uint32_t axis, int32_t by) {
    if (axis == WL_POINTER_AXIS_HORIZONTAL_SCROLL) notches += by;
    pointer_under->axis_discrete(data, p, axis, by);
}

static void on_axis(void *data, struct wl_pointer *p, uint32_t time, uint32_t axis, wl_fixed_t by) {
    if (axis == WL_POINTER_AXIS_HORIZONTAL_SCROLL) {
        side += fine ? wl_fixed_to_double(by) : notches ? notches * 120.0 : wl_fixed_to_double(by) * 12.0;
        notches = 0;
        ring();
    }
    pointer_under->axis(data, p, time, axis, by);
}

int wl_proxy_add_listener(struct wl_proxy *proxy, void (**calls)(void), void *data) {
    static int (*real)(struct wl_proxy *, void (**)(void), void *);
    if (!real) *(void **)&real = dlsym(RTLD_NEXT, "wl_proxy_add_listener");
    const char *kind = wl_proxy_get_class(proxy);
    if (strcmp(kind, "wl_data_device") == 0) {
        device_under = (const void *)calls;
        device_data = data;
        device = (struct wl_data_device *)proxy;
        return real(proxy, (void (**)(void))&device_own, data);
    }
    if (strcmp(kind, "wl_pointer") == 0) {
        pointer_under = (const void *)calls;
        pointer_own = *pointer_under;
        if (pointer_own.axis_source) pointer_own.axis_source = on_source;
        if (pointer_own.axis_discrete) pointer_own.axis_discrete = on_notch;
        pointer_own.axis = on_axis;
        return real(proxy, (void (**)(void))&pointer_own, data);
    }
    if (strcmp(kind, "wl_data_offer") == 0) {
        offer_under = (const void *)calls;
        return real(proxy, (void (**)(void))&offer_own, data);
    }
    return real(proxy, calls, data);
}

uint64_t blud_drop_open(void) {
    if (watch >= 0) return (uint64_t)watch;
    watch = epoll_create1(EPOLL_CLOEXEC);
    bell = eventfd(0, EFD_NONBLOCK | EFD_CLOEXEC);
    struct epoll_event e = { .events = EPOLLIN };
    epoll_ctl(watch, EPOLL_CTL_ADD, bell, &e);
    return (uint64_t)watch;
}

uint64_t blud_drop_turn(void) {
    uint64_t rang;
    if (bell >= 0) (void)!read(bell, &rang, sizeof rang);
    while (from >= 0) {
        if (!text && !(text = malloc(MOST))) return over;
        ssize_t n = size < MOST ? read(from, text + size, MOST - size) : 0;
        if (n < 0) break;
        if (n == 0) {
            done = true;
            let_go(true);
            over = 3;
            break;
        }
        size += (size_t)n;
    }
    return over;
}

uint64_t blud_drop_side(void) {
    double by = side * 16.0;
    side = 0;
    return (uint64_t)fine << 32 | (uint32_t)(int32_t)(by > 2e6 ? 2e6 : by < -2e6 ? -2e6 : by);
}

uint64_t blud_drop_x(void) { return (uint64_t)(at_x > 0 ? at_x : 0); }
uint64_t blud_drop_y(void) { return (uint64_t)(at_y > 0 ? at_y : 0); }
uint64_t blud_drop_size(void) { return done ? size : 0; }

uint64_t blud_drop_take(uint8_t *to, uint64_t len) {
    uint64_t n = done && len <= size ? len : 0;
    if (n) memcpy(to, text, n);
    free(text);
    text = NULL;
    done = false;
    size = 0;
    over = 0;
    return n;
}
