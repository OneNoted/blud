#ifndef BLUD_SHAPE_LINUX_H
#define BLUD_SHAPE_LINUX_H

#include <ft2build.h>
#include FT_FREETYPE_H
#include <hb.h>
#include <stdbool.h>
#include <stdint.h>

static inline void shape_utf8(hb_font_t *font, FT_Face face, hb_buffer_t *buf, const uint8_t *s, int len) {
    static const hb_feature_t apart[2] = {
        { HB_TAG('l', 'i', 'g', 'a'), 0u, HB_FEATURE_GLOBAL_START, HB_FEATURE_GLOBAL_END },
        { HB_TAG('c', 'l', 'i', 'g'), 0u, HB_FEATURE_GLOBAL_START, HB_FEATURE_GLOBAL_END },
    };
    bool fixed = face && FT_IS_FIXED_WIDTH(face);
    hb_buffer_clear_contents(buf);
    hb_buffer_add_utf8(buf, (const char *)s, len, 0, len);
    hb_buffer_guess_segment_properties(buf);
    hb_shape(font, buf, fixed ? apart : NULL, fixed ? 2u : 0u);
    unsigned int n = 0;
    hb_glyph_info_t *info = hb_buffer_get_glyph_infos(buf, &n);
    hb_glyph_position_t *pos = hb_buffer_get_glyph_positions(buf, &n);
    for (unsigned int i = 0; i < n; i++) {
        uint8_t ch = s[info[i].cluster];
        if (ch != '\t' && ch != '\r' && ch != '\n') continue;
        info[i].codepoint = FT_Get_Char_Index(face, ' ');
        pos[i].x_advance = ch == '\t' ? hb_font_get_glyph_h_advance(font, info[i].codepoint) : 0;
    }
}

#endif
