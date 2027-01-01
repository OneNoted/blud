#include <stdint.h>

#define MARK "blud version:"

static const volatile char stamp[sizeof MARK + 24] = MARK "0.0.0";

uint64_t blud_glass_stamp(uint64_t at) {
    return at < sizeof stamp - sizeof MARK ? (uint8_t)stamp[sizeof MARK - 1 + at] : 0;
}
