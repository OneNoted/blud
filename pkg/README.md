# Vendored Blood packages

`ui` comes from [Blood v0.0.22](https://github.com/anomalyco/blood/tree/v0.0.22/pkg/ui) under the MIT license in `LICENSE`. Tests, examples, theme banks and the hosts blud doesn't use are left out.

It lives here because the compiler turns off inline assembly in fetched packages, and `ui` needs it to link its Linux libraries ([#229](https://github.com/anomalyco/blood/issues/229)). Having the source here also lets blud fix gaps in the Linux host.

`ui/tokens`, `ui/authority`, `ui/doc` and `ui/handoff` are unchanged and come from [v0.0.24](https://github.com/anomalyco/blood/tree/v0.0.24/pkg/ui). They have to stay beside `ui`, because a package that owns `ui.` may not share it with a fetched one.

## Changes made here

Carry these over when updating to a newer Blood release, unless it already has them.

| File | Change |
|---|---|
| `ui/linux/wayland_linux.c`, `x11_linux.c`, `shell_linux.c`, `shell_linux.h` | Send a Space key release so a drag can pan the canvas without typing a space |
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
| `ui/ios/surface.blood`, `ui/android/*.blood` | Taken from v0.0.22 for the Android app. `Surface.fresh` and `Surface.repaint` move the comets without drawing again |
| `ui/android/host`, `ui/android/java`, `ui/android/access.blood`, `ui/android/AndroidApp.h` | Taken from Blood's `dev` at 8e21fca, which blends like Android, reports predictive back and keyboard motion, and asks for the display's highest rate. `ui/ui_clips.h` has the two helpers it needs |
| `ui/android/java/org/bloodlang/ui/BloodView.java`, `ui/android/host/vulkan_android.c` | `setWindowListener` says whether the graphics could be started, and `blood_android_chip` names the graphics chip and its driver |
| `ui/android/package.blood`, `ui/android/host/*.c` | Builds the C host here, so the app does not have to copy it. The files are empty on other systems and `host/none` stands in for the two Android libraries, so tests run on a computer |
| `ui/android/view.blood`, `ui/android/editor.blood` | The constants and `Editor.receive_checked` from `dev`, and a colour for the label of an empty field |
| `ui/android/access.blood` | Text the app paints itself is read aloud by what `View.describe` said, and its `HEADING` flag makes a heading |
| `ui/window/core.blood`, `ui/window/shell.blood` | `Window.lent` uploads images during a callback of a host that runs the app |
| `ui/android/host/text_android.c` | Letters advance by their true width, so a monospaced column stays on its grid at every size |
| `ui/android/host/image_store.h` | Images may take 40 MB instead of 16, so a few pictures at the density of a phone fit |
| `ui/android/java/.../BloodView.java` | `setZoom` scales the whole surface, for the system's text size and the app's own |
| `ui/android/java/.../BloodView.java` | Saving waits up to 150 ms for the app instead of 16, so a busy phone does not lose its place |
| `ui/android/editor.blood`, `ui/android/java/.../BloodEditor.java` | A terminal field sends committed input and backspace directly to the shell. The keyboard and editor keep no draft. |
| `ui/android/java/.../BloodEditor.java` | Password fields ask the keyboard not to learn and the system not to fill them in |
| `ui/linux/wayland_linux.c`, `shell_linux.c`, `shell_linux.h`, `ui/ui_host_abi_gen.h`, `ui/host/abi.blood`, `ui/window/core.blood` | `Window.drag` says where files are dragged over the window on Wayland, and `Window.dropped` gives the list that was let go |
| `ui/linux/wayland_linux.c`, `shell_linux.c` | `blood_ui_clipboard_beside` puts html or a picture on the clipboard beside the text |
| `ui/gpu/paint_rect.blood`, `ui/picture.blood` | An image in a `PaintRect` takes the rect's radius and the colour of its fill, also where nothing clips it, and `Window.trace` keeps that colour |
| `ui/routing/projection.blood` | A control that names no other place for its focus ring wears the ring itself, except a text field, which has a caret |
| `ui/view.blood`, `ui/routing/routes.blood` | Tab passes over nodes that only listen, unless `View.tab_stop` says they take the keyboard |
| `ui/linux/wgpu_linux.c`, `pictures_linux.inc` | Two window pictures instead of three, fewer drawing steps, and one picture shown at two sizes in a frame |
| `ui/android/host/text_atlas_android.c`, `.h`, `vulkan_text_android.c` | The sheet that holds drawn lines of text is twice as tall and is reused one strip at a time. Lines still on the screen move along with their strip, so a long scroll draws only new lines instead of the whole screen again. `tools/gauge/atlas.sh` counts it |
| `ui/android/java/.../BloodView.java` | A fling is placed at the time of the frame it is drawn in, not at the time its thread got to run |
| `ui/gpu/paint_rect.blood`, `gpu/encode.blood`, `slab/slab.blood` | `View.paint_lights` names the group whose marks `Window.repaint` may replace. Before, it took the last painted group, whatever that was |
| `ui/linux/shell_linux.c` | A new interface scale keeps the window's size and tells the app how much room is left |
| `ui/android/editor.blood`, `ui/android/java/.../BloodEditor.java` | Pieces of text can be marked and drawn as one tag, removed with one press, and the field reports its own height |
| `ui/android/host/vulkan_android.c`, `image_store.h` | Pictures share one buffer and keep their place in it, so a new one copies only itself. Before, every new picture copied all of them, up to 40 MB, once for each of the two frames |
| `ui/android/host/text_android.c` | Text is drawn on one sheet that stays, and its pixels are read in place, instead of a new bitmap and an array for each piece. The paint keeps its settings while size and face stay the same |
| `ui/android/host/text_atlas_android.c` | Each drawn piece clears its own edge, so taking the oldest strip again no longer wipes and uploads all of it |
| `ui/android/editor.blood`, `ui/android/java/.../BloodEditor.java` | The field never scrolls its text while all of it still fits, and it draws the hint itself, so letters and hint never overlap |
| `ui/inspect/said.blood` | `ui.hear` draws a view without a window and gives back every painted word with its place, so tests can find text over text |

## Terminal

`vt` comes from [Blood v0.0.24](https://github.com/anomalyco/blood/tree/v0.0.24/pkg/vt) under the same MIT license. Its runtime sources are unchanged. The manifest here leaves out tests and uses the local `ui.tokens`. Fetching `vt` would also fetch `ui.tokens`, whose names the copied `ui` already owns.
