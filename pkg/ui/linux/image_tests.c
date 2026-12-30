#include "wgpu_linux.c"
#include <assert.h>

static uint32_t solid(UiGpu *g, uint32_t id, uint32_t channel) {
    uint8_t rgba[30 * 30][4] = {0};
    for (uint32_t i = 0; i < 30 * 30; i++) rgba[i][channel] = rgba[i][3] = 255;
    uint32_t uploaded = ui_gpu_upload_image(g, id, rgba[0], sizeof(rgba), 30, 30);
    assert(uploaded && (!id || id == uploaded));
    return uploaded;
}

static void expect_pair(UiGpu *g, uint32_t left) {
    uint8_t bgra[128][256][4];
    assert(ui_gpu_read_pixels(g, bgra[0][0], sizeof(bgra)) == sizeof(bgra));
    for (uint32_t y = 0; y < 128; y++) {
        for (uint32_t x = 0; x < 256; x++) {
            uint32_t channel = x < 128 ? 2 - left : 1;
            for (uint32_t c = 0; c < 4; c++) assert(bgra[y][x][c] == (c == channel || c == 3 ? 255 : 0));
        }
    }
}

int main(void) {
    UiGpu *g = ui_gpu_create(NULL, 256, 128, 1);
    assert(g);
    uint32_t a = solid(g, 0, 0), b = solid(g, 0, 1);
    ImageInst pair[2] = {
        { .rect = {0, 0, 128, 128}, .uv = {0, 0, 1, 1}, .tint = {1, 1, 1, 1}, .image = a, .flags = IMAGE_PULSE },
        { .rect = {128, 0, 128, 128}, .uv = {0, 0, 1, 1}, .tint = {1, 1, 1, 1}, .image = b }
    };
    assert(ui_gpu_render_scene(g, 500000000, NULL, 0, NULL, 0, NULL, 0, pair, 2, NULL, 0));
    expect_pair(g, 0);
    solid(g, a, 2);
    assert(submit_frame(g, now_ns(), 0, true));
    expect_pair(g, 0);
    assert(ui_gpu_render_scene(g, 500000000, NULL, 0, NULL, 0, NULL, 0, pair, 2, NULL, 0));
    expect_pair(g, 2);
    for (uint32_t n = 0; n < 128; n++) {
        for (uint32_t i = 0; i < 10; i++) {
            ui_gpu_release_image(g, a);
            assert(solid(g, 0, 0) == a);
            solid(g, a, 2);
        }
        show_images(g);
        assert(g->images[a - 1].group == g->sheet.group);
        assert(__builtin_popcountll(g->occupied[0]) == 2);
    }
    ui_gpu_release_image(g, a);
    ui_gpu_release_image(g, b);
    show_images(g);
    for (uint32_t i = 0; i < SHEET_ROWS; i++) assert(!g->occupied[i]);
    ui_gpu_destroy(g);
    return 0;
}
