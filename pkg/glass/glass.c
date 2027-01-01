#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdint.h>
#include <stdbool.h>
#include <webgpu/webgpu.h>

static bool ready;
static uint64_t drawn;

uint64_t blud_glass_drawn(void) { return drawn; }

void blud_back_shows(bool on);

bool blud_back_can(void);

void blud_back_tell(void);

uint64_t blud_glass_ask(uint64_t on) {
    blud_back_shows(on != 0);
    return ready;
}

uint64_t blud_glass_bare(void) { ready = true; return ready; }

void blud_shoot_configure(WGPUSurfaceConfiguration *config);

void wgpuSurfaceConfigure(WGPUSurface surface, const WGPUSurfaceConfiguration *config) {
    static void (*real)(WGPUSurface, const WGPUSurfaceConfiguration *);
    if (!real) *(void **)&real = dlsym(RTLD_NEXT, "wgpuSurfaceConfigure");
    WGPUSurfaceConfiguration own = *config;
    ready = blud_back_can();
    if (ready) own.alphaMode = WGPUCompositeAlphaMode_Premultiplied;
    blud_shoot_configure(&own);
    real(surface, &own);
    blud_back_tell();
}

bool blud_surface_view(WGPUTextureView target);

WGPURenderPassEncoder wgpuCommandEncoderBeginRenderPass(WGPUCommandEncoder encoder, const WGPURenderPassDescriptor *pass) {
    static WGPURenderPassEncoder (*real)(WGPUCommandEncoder, const WGPURenderPassDescriptor *);
    if (!real) *(void **)&real = dlsym(RTLD_NEXT, "wgpuCommandEncoderBeginRenderPass");
    drawn++;
    if (!ready || pass->colorAttachmentCount != 1) return real(encoder, pass);
    WGPURenderPassDescriptor own = *pass;
    WGPURenderPassColorAttachment first = pass->colorAttachments[0];
    if (!blud_surface_view(first.view) && !blud_surface_view(first.resolveTarget)) return real(encoder, pass);
    first.clearValue = (WGPUColor){0};
    own.colorAttachments = &first;
    return real(encoder, &own);
}
