#include <stdbool.h>
#include <stdint.h>
#include <string.h>

extern void *ui_text_create(float);
extern void ui_text_destroy(void *);
extern bool ui_text_register_face(void *, uint32_t, const uint8_t *, uint64_t, uint32_t);
extern bool ui_text_begin_frame(void *);
extern uint32_t ui_text_shape(void *, const void *, uint32_t, const uint8_t *, uint64_t, bool, void *, uint32_t, uint32_t, void *, uint32_t *, uint32_t, uint32_t);
extern const uint8_t *ui_text_atlas(const void *);
extern const uint8_t *ui_text_color_atlas(const void *);

void *blud_type_open(void) { return ui_text_create(1.0f); }
void blud_type_close(void *t) { ui_text_destroy(t); }

bool blud_type_set(void *t, uint32_t slot, const uint8_t *name, uint64_t len, uint32_t weight) {
    return ui_text_register_face(t, slot, name, len, weight);
}

int64_t blud_type_shape(void *t, const void *runs, uint64_t n, const uint8_t *text, uint64_t len,
                        void *out, uint64_t cap, void *clips, uint64_t nc, uint8_t *mono, uint64_t nm, uint8_t *color, uint64_t nb) {
    if (!t || !runs || !text || !out || !clips || !mono || !color || !n || n > UINT16_MAX || n != nc ||
        !cap || cap > UINT32_MAX || len > UINT32_MAX || nm != 2048 * 2048 || nb != 1024 * 1024 * 4) return -1;
    ui_text_begin_frame(t);
    for (unsigned attempt = 0; attempt < 2; attempt++) {
        uint32_t count = 0;
        uint32_t drawn = ui_text_shape(t, runs, n, text, len, false, out, 0, cap, clips, &count, nc, 0);
        if (ui_text_begin_frame(t)) continue;
        const uint8_t *a = ui_text_atlas(t), *b = ui_text_color_atlas(t);
        if (!a || count != n || drawn >= cap) return -1;
        memcpy(mono, a, nm);
        if (b) memcpy(color, b, nb);
        return drawn;
    }
    return -1;
}
