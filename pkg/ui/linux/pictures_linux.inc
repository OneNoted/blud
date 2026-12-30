#define PLACE_BUDGET   1500000uLL
#define LEAST_RASTER   0.6f
#define PICTURE_REST   30000000uLL

typedef struct {
    FrameUniforms frame;
    float         xf[4];
} ViewUniforms;

struct Picture {
    uint32_t       quads, laid, glyphs;
    uint32_t       quad_cap, glyph_cap, epoch;
    uint32_t       frame;
    uint64_t       moved;
    bool           loose, mixed, mixing;
    float          raster, want;
    UiLaidGlyph   *text;
    TextRun       *runs;
    uint8_t       *bytes;
    uint32_t       run_count, fonts;
    uint64_t       byte_len;
    WGPUBuffer     quad_buf, glyph_buf;
    WGPUBindGroup  group;
};

static WGPUBindGroup frame_group(UiGpu *g, WGPUBuffer quads, WGPUBuffer glyphs, WGPUSampler sampler) {
    WGPUBindGroupEntry be[8];
    memset(be, 0, sizeof(be));
    WGPUBuffer bufs[5] = { g->uni_buf, quads, glyphs, g->clip_buf, g->image_buf };
    for (uint32_t b = 0; b < 5; b++) {
        be[b].binding = b;
        be[b].buffer = bufs[b];
        be[b].size = b == 0 ? sizeof(ViewUniforms) : wgpuBufferGetSize(bufs[b]);
    }
    be[5].binding = 5; be[5].textureView = g->atlas_view;
    be[6].binding = 6; be[6].sampler = sampler;
    be[7] = be[0]; be[7].binding = 7;
    WGPUBindGroupDescriptor bgd = WGPU_BIND_GROUP_DESCRIPTOR_INIT;
    bgd.layout = g->frame_bgl; bgd.entryCount = 8; bgd.entries = be;
    return wgpuDeviceCreateBindGroup(g->device, &bgd);
}

static void drop_picture(Picture *p) {
    if (!p) return;
    if (p->group) wgpuBindGroupRelease(p->group);
    if (p->quad_buf) wgpuBufferRelease(p->quad_buf);
    if (p->glyph_buf) wgpuBufferRelease(p->glyph_buf);
    free(p->text);
    free(p->runs);
    free(p->bytes);
    free(p);
}

static Picture *picture_at(UiGpu *g, uint32_t id) {
    uint32_t slot = id & ~UI_IMAGE_PICTURE;
    return (id & UI_IMAGE_PICTURE) && slot && slot <= MAX_PICTURES ? g->pics.all[slot - 1] : NULL;
}

static uint32_t room_for(uint32_t n) {
    uint32_t cap = 64u;
    while (cap < n) cap *= 2u;
    return cap;
}

static void keep_words(Picture *p, const TextRun *runs, uint32_t run_count, const uint8_t *bytes, uint64_t byte_len) {
    free(p->runs);
    free(p->bytes);
    p->runs = run_count ? malloc((size_t)run_count * sizeof(TextRun)) : NULL;
    p->bytes = byte_len ? malloc((size_t)byte_len) : NULL;
    p->run_count = p->runs && (p->bytes || !byte_len) ? run_count : 0u;
    p->byte_len = p->run_count ? byte_len : 0u;
    if (p->run_count) memcpy(p->runs, runs, (size_t)run_count * sizeof(TextRun));
    if (p->byte_len) memcpy(p->bytes, bytes, (size_t)byte_len);
}

static void lay_again(UiGpu *g, Picture *p) {
    p->fonts = ui_text_fonts(g->text);
    if (!p->run_count) return;
    uint32_t n = 0;
    UiLaidGlyph *laid = ui_text_lay(g->text, p->runs, p->run_count, p->bytes, p->byte_len, &n);
    if (n > p->glyph_cap) {
        WGPUBuffer wider = make_buffer(g, WGPUBufferUsage_Storage, (uint64_t)room_for(n) * sizeof(GlyphInst));
        WGPUBindGroup group = wider ? frame_group(g, p->quad_buf, wider, g->linear) : NULL;
        if (!group) {
            if (wider) wgpuBufferRelease(wider);
            free(laid);
            return;
        }
        wgpuBindGroupRelease(p->group);
        wgpuBufferRelease(p->glyph_buf);
        p->group = group;
        p->glyph_buf = wider;
        p->glyph_cap = room_for(n);
    }
    free(p->text);
    p->text = laid;
    p->laid = n;
    p->glyphs = 0;
    p->raster = 0.0f;
}

