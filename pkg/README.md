# Vendored Blood packages

`abi` and `ui` come from [Blood v0.0.22](https://github.com/anomalyco/blood/tree/v0.0.22/pkg) under the MIT license in `LICENSE`. Tests, examples and the hosts blud doesn't use are left out.

They live here because the compiler turns off inline assembly in fetched packages, and `ui` needs it to link its Linux libraries. Having the source here also lets blud fix gaps in the Linux host.

## Changes made here

Carry these over when updating to a newer Blood release, unless it already has them.

| File | Change |
|---|---|
| `ui/linux/wayland_linux.c`, `x11_linux.c`, `ui/ui_host_abi.h` | Right and middle buttons, sideways scrolling, and telling a touchpad from a wheel |
| `ui/linux/wayland_linux.c`, `shell_linux.c`, `ui/ui_host_abi.h`, `ui/host/abi.blood`, `ui/interaction.blood` | Diagonal resize and grabbing pointer shapes on Wayland |
| `ui/linux/near_gpu.h`, `wgpu_linux.c`, `protocols_linux.c`, `third_party/linux-dmabuf-v1-*` | Start Vulkan only, and only the driver of the GPU the compositor uses, so Mesa and the other GPU's driver stay out of memory |
| `ui/linux/shell_linux.c`, `shell_linux.h`, `wayland_linux.c` | Merge touchpad scrolling that arrives within one frame, and step animations at the screen's own refresh rate instead of 120 Hz |
| `ui/step.blood`, `ui/app/runner.blood`, `ui/host/abi.blood`, `ui/ui_host_abi.h`, `ui/linux/shell_linux.c` | Draw at 30 frames a second when only a spinner moves |
| `ui/linux/wgpu_linux.c` | Skip shaping and uploading text, boxes and images that are the same as in the last frame |
| `ui/view.blood`, `ui/step.blood` | Raw input says when a key repeats, and focus waits for a tile that is still sliding into view |
| `ui/picture.blood`, `linux/pictures_linux.inc`, `linux/wgpu_linux.c`, `linux/text_linux.c`, `linux/shaders.wgsl.inc`, `gpu/paint_rect.blood` | Pictures: rects and text laid out once and kept on the graphics card. A `PaintRect` that names one moves, scales, clips and fades it with one uniform, and its glyphs are placed again only when the size settles |
| `ui/linux/wgpu_linux.c` | Text that did not change since the last frame is not shaped or uploaded again |
| `ui/linux/shell_linux.c`, `wayland_linux.c`, `shell_linux.h` | On Wayland, animations tick when the display has shown the last frame, not every 8.3 ms |
| `ui/gpu/encode.blood`, `gpu/abi.blood`, `step.blood`, `motion/book.blood` | `Window.repaint` shows the last frame with new marks in the last painted group and no draw, `Scene.tick_ns` keeps the ticks coming, and `View.draw_until` asks for draws until a time |
| `ui/picture.blood` | `Window.trace` copies what was drawn in a part of the window into a picture, so a live view can go on as one while it moves |
| `ui/step.blood`, `gpu/encode.blood`, `app/runner.blood` | `Scene.calm_ns` keeps ticks coming at 30 a second until a time, for small lights that move while everything else rests |
| `ui/linux/wayland_linux.c`, `shell_linux.h`, `protocols_linux.c`, `third_party/pointer-gestures-unstable-v1-*` | A pinch on a touchpad arrives as precise scrolling with Ctrl held |
| `ui/linux/glyphs_linux.inc`, `text_linux.c`, `wgpu_linux.c`, `ui_linux.h` | Emoji in colour, fonts for every script the app's own font lacks, and wide characters that take exactly two cells |
| `ui/package.blood` and the other manifests | Test batches and the test-only `verify` dependency are left out |
| `ui/linux/wayland_linux.c`, `shell_linux.c`, `shell_linux.h`, `ui/ui_host_abi_gen.h`, `ui/host/abi.blood`, `ui/window/core.blood` | `Window.drag` says where files are dragged over the window on Wayland, and `Window.dropped` gives the list that was let go |
| `ui/linux/wayland_linux.c`, `shell_linux.c` | `blood_ui_clipboard_beside` puts html or a picture on the clipboard beside the text |
| `ui/gpu/paint_rect.blood`, `ui/picture.blood` | An image in a `PaintRect` takes the rect's radius and the colour of its fill, also where nothing clips it, and `Window.trace` keeps that colour |
| `ui/routing/projection.blood` | A control that names no other place for its focus ring wears the ring itself |
| `ui/view.blood`, `ui/routing/routes.blood` | Tab passes over nodes that only listen, unless `View.tab_stop` says they take the keyboard |
| `ui/linux/wgpu_linux.c`, `pictures_linux.inc` | Two window pictures instead of three, fewer drawing steps, and one picture shown at two sizes in a frame |
