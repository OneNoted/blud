#pragma once
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <string.h>

static inline size_t ui_utf8_clamp(const uint8_t *buf, size_t len, size_t max_len) {
    if (!buf || len == 0u || max_len == 0u) return 0u;
    size_t limit = len < max_len ? len : max_len;
    size_t i = 0u;
    while (i < limit) {
        uint8_t b0 = buf[i];
        if (b0 < 0x80u) {
            i += 1u;
        } else if (b0 >= 0xC2u && b0 <= 0xDFu) {
            if (limit - i < 2u || (buf[i + 1u] & 0xC0u) != 0x80u) break;
            i += 2u;
        } else if (b0 >= 0xE0u && b0 <= 0xEFu) {
            if (limit - i < 3u) break;
            uint8_t b1 = buf[i + 1u];
            uint8_t b2 = buf[i + 2u];
            if ((b1 & 0xC0u) != 0x80u || (b2 & 0xC0u) != 0x80u) break;
            if ((b0 == 0xE0u && b1 < 0xA0u) || (b0 == 0xEDu && b1 >= 0xA0u)) break;
            i += 3u;
        } else if (b0 >= 0xF0u && b0 <= 0xF4u) {
            if (limit - i < 4u) break;
            uint8_t b1 = buf[i + 1u];
            uint8_t b2 = buf[i + 2u];
            uint8_t b3 = buf[i + 3u];
            if ((b1 & 0xC0u) != 0x80u || (b2 & 0xC0u) != 0x80u || (b3 & 0xC0u) != 0x80u) break;
            if ((b0 == 0xF0u && b1 < 0x90u) || (b0 == 0xF4u && b1 >= 0x90u)) break;
            i += 4u;
        } else {
            break;
        }
    }
    return i;
}

static inline uint32_t ui_utf8_first_scalar(const uint8_t *buf, size_t len) {
    size_t valid = ui_utf8_clamp(buf, len, len < 4u ? len : 4u);
    if (valid == 0u) return 0u;
    uint8_t b0 = buf[0];
    if (b0 < 0x80u) return (uint32_t)b0;
    if (b0 <= 0xDFu) return (((uint32_t)(b0 & 0x1Fu)) << 6) | (uint32_t)(buf[1] & 0x3Fu);
    if (b0 <= 0xEFu) {
        return (((uint32_t)(b0 & 0x0Fu)) << 12)
             | (((uint32_t)(buf[1] & 0x3Fu)) << 6)
             | (uint32_t)(buf[2] & 0x3Fu);
    }
    return (((uint32_t)(b0 & 0x07u)) << 18)
         | (((uint32_t)(buf[1] & 0x3Fu)) << 12)
         | (((uint32_t)(buf[2] & 0x3Fu)) << 6)
         | (uint32_t)(buf[3] & 0x3Fu);
}

static inline uint32_t ui_utf8_scalar_at(const uint8_t *s, size_t len, size_t i) {
    if (!s || i >= len) return 0u;
    uint32_t cp = ui_utf8_first_scalar(s + i, len - i);
    return (cp != 0u || s[i] == 0u) ? cp : 0xFFFDu;
}
