# Vendored Blood packages

`abi` and `ui` come from [Blood v0.0.20](https://github.com/anomalyco/blood/tree/v0.0.20/pkg) under the MIT license in `LICENSE`. Tests, examples and the hosts blud doesn't use are left out.

They live here because the compiler turns off inline assembly in fetched packages, and `ui` needs it to link its Linux libraries. Having the source here also lets blud fix gaps in the Linux host.

## Changes made here

Carry these over when updating to a newer Blood release, unless it already has them.

| File | Change |
|---|---|
| `ui/linux/wayland_linux.c`, `x11_linux.c`, `shell_linux.c`, `shell_linux.h`, `ui/ui_host_abi.h` | Right and middle buttons, sideways scrolling, and modifier keys on clicks and scrolling |
| `ui/linux/wayland_linux.c`, `shell_linux.c`, `shell_linux.h` | The pointer changes shape on Wayland, so `Window.set_cursor` works |
| `ui/linux/shell_linux.c`, `shell_linux.h` | Dead keys, so é and ` can be typed |
| `ui/view.blood`, `ui/step.blood` | Raw input says when a key repeats, and focus waits for a tile that is still sliding into view |
| `ui/package.blood` and the other manifests | Test batches and the test-only `verify` dependency are left out |