uint32_t ui_gpu_picture(
    UiGpu *g, uint32_t id, const QuadInst *quads, uint32_t quad_count,
    const TextRun *runs, uint32_t run_count, const uint8_t *bytes, uint64_t byte_len
) {
    if (!g || !g->device) return 0;
    uint32_t slot = (id & ~UI_IMAGE_PICTURE) - 1u;
    if (id == 0) {
        for (slot = 0; slot < MAX_PICTURES && g->pics.all[slot]; slot++) {}
        if (slot == MAX_PICTURES) return 0;
        g->pics.all[slot] = calloc(1, sizeof(Picture));
    }
    if (slot >= MAX_PICTURES || !g->pics.all[slot]) return 0;
    Picture *p = g->pics.all[slot];
    keep_words(p, runs, run_count, bytes, byte_len);
    p->fonts = ui_text_fonts(g->text);
    uint32_t n = 0;
    UiLaidGlyph *laid = ui_text_lay(g->text, runs, run_count, bytes, byte_len, &n);
    free(p->text);
    p->text = laid;
    p->laid = n;
    p->glyphs = 0;
    p->raster = 0.0f;
    p->quads = quad_count;
    if (!p->group || quad_count > p->quad_cap || n > p->glyph_cap || p->quad_cap > 4u * room_for(quad_count) || p->glyph_cap > 4u * room_for(n)) {
        if (p->group) wgpuBindGroupRelease(p->group);
        if (p->quad_buf) wgpuBufferRelease(p->quad_buf);
        if (p->glyph_buf) wgpuBufferRelease(p->glyph_buf);
        p->quad_cap = room_for(quad_count);
        p->glyph_cap = room_for(n);
        p->quad_buf = make_buffer(g, WGPUBufferUsage_Storage, (uint64_t)p->quad_cap * sizeof(QuadInst));
        p->glyph_buf = make_buffer(g, WGPUBufferUsage_Storage, (uint64_t)p->glyph_cap * sizeof(GlyphInst));
        p->group = p->quad_buf && p->glyph_buf ? frame_group(g, p->quad_buf, p->glyph_buf, g->linear) : NULL;
    }
    if (!p->group) { drop_picture(p); g->pics.all[slot] = NULL; return 0; }
    if (quad_count) wgpuQueueWriteBuffer(g->queue, p->quad_buf, 0, quads, (size_t)quad_count * sizeof(QuadInst));
    return UI_IMAGE_PICTURE | (slot + 1u);
}

static bool like(float a, float b) { return fabsf(a - b) <= 0.0002f * b; }

static void place_picture(UiGpu *g, Picture *p, float raster, bool loose) {
    if (p->laid > g->pics.scratch_cap) {
        free(g->pics.scratch);
        g->pics.scratch_cap = room_for(p->laid);
        g->pics.scratch = malloc((size_t)g->pics.scratch_cap * sizeof(GlyphInst));
        if (!g->pics.scratch) { g->pics.scratch_cap = 0; return; }
    }
    p->glyphs = ui_text_place(g->text, p->text, p->laid, raster, loose, g->pics.scratch);
    p->loose = loose;
    p->raster = raster;
    p->epoch = ui_text_epoch(g->text);
    if (p->glyphs) wgpuQueueWriteBuffer(g->queue, p->glyph_buf, 0, g->pics.scratch, (size_t)p->glyphs * sizeof(GlyphInst));
}

static bool moving_image(const UiGpu *g, const ImageInst *m) {
    if (!(m->flags & (IMAGE_TURN | IMAGE_PULSE)) || !(m->tint[3] > 0)) return false;
    blood_f32x4 r = m->rect;
    blood_f32x4 c = (m->flags & UI_FLAG_CLIP_INDEX) ? g->clips[m->flags >> 16u].rect : m->clip;
    if (c[0] == 0 && c[1] == 0 && c[2] == 0 && c[3] == 0) c = (blood_f32x4){ 0, 0, g->width_pt, g->height_pt };
    return r[2] > 0 && r[3] > 0 && c[2] > 0 && c[3] > 0 &&
        r[0] < fminf(c[0] + c[2], g->width_pt) && r[0] + r[2] > fmaxf(c[0], 0) &&
        r[1] < fminf(c[1] + c[3], g->height_pt) && r[1] + r[3] > fmaxf(c[1], 0);
}

