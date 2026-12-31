#!/bin/sh
set -eu
cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
sed -E '
    s/fn (.*) -> ([a-z0-9]+)/\2 \1/
    s/(let |var )?([a-zA-Z0-9_]+): ([a-z0-9]+)/\3 \2/g
    s/vec([234])f/vec\1/g
    s/f32/float/g
' ../../../gpu/grains.wgsl.inc > "$tmp/grains.glsl"
pack() {
    out=../$1; shift
    printf '#pragma once\n#include <stdint.h>\n' > "$tmp/out"
    for s in "$@"; do
        glslc -I"$tmp" --target-env=vulkan1.1 -O "$s" -o "$tmp/spv"
        spirv-val --target-env vulkan1.1 "$tmp/spv"
        printf '\nstatic const uint32_t k_blood_android_%s_spv[] = {\n' "$(echo "$s" | tr . _)" >> "$tmp/out"
        od -An -v -tx4 -w32 "$tmp/spv" | sed 's/ \([0-9a-f]*\)/0x\1u,/g' >> "$tmp/out"
        printf '};\n' >> "$tmp/out"
    done
    cp "$tmp/out" "$out"
}
pack shaders_spv.h quad.vert quad.frag
pack shaders_text_spv.h text.vert text.frag
