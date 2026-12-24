#pragma once
#include <dirent.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/sysmacros.h>
#include <sys/types.h>
#include <unistd.h>

#if UI_LINUX_HAS_WAYLAND_PROTO && UI_LINUX_HAS_SHELL
#include <wayland-client.h>
#include "third_party/linux-dmabuf-v1-client-protocol.h"

typedef struct {
    struct zwp_linux_dmabuf_v1 *dmabuf;
    dev_t device;
    bool found;
} NearGpu;

static void near_global(void *data, struct wl_registry *registry, uint32_t name, const char *interface, uint32_t version) {
    NearGpu *near = data;
    if (near->dmabuf || version < 4u || strcmp(interface, zwp_linux_dmabuf_v1_interface.name) != 0) return;
    near->dmabuf = wl_registry_bind(registry, name, &zwp_linux_dmabuf_v1_interface, 4u);
}
static void near_gone(void *data, struct wl_registry *registry, uint32_t name) { (void)data; (void)registry; (void)name; }
static void near_done(void *data, struct zwp_linux_dmabuf_feedback_v1 *f) { (void)data; (void)f; }
static void near_table(void *data, struct zwp_linux_dmabuf_feedback_v1 *f, int32_t fd, uint32_t size) { (void)data; (void)f; (void)size; close(fd); }
static void near_main(void *data, struct zwp_linux_dmabuf_feedback_v1 *f, struct wl_array *device) {
    (void)f;
    NearGpu *near = data;
    if (device->size != sizeof(dev_t)) return;
    memcpy(&near->device, device->data, sizeof(dev_t));
    near->found = true;
}
static void near_tranche(void *data, struct zwp_linux_dmabuf_feedback_v1 *f) { (void)data; (void)f; }
static void near_array(void *data, struct zwp_linux_dmabuf_feedback_v1 *f, struct wl_array *a) { (void)data; (void)f; (void)a; }
static void near_flags(void *data, struct zwp_linux_dmabuf_feedback_v1 *f, uint32_t flags) { (void)data; (void)f; (void)flags; }

static bool near_device(struct wl_display *display, dev_t *device) {
    static const struct wl_registry_listener on_registry = { .global = near_global, .global_remove = near_gone };
    static const struct zwp_linux_dmabuf_feedback_v1_listener on_feedback = {
        .done = near_done, .format_table = near_table, .main_device = near_main, .tranche_done = near_tranche,
        .tranche_target_device = near_array, .tranche_formats = near_array, .tranche_flags = near_flags,
    };
    NearGpu near = { 0 };
    struct wl_event_queue *queue = wl_display_create_queue(display);
    struct wl_display *own = queue ? wl_proxy_create_wrapper(display) : NULL;
    if (own) {
        wl_proxy_set_queue((struct wl_proxy *)own, queue);
        struct wl_registry *registry = wl_display_get_registry(own);
        if (registry) {
            wl_registry_add_listener(registry, &on_registry, &near);
            (void)wl_display_roundtrip_queue(display, queue);
            if (near.dmabuf) {
                struct zwp_linux_dmabuf_feedback_v1 *feedback = zwp_linux_dmabuf_v1_get_default_feedback(near.dmabuf);
                if (feedback) {
                    zwp_linux_dmabuf_feedback_v1_add_listener(feedback, &on_feedback, &near);
                    (void)wl_display_roundtrip_queue(display, queue);
                    zwp_linux_dmabuf_feedback_v1_destroy(feedback);
                }
                zwp_linux_dmabuf_v1_destroy(near.dmabuf);
            }
            wl_registry_destroy(registry);
        }
        wl_proxy_wrapper_destroy(own);
    }
    if (queue) wl_event_queue_destroy(queue);
    *device = near.device;
    return near.found;
}
#endif

static bool near_driver(const UiSurface *surf, char *name, size_t cap) {
#if UI_LINUX_HAS_WAYLAND_PROTO && UI_LINUX_HAS_SHELL
    dev_t device = 0;
    if (!surf || surf->kind != UI_SURFACE_WAYLAND || !surf->display || !near_device(surf->display, &device)) return false;
    char link[64], target[256];
    snprintf(link, sizeof(link), "/sys/dev/char/%u:%u/device/driver", major(device), minor(device));
    ssize_t n = readlink(link, target, sizeof(target) - 1u);
    if (n <= 0) return false;
    target[n] = 0;
    const char *slash = strrchr(target, '/');
    snprintf(name, cap, "%s", slash ? slash + 1 : target);
    return true;
#else
    (void)surf; (void)name; (void)cap;
    return false;
#endif
}

static bool near_egl_vendor(const char *want, char *path, size_t cap) {
    static const char *const dirs[] = { "/etc/glvnd/egl_vendor.d", "/usr/share/glvnd/egl_vendor.d" };
    for (size_t i = 0; i < sizeof(dirs) / sizeof(dirs[0]); i++) {
        DIR *dir = opendir(dirs[i]);
        if (!dir) continue;
        bool found = false;
        for (struct dirent *e; !found && (e = readdir(dir));) {
            size_t len = strlen(e->d_name);
            if (!strstr(e->d_name, want) || len < 5u || strcmp(e->d_name + len - 5u, ".json") != 0) continue;
            found = (size_t)snprintf(path, cap, "%s/%s", dirs[i], e->d_name) < cap;
        }
        closedir(dir);
        if (found) return true;
    }
    return false;
}

static bool g_near_drivers, g_near_vendors;

// https://github.com/KhronosGroup/Vulkan-Loader/blob/main/docs/LoaderDriverInterface.md#driver-select-filtering
// https://github.com/NVIDIA/libglvnd/blob/master/src/EGL/icd_enumeration.md
static void near_gpu_only(const UiSurface *surf) {
    char driver[64], vendor[512];
    if (getenv("VK_DRIVER_FILES") || getenv("VK_ICD_FILENAMES") || getenv("VK_LOADER_DRIVERS_SELECT")) return;
    if (!near_driver(surf, driver, sizeof(driver))) return;
    bool nvidia = strcmp(driver, "nvidia") == 0;
    const char *select = nvidia ? "*nvidia*"
        : strcmp(driver, "amdgpu") == 0 ? "*radeon*,*amd*"
        : strcmp(driver, "i915") == 0 || strcmp(driver, "xe") == 0 ? "*intel*" : NULL;
    if (!select) return;
    g_near_drivers = setenv("VK_LOADER_DRIVERS_SELECT", select, 0) == 0;
    if (!nvidia || getenv("__EGL_VENDOR_LIBRARY_FILENAMES") || getenv("__EGL_VENDOR_LIBRARY_DIRS")) return;
    if (near_egl_vendor("nvidia", vendor, sizeof(vendor))) g_near_vendors = setenv("__EGL_VENDOR_LIBRARY_FILENAMES", vendor, 0) == 0;
}

static bool any_gpu(void) {
    if (!g_near_drivers && !g_near_vendors) return false;
    if (g_near_drivers) unsetenv("VK_LOADER_DRIVERS_SELECT");
    if (g_near_vendors) unsetenv("__EGL_VENDOR_LIBRARY_FILENAMES");
    g_near_drivers = g_near_vendors = false;
    return true;
}
