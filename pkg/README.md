# Vendored Blood packages

`abi` and `ui` come from [Blood v0.0.22](https://github.com/anomalyco/blood/tree/v0.0.22/pkg) under the MIT license in `LICENSE`. Tests, examples and the hosts blud doesn't use are left out.

They live here because the compiler turns off inline assembly in fetched packages, and `ui` needs it to link its Linux libraries. Having the source here also lets blud fix gaps in the Linux host.

## Changes made here

Carry these over when updating to a newer Blood release, unless it already has them.

| File | Change |
|---|---|
| `ui/linux/wayland_linux.c`, `x11_linux.c`, `ui/ui_host_abi.h` | Right and middle buttons, sideways scrolling, and telling a touchpad from a wheel |
| `ui/linux/wayland_linux.c`, `shell_linux.c`, `ui/ui_host_abi.h`, `ui/host/abi.blood`, `ui/interaction.blood` | Diagonal resize and grabbing pointer shapes on Wayland |
| `ui/view.blood`, `ui/step.blood` | Raw input says when a key repeats, and focus waits for a tile that is still sliding into view |
| `ui/package.blood` and the other manifests | Test batches and the test-only `verify` dependency are left out |
