#pragma once

#include <jni.h>

#include "android_renderer.h"

#ifdef __cplusplus
extern "C" {
#endif

BLOOD_ANDROID_EXPORT const BloodAndroidRendererOps *blood_android_vulkan_renderer_ops(void);

BloodAndroidRenderer *blood_android_vulkan_create_view(ANativeWindow *, uint32_t, uint32_t, float,
                                                       bool encoded, bool translucent);

BLOOD_ANDROID_EXPORT void blood_android_vulkan_set_jvm(JavaVM *vm);

#ifdef __cplusplus
}
#endif
