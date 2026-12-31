#pragma once
#include "ui_types.h"
#include "ui_host_abi_gen.h"

#define UI_WINDOW_HEADLESS_DAEMON 0x100u

#ifndef UI_MAX_WINDOWS
#define UI_MAX_WINDOWS            16u
#endif

#define UI_CURSOR_DEFAULT   0u
#define UI_CURSOR_POINTER   1u
#define UI_CURSOR_TEXT      2u
#define UI_CURSOR_RESIZE_EW 3u
#define UI_CURSOR_RESIZE_NS 4u
#define UI_CURSOR_RESIZE_NWSE 5u
#define UI_CURSOR_RESIZE_NESW 6u
#define UI_CURSOR_GRABBING  7u
#define UI_CURSOR_CROSSHAIR 8u

#ifndef UI_PRESENT_SYNC_TX
#define UI_PRESENT_SYNC_TX        0x10u
#endif
#define UI_PRESENT_CALM           0x20u
#ifndef UI_PRESENT_OFFSCREEN
#define UI_PRESENT_OFFSCREEN      0x8u
#endif

#define UI_EV_HOTKEY      11u
#define UI_EV_BLUR        12u
#define UI_EV_FOCUS       13u
#define UI_EV_MODS        14u
#define UI_EV_PREEDIT     15u
#define UI_EV_COMMIT      16u
#define UI_EV_A11Y_ACTION 17u
#define UI_EV_KEY_UP      18u
#define UI_EV_REOPEN      19u

#define UI_KEY_TAB        9
#define UI_KEY_ENTER      13
#define UI_KEY_ESCAPE     27
#define UI_KEY_SPACE      32
#define UI_KEY_BACKSPACE  127
#define UI_KEY_UP         0xF700
#define UI_KEY_DOWN       0xF701
#define UI_KEY_LEFT       0xF702
#define UI_KEY_RIGHT      0xF703
#define UI_KEY_F1         0xF704
#define UI_KEY_F2         0xF705
#define UI_KEY_F3         0xF706
#define UI_KEY_F4         0xF707
#define UI_KEY_F5         0xF708
#define UI_KEY_F6         0xF709
#define UI_KEY_F7         0xF70A
#define UI_KEY_F8         0xF70B
#define UI_KEY_F9         0xF70C
#define UI_KEY_F10        0xF70D
#define UI_KEY_F11        0xF70E
#define UI_KEY_F12        0xF70F

#ifndef UI_IME_BUF_CAP
#define UI_IME_BUF_CAP        1024u
#endif

#define UI_MOD_CMD   1u
#define UI_MOD_SHIFT 2u
#define UI_MOD_OPT   4u
#define UI_MOD_CTRL  8u
#define UI_MOD_REPEAT 16u

#define UI_WHEEL_PRECISE          (1u << 22)
#define UI_BUTTON_SHIFT           16u

#define UI_IMAGE_EXTERNAL 0x80000000u
#define UI_MAX_EXTERNAL   64u
#define UI_IMAGE_PICTURE  0x40000000u

#ifndef UI_CAP_DEFINES
#define UI_CAP_DEFINES
#endif
