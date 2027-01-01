#define _GNU_SOURCE
#include <fcntl.h>
#include <signal.h>
#include <stdint.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

#define ROOM (256 * 1024)

static int book = -1;
static uint64_t wrote;
static struct sigaction was[32];
static const int ends[] = { SIGSEGV, SIGBUS, SIGABRT, SIGFPE, SIGILL, SIGTERM, SIGINT, SIGHUP };

static void last_word(int sig) {
    char line[] = "blud signal: 00\n";
    line[13] = (char)('0' + sig / 10);
    line[14] = (char)('0' + sig % 10);
    if (book >= 0 && write(book, line, sizeof line - 1) < 0) book = -1;
    sigaction(sig, &was[sig], 0);
    if (sig == SIGTERM || sig == SIGINT || sig == SIGHUP || sig == SIGABRT) raise(sig);
}

uint64_t blud_glass_keep(const uint8_t *path, uint64_t len) {
    char name[1024];
    if (book >= 0 || len == 0 || len >= sizeof name) return 0;
    memcpy(name, path, len);
    name[len] = 0;
    book = open(name, O_CREAT | O_TRUNC | O_WRONLY | O_APPEND | O_CLOEXEC | O_NOFOLLOW, 0600);
    if (book < 0) return 0;
    if (!isatty(2)) dup2(book, 2);
    struct sigaction act = { .sa_handler = last_word, .sa_flags = SA_NODEFER | SA_ONSTACK };
    sigemptyset(&act.sa_mask);
    for (unsigned i = 0; i < sizeof ends / sizeof *ends; i++) sigaction(ends[i], &act, &was[ends[i]]);
    return 1;
}

uint64_t blud_glass_note(const uint8_t *text, uint64_t len) {
    if (book < 0) return 0;
    wrote += len;
    if (wrote > ROOM) {
        struct stat now;
        if (fstat(book, &now) == 0 && now.st_size > ROOM && ftruncate(book, 0) < 0) return 0;
        wrote = len;
    }
    return write(book, text, len) == (ssize_t)len;
}
