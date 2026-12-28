#define _GNU_SOURCE
#include <dlfcn.h>
#include <pthread.h>
#include <signal.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

/* Constants and signatures of https://docs.openssl.org/3.5/man3/ and https://docs.openssl.org/4.0/man3/, the same in both. */
enum {
    CTRL_MODE = 33, CTRL_SERVER_NAME = 55, CTRL_LEAST_VERSION = 123, TLS_1_2 = 0x0303,
    MODE_PARTIAL_WRITE = 1, MODE_MOVING_BUFFER = 2, VERIFY_PEER = 1, NO_PARTIAL_WILDCARDS = 4,
    WANTS_READ = 2, WANTS_WRITE = 3, KEY_PAIR = 0x87, UNSIGNED = 2, TEXT = 4, OCTETS = 5, P256 = 415, UNCOMPRESSED = 4
};

typedef struct { const char *key; unsigned type; void *data; size_t size, returned; } param;
typedef struct { void *ssl; int wants_write; } seal;

#define CALLS(X) \
    X(const void *, TLS_client_method, (void)) \
    X(void *, SSL_CTX_new, (const void *)) \
    X(long, SSL_CTX_ctrl, (void *, int, long, void *)) \
    X(int, SSL_CTX_set_default_verify_paths, (void *)) \
    X(int, SSL_CTX_load_verify_locations, (void *, const char *, const char *)) \
    X(void, SSL_CTX_set_verify, (void *, int, void *)) \
    X(void, SSL_CTX_free, (void *)) \
    X(void *, SSL_new, (void *)) \
    X(void, SSL_free, (void *)) \
    X(int, SSL_set_fd, (void *, int)) \
    X(long, SSL_ctrl, (void *, int, long, void *)) \
    X(void *, SSL_get0_param, (void *)) \
    X(int, SSL_set_alpn_protos, (void *, const uint8_t *, unsigned)) \
    X(void, SSL_set_connect_state, (void *)) \
    X(int, SSL_do_handshake, (void *)) \
    X(int, SSL_read_ex, (void *, void *, size_t, size_t *)) \
    X(int, SSL_write_ex, (void *, const void *, size_t, size_t *)) \
    X(int, SSL_shutdown, (void *)) \
    X(int, SSL_get_error, (const void *, int)) \
    X(long, SSL_get_verify_result, (const void *)) \
    X(int, X509_VERIFY_PARAM_set1_host, (void *, const char *, size_t)) \
    X(int, X509_VERIFY_PARAM_set1_ip_asc, (void *, const char *)) \
    X(void, X509_VERIFY_PARAM_set_hostflags, (void *, unsigned)) \
    X(void, ERR_clear_error, (void)) \
    X(void *, EVP_PKEY_CTX_new_from_name, (void *, const char *, const char *)) \
    X(void *, EVP_PKEY_CTX_new_from_pkey, (void *, void *, const char *)) \
    X(void, EVP_PKEY_CTX_free, (void *)) \
    X(int, EVP_PKEY_fromdata_init, (void *)) \
    X(int, EVP_PKEY_fromdata, (void *, void **, int, param *)) \
    X(void, EVP_PKEY_free, (void *)) \
    X(int, EVP_PKEY_sign_init, (void *)) \
    X(int, EVP_PKEY_sign, (void *, uint8_t *, size_t *, const uint8_t *, size_t)) \
    X(int, EVP_PKEY_CTX_set_signature_md, (void *, const void *)) \
    X(const void *, EVP_sha256, (void)) \
    X(void *, EC_GROUP_new_by_curve_name, (int)) \
    X(void, EC_GROUP_free, (void *)) \
    X(const void *, EC_GROUP_get0_order, (const void *)) \
    X(void *, EC_POINT_new, (const void *)) \
    X(void, EC_POINT_free, (void *)) \
    X(int, EC_POINT_mul, (const void *, void *, const void *, const void *, const void *, void *)) \
    X(size_t, EC_POINT_point2oct, (const void *, const void *, int, uint8_t *, size_t, void *)) \
    X(void *, BN_bin2bn, (const uint8_t *, int, void *)) \
    X(void, BN_clear_free, (void *)) \
    X(int, BN_cmp, (const void *, const void *)) \
    X(int, BN_is_zero, (const void *)) \
    X(void, OPENSSL_cleanse, (void *, size_t))

