#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdbool.h>
#include <stdint.h>
#include <string.h>
#include <wayland-client.h>
#include <webgpu/webgpu.h>

static struct wl_surface *window;
static struct wl_compositor *maker;
static struct wl_region *whole;
static bool shows = true, can;

static void on_global(void *data, struct wl_registry *registry, uint32_t name, const char *kind, uint32_t version) {
    (void)data; (void)version;
    if (!maker && strcmp(kind, "wl_compositor") == 0) maker = wl_registry_bind(registry, name, &wl_compositor_interface, 1);
}

static void on_gone(void *data, struct wl_registry *registry, uint32_t name) { (void)data; (void)registry; (void)name; }

static const struct wl_registry_listener heard = { .global = on_global, .global_remove = on_gone };

static void meet(struct wl_display *display) {
    struct wl_event_queue *queue = wl_display_create_queue(display);
    struct wl_display *own = queue ? wl_proxy_create_wrapper(display) : NULL;
    if (!own) return;
    wl_proxy_set_queue((struct wl_proxy *)own, queue);
    struct wl_registry *registry = wl_display_get_registry(own);
    wl_proxy_wrapper_destroy(own);
    wl_registry_add_listener(registry, &heard, NULL);
    wl_display_roundtrip_queue(display, queue);
    whole = maker ? wl_compositor_create_region(maker) : NULL;
    if (whole) wl_region_add(whole, 0, 0, INT32_MAX, INT32_MAX);
    wl_registry_destroy(registry);
}

WGPUSurface wgpuInstanceCreateSurface(WGPUInstance instance, const WGPUSurfaceDescriptor *about) {
    static WGPUSurface (*real)(WGPUInstance, const WGPUSurfaceDescriptor *);
    if (!real) *(void **)&real = dlsym(RTLD_NEXT, "wgpuInstanceCreateSurface");
    for (const WGPUChainedStruct *c = about ? about->nextInChain : NULL; c && !window; c = c->next) if (c->sType == WGPUSType_SurfaceSourceWaylandSurface) {
        const WGPUSurfaceSourceWaylandSurface *from = (const void *)c;
        window = from->surface;
        meet(from->display);
    }
    return real(instance, about);
}

void blud_back_modes(const WGPUSurfaceCapabilities *caps) {
    for (size_t i = 0; i < caps->alphaModeCount; i++) if (caps->alphaModes[i] == WGPUCompositeAlphaMode_Premultiplied) can = true;
}

bool blud_back_can(void) { return can; }

void blud_back_tell(void) { if (window && whole && can) wl_surface_set_opaque_region(window, shows ? NULL : whole); }

void blud_back_shows(bool on) {
    if (on == shows) return;
    shows = on;
    blud_back_tell();
}
