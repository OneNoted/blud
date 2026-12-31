#define _GNU_SOURCE
#include <curl/curl.h>
#include <fcntl.h>
#include <linux/fs.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/stat.h>
#include <unistd.h>
#include <errno.h>

typedef struct Save {
    struct Save *next;
    uint64_t id, got, total, start, end;
    atomic_bool stop;
    int in, out;
    long status;
    CURL *easy;
    CURLM *multi;
    struct curl_slist *request;
    char validator[256];
    bool range, full;
} Save;

static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static Save *active;

uint64_t blud_save_new(uint64_t id) {
    Save *s = calloc(1, sizeof *s);
    if (!s) return 0;
    s->id = id;
    s->in = s->out = -1;
    pthread_mutex_lock(&lock);
    s->next = active;
    active = s;
    pthread_mutex_unlock(&lock);
    return (uintptr_t)s;
}

void blud_save_stop(uint64_t id) {
    pthread_mutex_lock(&lock);
    for (Save *s = active; s; s = s->next)
        if (!id || id == s->id) s->stop = true;
    pthread_mutex_unlock(&lock);
}

void blud_save_free(Save *s) {
    pthread_mutex_lock(&lock);
    Save **p = &active;
    while (*p != s) p = &(*p)->next;
    *p = s->next;
    pthread_mutex_unlock(&lock);
    if (s->easy && s->multi) curl_multi_remove_handle(s->multi, s->easy);
    if (s->easy) curl_easy_cleanup(s->easy);
    if (s->multi) curl_multi_cleanup(s->multi);
    curl_slist_free_all(s->request);
    if (s->in >= 0) close(s->in);
    if (s->out >= 0) close(s->out);
    free(s);
}

uint64_t blud_save_got(Save *s) { return s->got; }
uint64_t blud_save_total(Save *s) { return s->total; }

int blud_save_open(Save *s, const char *path, uint64_t n) {
    s->out = open(path, O_WRONLY | O_CLOEXEC | O_CREAT | O_EXCL, 0600);
    return s->out < 0 ? -1 : 0;
}

int blud_save_file(Save *s, const char *path, uint64_t n, uint64_t cache, const char *mark, uint64_t len) {
    int fd = open(path, O_RDONLY | O_CLOEXEC | O_NONBLOCK);
    struct stat st;
    if (fd < 0) return -1;
    if (fstat(fd, &st) || !S_ISREG(st.st_mode)) { close(fd); return -1; }
    if (cache) {
        char head[4096];
        ssize_t size = read(fd, head, sizeof head);
        char *cut = size > 0 ? memchr(head, '\n', size) : NULL;
        if (!cut || (len && ((uint64_t)(cut - head) != len || memcmp(head, mark, len))) || lseek(fd, cut + 1 - head, SEEK_SET) < 0) { close(fd); return -1; }
        st.st_size -= cut + 1 - head;
    }
    s->in = fd;
    s->total = st.st_size;
    if (!cache && !s->stop && !ioctl(s->out, FICLONE, fd)) s->got = s->total;
    return 0;
}

int blud_save_write(Save *s, const void *buf, uint64_t len) {
    if (s->stop) return -2;
    while (len) {
        ssize_t n = write(s->out, buf, len);
        if (n <= 0) { s->full = true; return -1; }
        len -= n;
        buf = (const char *)buf + n;
        s->got += n;
    }
    return 0;
}

static int copy_step(Save *s) {
    size_t left = s->total - s->got;
    if (!left) return 1;
    ssize_t n = copy_file_range(s->in, NULL, s->out, NULL, left > 4194304 ? 4194304 : left, 0);
    if (n < 0 && (errno == EXDEV || errno == EOPNOTSUPP || errno == EINVAL || errno == ENOSYS)) {
        char buf[65536];
        n = read(s->in, buf, left > sizeof buf ? sizeof buf : left);
        return n > 0 ? blud_save_write(s, buf, n) : -3;
    }
    if (n <= 0) return errno == ENOSPC ? -1 : -3;
    s->got += n;
    return s->got == s->total;
}

static bool number(const char **at, uint64_t *out) {
    const char *p = *at;
    uint64_t n = 0;
    while (*p >= '0' && *p <= '9' && n < UINT64_MAX / 100) n = n * 10 + (*p++ - '0');
    bool read = p > *at && (*p < '0' || *p > '9');
    *at = p;
    *out = n;
    return read;
}