#define SLOT(result, name, arguments) static result (*p_##name) arguments;
CALLS(SLOT)

static pthread_once_t once = PTHREAD_ONCE_INIT;
static int loaded;
static void *shared;

static void *context(const char *roots) {
    void *c = p_SSL_CTX_new(p_TLS_client_method());
    if (!c) return NULL;
    p_SSL_CTX_set_verify(c, VERIFY_PEER, NULL);
    p_SSL_CTX_ctrl(c, CTRL_MODE, MODE_PARTIAL_WRITE | MODE_MOVING_BUFFER, NULL);
    if (p_SSL_CTX_ctrl(c, CTRL_LEAST_VERSION, TLS_1_2, NULL) == 1
        && (roots ? p_SSL_CTX_load_verify_locations(c, roots, NULL) : p_SSL_CTX_set_default_verify_paths(c)) == 1) return c;
    p_SSL_CTX_free(c);
    return NULL;
}

static void load(void) {
    static const char *const names[] = { "libssl.so.4", "libssl.so.3" };
    for (size_t i = 0; i < sizeof names / sizeof *names; i++) {
        void *lib = dlopen(names[i], RTLD_NOW | RTLD_LOCAL);
        if (!lib) continue;
        int all = 1;
#define FIND(result, name, arguments) all &= (*(void **)&p_##name = dlsym(lib, #name)) != NULL;
        CALLS(FIND)
        if (all && (shared = context(NULL))) { loaded = 1; return; }
        dlclose(lib);
    }
}

static int ready(void) {
    pthread_once(&once, load);
    return loaded;
}

static void hold(sigset_t *was) {
    sigset_t pipe;
    sigemptyset(&pipe);
    sigaddset(&pipe, SIGPIPE);
    pthread_sigmask(SIG_BLOCK, &pipe, was);
}

static void let(const sigset_t *was) {
    if (!sigismember(was, SIGPIPE)) {
        sigset_t pipe;
        sigemptyset(&pipe);
        sigaddset(&pipe, SIGPIPE);
        while (sigtimedwait(&pipe, NULL, &(struct timespec){ 0 }) == SIGPIPE) { }
    }
    pthread_sigmask(SIG_SETMASK, was, NULL);
}

uint64_t blud_seal_ready(void) { return (uint64_t)ready(); }

uint64_t blud_seal_open(int32_t fd, const uint8_t *host, uint64_t len, uint64_t is_ip, const uint8_t *roots, uint64_t roots_len) {
    char name[256], file[4096];
    if (!ready() || fd < 0 || len == 0 || len >= sizeof name || roots_len >= sizeof file || memchr(host, 0, len)) return 0;
    memcpy(name, host, len);
    name[len] = 0;
    if (roots_len) memcpy(file, roots, roots_len);
    file[roots_len] = 0;
    static const uint8_t http[] = "\x08http/1.1";
    p_ERR_clear_error();
    void *own = roots_len ? context(file) : NULL;
    if (roots_len && !own) return 0;
    void *ssl = p_SSL_new(own ? own : shared);
    if (own) p_SSL_CTX_free(own);
    if (!ssl) return 0;
    void *rules = p_SSL_get0_param(ssl);
    p_X509_VERIFY_PARAM_set_hostflags(rules, NO_PARTIAL_WILDCARDS);
    int named = is_ip ? p_X509_VERIFY_PARAM_set1_ip_asc(rules, name) : p_X509_VERIFY_PARAM_set1_host(rules, name, len) == 1 && p_SSL_ctrl(ssl, CTRL_SERVER_NAME, 0, name) == 1;
    seal *s = named == 1 && p_SSL_set_alpn_protos(ssl, http, sizeof http - 1) == 0 && p_SSL_set_fd(ssl, fd) == 1 ? calloc(1, sizeof *s) : NULL;
    if (!s) {
        p_SSL_free(ssl);
        return 0;
    }
    p_SSL_set_connect_state(ssl);
    s->ssl = ssl;
    return (uint64_t)(uintptr_t)s;
}

static int64_t ended(seal *s, int result) {
    int why = p_SSL_get_error(s->ssl, result);
    s->wants_write = why == WANTS_WRITE;
    return why == WANTS_READ || why == WANTS_WRITE ? 0 : -1;
}

