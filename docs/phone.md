# blud on Android

Use Blood 0.0.30, JDK 17 or newer, zip, the Android SDK with platform 37 and the NDK. Set `ANDROID_HOME` if the SDK is outside `~/Android/Sdk`. Choose a private, persistent `TMPDIR` for the APK and debug key. For repeat installs you can also set `BLUD_PHONE_KEY` to an absolute debug keystore path.

```sh
export BLOOD_TOOLCHAIN=0.0.30
blood pkg fetch
blood test phone front line wire
blood lint phone
sh phone/check.sh
sh phone/build.sh --fast
adb install -r "$TMPDIR/blud-phone/probe.apk"
```

Omit `--fast` for the optimized arm64 build. Both use `io.github.onenoted.blud.next` and keep their own data. The checks and build fetch and verify the same QR reader. Set `BLUD_ZXING` to a local copy for offline use. The pipe and vault checks need an Android platform jar.

## Device checks

An emulator on an x86 computer translates the app, and Blood takes it for an x86 program: nothing can be saved ([the lookup](https://github.com/anomalyco/blood/blob/v0.0.30/std/os/poll.blood#L295-L368)). Build with `BLUD_EMULATOR=1` for it. Only the app for trying things out accepts this.

Pair with a private T3 Code environment. Fold and unfold with a draft open, share a picture, interrupt a send, restart, reconnect and check the server received it once. Try a question from the lock screen.

Build with `BLUD_FRAME_LOG=1` for byte counts per action over all connections. Run `sh phone/frames.sh start`, then `sh phone/frames.sh read` before and after each gesture and across an idle interval. Finish with `sh phone/frames.sh stop`. Compare presentation histograms on the same SurfaceView.

## Releases

`tools/release.sh --dry-run VERSION NEWS` packs and signs the published ID with a temporary key. Releases are built with build-tools 36.0.0, platform `android-37.0` and NDK 30.0.16248370, here and on GitHub. Only the permanent signer can update an installed release. Test that upgrade on a disposable emulator with a private server and verify the computers, drafts, appearance and notification preferences survive.
