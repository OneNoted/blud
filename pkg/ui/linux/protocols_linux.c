#include "ui_linux.h"

UI_LINUX_DEP_LIB("wayland-client");
#include "third_party/xdg-shell-protocol.c"
#undef WL_PRIVATE
#include "third_party/xdg-decoration-unstable-v1-protocol.c"
#undef WL_PRIVATE
#include "third_party/cursor-shape-v1-protocol.c"
#undef WL_PRIVATE
#include "third_party/linux-dmabuf-v1-protocol.c"
#undef WL_PRIVATE
#include "third_party/pointer-gestures-unstable-v1-protocol.c"
WL_PRIVATE __attribute__((weak)) const struct wl_interface zwp_tablet_tool_v2_interface = {
    .name = "zwp_tablet_tool_v2", .version = 1,
};