int64_t blud_seal_shake(uint64_t raw) {
    seal *s = (seal *)(uintptr_t)raw;
    sigset_t was;
    s->wants_write = 0;
    hold(&was);
    p_ERR_clear_error();
    int r = p_SSL_do_handshake(s->ssl);
    int64_t out = r == 1 ? (p_SSL_get_verify_result(s->ssl) == 0 ? 1 : -1) : ended(s, r);
    let(&was);
    return out;
}

int64_t blud_seal_read(uint64_t raw, uint8_t *out, uint64_t room) {
    seal *s = (seal *)(uintptr_t)raw;
    size_t n = 0;
    sigset_t was;
    s->wants_write = 0;
    hold(&was);
    p_ERR_clear_error();
    int r = p_SSL_read_ex(s->ssl, out, room, &n);
    int64_t got = r == 1 ? (int64_t)n : ended(s, r);
    let(&was);
    return got;
}

int64_t blud_seal_write(uint64_t raw, const uint8_t *bytes, uint64_t len) {
    seal *s = (seal *)(uintptr_t)raw;
    if (len == 0) return 0;
    size_t n = 0;
    sigset_t was;
    s->wants_write = 0;
    hold(&was);
    p_ERR_clear_error();
    int r = p_SSL_write_ex(s->ssl, bytes, len, &n);
    int64_t sent = r == 1 ? (int64_t)n : ended(s, r);
    let(&was);
    return sent;
}

uint64_t blud_seal_wants_write(uint64_t raw) { return (uint64_t)((seal *)(uintptr_t)raw)->wants_write; }

void blud_seal_close(uint64_t raw, uint64_t kindly) {
    seal *s = (seal *)(uintptr_t)raw;
    sigset_t was;
    hold(&was);
    p_ERR_clear_error();
    if (kindly) (void)p_SSL_shutdown(s->ssl);
    p_SSL_free(s->ssl);
    let(&was);
    free(s);
}

uint64_t blud_seal_point(const uint8_t *secret, uint64_t len, uint8_t *out, uint64_t room) {
    if (!ready() || len != 32 || room != 65) return 0;
    void *group = p_EC_GROUP_new_by_curve_name(P256), *k = p_BN_bin2bn(secret, 32, NULL), *point = group ? p_EC_POINT_new(group) : NULL;
    uint64_t made = 0;
    if (group && k && point && !p_BN_is_zero(k) && p_BN_cmp(k, p_EC_GROUP_get0_order(group)) < 0 && p_EC_POINT_mul(group, point, k, NULL, NULL, NULL) == 1)
        made = p_EC_POINT_point2oct(group, point, UNCOMPRESSED, out, 65, NULL);
    if (point) p_EC_POINT_free(point);
    if (k) p_BN_clear_free(k);
    if (group) p_EC_GROUP_free(group);
    return made;
}

uint64_t blud_seal_sign(const uint8_t *secret, uint64_t len, const uint8_t *digest, uint64_t digest_len, uint8_t *out, uint64_t room) {
    uint8_t point[65], little[32];
    if (digest_len != 32 || blud_seal_point(secret, len, point, sizeof point) != sizeof point) return 0;
    for (int i = 0; i < 32; i++) little[i] = secret[31 - i];
    param facts[] = {
        { "group", TEXT, "prime256v1", 10, (size_t)-1 },
        { "pub", OCTETS, point, sizeof point, (size_t)-1 },
        { "priv", UNSIGNED, little, sizeof little, (size_t)-1 },
        { 0 }
    };
    void *key = NULL, *maker = p_EVP_PKEY_CTX_new_from_name(NULL, "EC", NULL), *pen = NULL;
    size_t n = room;
    uint64_t made = 0;
    if (maker && p_EVP_PKEY_fromdata_init(maker) == 1 && p_EVP_PKEY_fromdata(maker, &key, KEY_PAIR, facts) == 1
        && (pen = p_EVP_PKEY_CTX_new_from_pkey(NULL, key, NULL)) && p_EVP_PKEY_sign_init(pen) == 1
        && p_EVP_PKEY_CTX_set_signature_md(pen, p_EVP_sha256()) == 1 && p_EVP_PKEY_sign(pen, out, &n, digest, 32) == 1) made = n;
    if (pen) p_EVP_PKEY_CTX_free(pen);
    if (maker) p_EVP_PKEY_CTX_free(maker);
    if (key) p_EVP_PKEY_free(key);
    p_OPENSSL_cleanse(little, sizeof little);
    return made;
}
