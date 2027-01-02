#ifdef __ANDROID__
#include <dlfcn.h>
#include <sys/auxv.h>

__attribute__((visibility("hidden"))) unsigned long getauxval(unsigned long type) {
    static unsigned long (*real)(unsigned long);
    if (type == AT_PLATFORM) return (unsigned long)"aarch64";
    if (!real) real = (unsigned long (*)(unsigned long))dlsym(RTLD_NEXT, "getauxval");
    return real ? real(type) : 0;
}
#endif
