#pragma once

#include <jni.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <vulkan/vulkan.h>

#include "../../ui_host_abi.h"

#ifdef __cplusplus
extern "C" {
#endif

#define BLOOD_VK_TEXT_FRAMES  2u
#define BLOOD_VK_TEXT_BUCKETS 512u
#ifndef BLOOD_VK_LOG_TAG
#define BLOOD_VK_LOG_TAG      "BloodAndroid"
#endif

#if defined(__GNUC__) || defined(__clang__)
#define BLOOD_VK_INTERNAL __attribute__((visibility("hidden")))
#else
#define BLOOD_VK_INTERNAL
#endif

#define BLOOD_VK_TEXT_FNS(X)                                                      \
    X(CreateImage) X(DestroyImage) X(GetImageMemoryRequirements) X(BindImageMemory) \
    X(CreateImageView) X(DestroyImageView) X(CreateSampler) X(DestroySampler)     \
    X(CreateBuffer) X(DestroyBuffer) X(GetBufferMemoryRequirements)               \
    X(AllocateMemory) X(FreeMemory) X(BindBufferMemory) X(MapMemory) X(UnmapMemory) \
    X(CreateDescriptorSetLayout) X(DestroyDescriptorSetLayout)                    \
    X(CreateDescriptorPool) X(DestroyDescriptorPool)                              \
    X(AllocateDescriptorSets) X(UpdateDescriptorSets)                             \
    X(CreatePipelineLayout) X(DestroyPipelineLayout)                              \
    X(CreateShaderModule) X(DestroyShaderModule)                                  \
    X(CreateGraphicsPipelines) X(DestroyPipeline)                                 \
    X(CmdPipelineBarrier) X(CmdCopyBufferToImage)                                 \
    X(CmdBindPipeline) X(CmdPushConstants)                                        \
    X(CmdBindDescriptorSets) X(CmdBindVertexBuffers)

typedef struct BloodVkText BloodVkText;

typedef struct BloodVkTextVk {
    VkDevice device;
    bool encoded;
    VkPhysicalDeviceMemoryProperties mem_props;
#define BLOOD_VK_TEXT_FIELD(s) PFN_vk##s s;
    BLOOD_VK_TEXT_FNS(BLOOD_VK_TEXT_FIELD)
#undef BLOOD_VK_TEXT_FIELD
} BloodVkTextVk;

typedef struct BloodVkTextPush {
    float viewport_dp[2];
    float scale;
    uint32_t flags;
} BloodVkTextPush;

static_assert(sizeof(BloodVkTextPush) == 16u, "BloodVkTextPush must be 16 bytes");
static_assert(offsetof(BloodVkTextPush, viewport_dp) == 0u, "BloodVkTextPush.viewport_dp");
static_assert(offsetof(BloodVkTextPush, scale) == 8u, "BloodVkTextPush.scale");
static_assert(offsetof(BloodVkTextPush, flags) == 12u, "BloodVkTextPush.flags");

typedef struct BloodVkTextFramePrep {
    uint32_t total_quads;
    uint32_t band_counts[BLOOD_VK_TEXT_BUCKETS];
    uint32_t upload_y0;
    uint32_t upload_y1;
    bool has_upload;
    bool device_lost;
} BloodVkTextFramePrep;

BLOOD_VK_INTERNAL BloodVkText *blood_vk_text_create(
    JavaVM *vm,
    float scale,
    uint32_t max_image_dim_2d,
    const BloodVkTextVk *vk,
    VkRenderPass render_pass,
    bool *out_device_lost);

BLOOD_VK_INTERNAL void blood_vk_text_destroy(BloodVkText *vt, bool safe_to_destroy_gpu);

BLOOD_VK_INTERNAL bool blood_vk_text_rebuild_pipeline(
    BloodVkText *vt,
    VkRenderPass render_pass,
    bool encoded,
    bool *out_device_lost);

struct BloodAndroidFonts;
BLOOD_VK_INTERNAL void blood_vk_text_set_fonts(BloodVkText *vt, struct BloodAndroidFonts *fonts);
BLOOD_VK_INTERNAL void blood_vk_text_set_scale(BloodVkText *vt, float scale);

BLOOD_VK_INTERNAL bool blood_vk_text_prepare(
    BloodVkText *vt,
    uint32_t frame_idx,
    const TextRun *runs,
    uint32_t nr,
    const uint8_t *bytes,
    uint64_t nb,
    const ClipRect *clips,
    uint32_t nc,
    BloodVkTextFramePrep *out);

BLOOD_VK_INTERNAL void blood_vk_text_record_upload(
    const BloodVkText *vt,
    VkCommandBuffer cmd,
    uint32_t frame_idx,
    uint32_t row_y0,
    uint32_t row_y1);

BLOOD_VK_INTERNAL void blood_vk_text_bind(
    const BloodVkText *vt,
    VkCommandBuffer cmd,
    uint32_t frame_idx,
    const BloodVkTextPush *pc);

BLOOD_VK_INTERNAL void blood_vk_text_commit_submit(BloodVkText *vt, bool had_upload);

BLOOD_VK_INTERNAL float blood_vk_text_measure(
    BloodVkText *vt,
    const uint8_t *p,
    uint64_t n,
    float pt,
    uint32_t weight,
    const uint8_t *family,
    uint64_t len);

BLOOD_VK_INTERNAL bool blood_vk_text_font_metrics(
    BloodVkText *vt,
    float size_pt,
    uint32_t face,
    float out[4]);

#ifdef __cplusplus
}
#endif
