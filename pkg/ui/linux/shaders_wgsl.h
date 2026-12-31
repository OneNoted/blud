#pragma once

static const char ui_shaders_wgsl[] = {
#embed "../gpu/grains.wgsl.inc" suffix(,)
#embed "shaders.wgsl.inc" suffix(,)
    0
};