static void prepare_pictures(UiGpu *g, uint32_t count, float clock) {
    uint64_t began = now_ns();
    float vw = (float)g->width_pt, vh = (float)g->height_pt;
    ViewUniforms *whole = (ViewUniforms *)g->pics.views;
    g->frame_ix++;
    *whole = (ViewUniforms){ { { vw, vh }, g->scale, clock }, { 0.0f, 0.0f, 1.0f, 1.0f } };
    g->pics.view_count = 1u;
    g->pics.moves = false;
    for (uint32_t i = 0; i < count; i++) {
        ImageInst *m = &g->imgs[i];
        if (!g->pics.moves && moving_image(g, m)) g->pics.moves = true;
        Picture *p = picture_at(g, m->image);
        if (!p) continue;
        float span = m->uv[2] - m->uv[0];
        float zoom = span > 0.0f ? m->rect[2] / span : 0.0f;
        if (!(zoom > 0.0f) || !isfinite(zoom) || g->pics.view_count >= MAX_VIEWS) { m->image = 0u; continue; }
        if (p->fonts != ui_text_fonts(g->text)) lay_again(g, p);
        float want = g->scale * zoom;
        bool first = p->frame != g->frame_ix;
        if (first) {
            if (p->want == 0.0f) p->moved = like(want, g->scale) ? 0u : g->pics.moved;
            else if (!like(p->want, want)) p->moved = g->pics.moved = began;
            p->mixed = p->mixing;
            p->mixing = false;
            p->frame = g->frame_ix;
        } else if (!like(p->want, want)) p->mixing = p->mixed = true;
        bool lost = p->raster == 0.0f || p->epoch != ui_text_epoch(g->text);
        bool moving = p->moved && began - p->moved < PICTURE_REST;
        bool loose = p->mixed || want < LEAST_RASTER || moving;
        bool fits = loose ? p->loose && want < p->raster * 1.25f && want > p->raster * 0.8f : !p->loose && like(p->raster, want);
        if (lost || (!fits && (!moving || now_ns() - began < PLACE_BUDGET))) place_picture(g, p, want, loose);
        float x = m->rect[0] - m->uv[0] * zoom, y = m->rect[1] - m->uv[1] * zoom;
        if (!p->loose && like(p->raster, want)) {
            x = floorf(x * g->scale + 0.51f) / g->scale;
            y = floorf(y * g->scale + 0.51f) / g->scale;
        }
        p->want = want;
        uint32_t view = g->pics.view_count++;
        *(ViewUniforms *)(g->pics.views + view * VIEW_STRIDE) = (ViewUniforms){
            { { vw, vh }, p->raster, 0u }, { x, y, zoom, (float)m->tint[3] },
        };
        m->uv[3] = (float)view;
    }
    for (uint32_t i = 0; i < count; i++) {
        const Picture *p = picture_at(g, g->imgs[i].image);
        if (p) ((ViewUniforms *)(g->pics.views + (uint32_t)g->imgs[i].uv[3] * VIEW_STRIDE))->frame.scale = p->raster;
    }
    wgpuQueueWriteBuffer(g->queue, g->uni_buf, 0, g->pics.views, (size_t)g->pics.view_count * VIEW_STRIDE);
}

typedef struct {
    bool     away, cut;
    uint32_t box[4];
} PictureState;

static void picture_cut(UiGpu *g, WGPURenderPassEncoder rp, PictureState *st, uint32_t x, uint32_t y, uint32_t w, uint32_t h) {
    if (st->cut ? st->box[0] == x && st->box[1] == y && st->box[2] == w && st->box[3] == h : x == 0u && y == 0u && w == g->px_w && h == g->px_h) return;
    wgpuRenderPassEncoderSetScissorRect(rp, x, y, w, h);
    st->cut = x != 0u || y != 0u || w != g->px_w || h != g->px_h;
    st->box[0] = x; st->box[1] = y; st->box[2] = w; st->box[3] = h;
}

static void pictures_done(UiGpu *g, WGPURenderPassEncoder rp, PictureState *st) {
    if (st->away) {
        uint32_t view = 0;
        wgpuRenderPassEncoderSetBindGroup(rp, 0, g->frame_bg, 1, &view);
        st->away = false;
    }
    picture_cut(g, rp, st, 0, 0, g->px_w, g->px_h);
}

static void draw_picture(UiGpu *g, WGPURenderPassEncoder rp, const ImageInst *m, PictureState *st) {
    const Picture *p = picture_at(g, m->image);
    if (!p) return;
    float x0 = 0.0f, y0 = 0.0f, x1 = (float)g->px_w, y1 = (float)g->px_h;
    blood_f32x4 c = (m->flags & 32u) != 0u && (m->flags >> 16u) < MAX_CLIPS ? g->clips[m->flags >> 16u].rect : m->clip;
    if (c[0] != 0.0f || c[1] != 0.0f || c[2] != 0.0f || c[3] != 0.0f) {
        x0 = fmaxf(x0, roundf(c[0] * g->scale));
        y0 = fmaxf(y0, roundf(c[1] * g->scale));
        x1 = fminf(x1, roundf((c[0] + c[2]) * g->scale));
        y1 = fminf(y1, roundf((c[1] + c[3]) * g->scale));
    }
    if (!(x1 > x0) || !(y1 > y0) || (!p->quads && !p->glyphs)) return;
    uint32_t view = (uint32_t)m->uv[3] * VIEW_STRIDE;
    picture_cut(g, rp, st, (uint32_t)x0, (uint32_t)y0, (uint32_t)(x1 - x0), (uint32_t)(y1 - y0));
    wgpuRenderPassEncoderSetBindGroup(rp, 0, p->group, 1, &view);
    st->away = true;
    if (p->quads) {
        wgpuRenderPassEncoderSetPipeline(rp, g->quad_pso);
        wgpuRenderPassEncoderDraw(rp, 6, p->quads, 0, 0);
    }
    if (p->glyphs) {
        wgpuRenderPassEncoderSetPipeline(rp, g->glyph_pso);
        wgpuRenderPassEncoderDraw(rp, 6, p->glyphs, 0, 0);
    }
}

static void drop_pictures(UiGpu *g) {
    for (uint32_t i = 0; i < MAX_PICTURES; i++) drop_picture(g->pics.all[i]);
    free(g->pics.views);
    free(g->pics.scratch);
}
