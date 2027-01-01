#include <stdint.h>

static _Thread_local uint32_t events[256];
static _Thread_local uint64_t count;

uint64_t blud_explore_events(uint32_t *out, uint64_t size) {
    uint64_t n = count < size ? count : size;
    for (uint64_t i = 0; i < n; ++i) out[i] = events[i];
    count = 0;
    return n;
}

uint64_t blud_shell_tell(uint32_t code, uint64_t n, const uint8_t *data, uint64_t len) {
    if (count < 256) events[count++] = code;
    return 0;
}