static size_t headers(char *line, size_t size, size_t count, void *ctx) {
    Save *s = ctx;
    size_t n = size * count;
    if (n >= 5 && !strncasecmp(line, "HTTP/", 5)) {
        curl_easy_getinfo(s->easy, CURLINFO_RESPONSE_CODE, &s->status);
        s->range = false;
        if (s->status == 200) {
            if (s->got && (ftruncate(s->out, 0) || lseek(s->out, 0, SEEK_SET) < 0)) { s->full = true; return 0; }
            s->total = s->start = s->got = 0;
            s->validator[0] = 0;
        }
    }
    if (s->status == 200 && n > 6 && n < sizeof s->validator - 12) {
        size_t start = !strncasecmp(line, "ETag:", 5) ? 5 :
            n > 14 && !s->validator[0] && !strncasecmp(line, "Last-Modified:", 14) ? 14 : 0;
        if (start) {
            size_t end = n;
            while (start < end && (line[start] == ' ' || line[start] == '\t')) start++;
            while (end > start && (line[end - 1] == '\n' || line[end - 1] == '\r')) end--;
            if (end > start && (end - start < 2 || strncmp(line + start, "W/", 2)))
                snprintf(s->validator, sizeof s->validator, "If-Range: %.*s", (int)(end - start), line + start);
        }
    }
    if (n > 15 && !strncasecmp(line, "Content-Range:", 14) && s->status == 206) {
        char value[128] = {0};
        if (n >= sizeof value) return 0;
        memcpy(value, line + 14, n - 14);
        const char *at = value + strspn(value, " \t");
        uint64_t first, end, total;
        if (strncasecmp(at, "bytes ", 6)) return 0;
        at += 6;
        if (!number(&at, &first) || *at++ != '-' || !number(&at, &end) || *at++ != '/' || !number(&at, &total) ||
            first != s->start || end < first || end >= total || (s->total && total != s->total)) return 0;
        s->total = total;
        s->end = end + 1;
        s->range = true;
    }
    return n;
}

static size_t body(char *buf, size_t size, size_t count, void *ctx) {
    Save *s = ctx;
    size_t n = size * count;
    if (s->status != 200 && s->status != 206) return n;
    if (s->status == 206 && (!s->range || n > s->end - s->got)) return 0;
    if (!s->total) {
        curl_off_t len = -1;
        curl_easy_getinfo(s->easy, CURLINFO_CONTENT_LENGTH_DOWNLOAD_T, &len);
        if (len > 0) s->total = len;
    }
    return blud_save_write(s, buf, n) ? 0 : n;
}

int blud_save_url(Save *s, const char *url, uint64_t len) {
    if (!s->easy) {
        s->easy = curl_easy_init();
        s->multi = curl_multi_init();
        if (!s->easy || !s->multi) return -4;
        curl_easy_setopt(s->easy, CURLOPT_URL, url);
        curl_easy_setopt(s->easy, CURLOPT_PROTOCOLS_STR, "http,https");
        curl_easy_setopt(s->easy, CURLOPT_REDIR_PROTOCOLS_STR, "https");
        curl_easy_setopt(s->easy, CURLOPT_FOLLOWLOCATION, 1L);
        curl_easy_setopt(s->easy, CURLOPT_MAXREDIRS, 6L);
        curl_easy_setopt(s->easy, CURLOPT_PROXY, "");
        curl_easy_setopt(s->easy, CURLOPT_USERAGENT, "blud");
        curl_easy_setopt(s->easy, CURLOPT_NOSIGNAL, 1L);
        curl_easy_setopt(s->easy, CURLOPT_CONNECTTIMEOUT, 10L);
        curl_easy_setopt(s->easy, CURLOPT_LOW_SPEED_LIMIT, 1L);
        curl_easy_setopt(s->easy, CURLOPT_LOW_SPEED_TIME, 20L);
        curl_easy_setopt(s->easy, CURLOPT_BUFFERSIZE, 262144L);
        curl_easy_setopt(s->easy, CURLOPT_HEADERFUNCTION, headers);
        curl_easy_setopt(s->easy, CURLOPT_HEADERDATA, s);
        curl_easy_setopt(s->easy, CURLOPT_WRITEFUNCTION, body);
        curl_easy_setopt(s->easy, CURLOPT_WRITEDATA, s);
    } else curl_multi_remove_handle(s->multi, s->easy);
    curl_slist_free_all(s->request);
    s->request = NULL;
    if (s->got && s->validator[0]) {
        s->request = curl_slist_append(NULL, s->validator);
        if (!s->request) return -4;
    }
    curl_easy_setopt(s->easy, CURLOPT_HTTPHEADER, s->request);
    s->start = s->got;
    s->status = 0;
    char range[32];
    snprintf(range, sizeof range, "%llu-", (unsigned long long)s->got);
    curl_easy_setopt(s->easy, CURLOPT_RANGE, s->got ? range : NULL);
    return curl_multi_add_handle(s->multi, s->easy) == CURLM_OK ? 0 : -4;
}

int blud_save_step(Save *s) {
    if (s->stop) return -2;
    if (s->in >= 0) return copy_step(s);
    int running, left;
    if (curl_multi_perform(s->multi, &running) != CURLM_OK) return -4;
    if (running) {
        curl_multi_poll(s->multi, NULL, 0, 20, NULL);
        return 0;
    }
    CURLMsg *msg = curl_multi_info_read(s->multi, &left);
    if (s->full) return -1;
    if (!msg || msg->msg != CURLMSG_DONE || msg->data.result != CURLE_OK) return -5;
    if (s->status != 200 && s->status != 206) return s->status > 0 ? s->status : -4;
    if (s->status == 206 && !s->range) return -4;
    return s->total && s->got != s->total ? -5 : 1;
}

int blud_save_publish(Save *s, const char *part, uint64_t pn, const char *path, uint64_t n) {
    if (s->stop) return -2;
    if (s->out >= 0) {
        int fd = s->out;
        s->out = -1;
        if (close(fd)) return -1;
    }
    if (!renameat2(AT_FDCWD, part, AT_FDCWD, path, RENAME_NOREPLACE)) return 1;
    return errno == EEXIST ? 0 : -1;
}
