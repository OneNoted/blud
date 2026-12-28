#pragma once

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#define BLOOD_ANDROID_EV_TICK        1u
#define BLOOD_ANDROID_EV_RESIZE      2u
#define BLOOD_ANDROID_EV_MOVE        3u
#define BLOOD_ANDROID_EV_DOWN        4u
#define BLOOD_ANDROID_EV_UP          5u
#define BLOOD_ANDROID_EV_SCROLL      6u
#define BLOOD_ANDROID_EV_KEY         7u
#define BLOOD_ANDROID_EV_TEXT        8u
#define BLOOD_ANDROID_EV_MENU        9u
#define BLOOD_ANDROID_EV_QUIT        10u
#define BLOOD_ANDROID_EV_HOTKEY      11u
#define BLOOD_ANDROID_EV_BLUR        12u
#define BLOOD_ANDROID_EV_FOCUS       13u
#define BLOOD_ANDROID_EV_MODS        14u
#define BLOOD_ANDROID_EV_PREEDIT     15u
#define BLOOD_ANDROID_EV_COMMIT      16u
#define BLOOD_ANDROID_EV_A11Y_ACTION 17u
#define BLOOD_ANDROID_EV_KEY_UP      18u

#define BLOOD_ANDROID_REQ_WANTS_FRAME    1u
#define BLOOD_ANDROID_REQ_WANTS_KEYBOARD 2u
#define BLOOD_ANDROID_REQ_SNAPSHOT       4u
#define BLOOD_ANDROID_REQ_HANDLED        8u
#define BLOOD_ANDROID_REQ_DRAGGING       16u
#define BLOOD_ANDROID_REQ_BACK           32u
#define BLOOD_ANDROID_REQ_CAPTURE        64u
#define BLOOD_ANDROID_REQ_STOP_FLING     BLOOD_ANDROID_REQ_CAPTURE
#define BLOOD_ANDROID_REQ_BACK_PREVIEW   128u
#define BLOOD_ANDROID_EDITOR_BYTES_SHIFT 8u
#define BLOOD_ANDROID_MAX_EDITOR_BYTES   0x00FFFFFFu

uint64_t blood_android_open(const uint8_t *snapshot, size_t snapshot_len);

bool blood_android_close(uint64_t handle);

uint32_t blood_android_event(
    uint64_t handle,
    uint32_t kind,
    uint32_t mods,
    int32_t a,
    int32_t b,
    uint64_t now_ns,
    bool reduce_motion,
    const uint8_t *text,
    size_t text_len);

uint64_t blood_android_snapshot(uint64_t handle, uint8_t *out, size_t cap);

int32_t blood_last_trap_code(void);

const char *blood_last_trap_msg(void);

#ifdef __cplusplus
}
#endif
