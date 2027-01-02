#include <stdbool.h>
#include <stdint.h>

static _Thread_local uint32_t events[256];
static _Thread_local uint64_t count;

uint64_t blud_explore_events(uint32_t *out, uint64_t size) {
    uint64_t n = count < size ? count : size;
    for (uint64_t i = 0; i < n; ++i) out[i] = events[i];
    count = 0;
    return n;
}

enum { TELL = 1 };

bool blud_shell_load(uint64_t vm, uint32_t fault) { return true; }
bool blud_shell_bind(uint32_t slot, const char *owner, const char *name, const char *sig, bool shared) { return true; }
bool blud_shell_monitor(uint32_t slot, bool enter) { return true; }

bool blud_shell_call(uint32_t slot, uint64_t target, const uint64_t *args, uint64_t n, uint64_t *result) {
    if (slot == TELL && n > 0 && count < 256) events[count++] = (uint32_t)args[0];
    *result = 0;
    return true;
}

uint64_t blud_shell_bytes(const uint8_t *data, uint64_t n) { return 1; }
uint64_t blud_shell_string(const uint16_t *data, uint64_t n) { return 1; }
void blud_shell_drop(uint64_t ref) {}
int32_t blud_shell_length(uint64_t ref, bool text) { return 0; }
bool blud_shell_read(uint64_t ref, uint8_t *out, uint64_t n) { return n == 0; }
bool blud_shell_units(uint64_t ref, uint16_t *out, uint64_t n) { return n == 0; }
