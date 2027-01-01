#include <malloc.h>
#include <stdint.h>

uint64_t blud_glass_thrift(uint64_t arenas, uint64_t keep) {
#ifdef __GLIBC__
    return (uint64_t)(mallopt(M_ARENA_MAX, (int)arenas) && mallopt(M_TRIM_THRESHOLD, (int)keep) && mallopt(M_MMAP_THRESHOLD, (int)keep));
#else
    return 0;
#endif
}

uint64_t blud_glass_tidy(void) {
#ifdef __GLIBC__
    return (uint64_t)malloc_trim(0);
#else
    return 0;
#endif
}
