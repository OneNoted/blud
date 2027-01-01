#include <features.h>

#if defined(__x86_64__) && defined(__GLIBC__)
extern long blud_strtol(const char *text, char **end, int base);
__asm__(".symver blud_strtol,strtol@GLIBC_2.2.5");

long __isoc23_strtol(const char *text, char **end, int base) { return blud_strtol(text, end, base); }
#else
typedef int blud_elder;
#endif
