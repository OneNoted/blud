# The prebuilt Linux release, patched to run on Nix.
# Update `version` and `hash` with each release:
#   nix store prefetch-file --json https://github.com/OneNoted/blud/releases/download/vVERSION/blud-VERSION-linux-x86_64.tar.gz
{
  lib,
  stdenv,
  fetchurl,
  autoPatchelfHook,
  makeWrapper,
  curl,
  fontconfig,
  freetype,
  harfbuzz,
  libxcb,
  libxkbcommon,
  openssl,
  vulkan-loader,
  wayland,
  libnotify,
  wl-clipboard,
  xdg-utils,
}:

stdenv.mkDerivation (finalAttrs: {
  pname = "blud";
  version = "0.52.1";

  src = fetchurl {
    url = "https://github.com/OneNoted/blud/releases/download/v${finalAttrs.version}/blud-${finalAttrs.version}-linux-x86_64.tar.gz";
    hash = "sha256-vMNhL0COcFPbeNDCL/bXDnxkkxHw6GJkmrJghn+bkbw=";
  };

  nativeBuildInputs = [
    autoPatchelfHook
    makeWrapper
  ];

  buildInputs = [
    curl
    fontconfig
    freetype
    harfbuzz
    libxcb
    libxkbcommon
    stdenv.cc.cc.lib
    wayland
  ];

  # Opened at run time.
  runtimeDependencies = [ openssl ];

  dontConfigure = true;
  dontBuild = true;
  dontStrip = true;

  # install.sh is left out on purpose: without it blud does not try to update
  # itself, so Nix stays in charge of the version.
  installPhase = ''
    runHook preInstall

    install -Dm755 blud $out/lib/blud/blud
    install -Dm755 lib/libwgpu_native.so $out/lib/blud/lib/libwgpu_native.so
    install -Dm644 -t $out/lib/blud/fonts fonts/*
    install -Dm644 -t $out/lib/blud/sounds sounds/*.wav
    if [ -d plates ]; then install -Dm644 -t $out/lib/blud/plates plates/plates.js; fi

    makeWrapper $out/lib/blud/blud $out/bin/blud \
      --suffix PATH : ${
        lib.makeBinPath [
          libnotify
          wl-clipboard
          xdg-utils
        ]
      }

    install -Dm644 blud.desktop $out/share/applications/blud.desktop
    install -Dm644 icon.svg $out/share/icons/hicolor/scalable/apps/blud.svg
    install -Dm644 -t $out/share/licenses/blud LICENSE licenses/*.txt

    runHook postInstall
  '';

  # wgpu loads Vulkan itself, so the loader has to be on its own search path.
  appendRunpaths = [ (lib.makeLibraryPath [ vulkan-loader ]) ];

  meta = {
    description = "Unofficial native app for T3 Code: see which coding agent needs you, and read, answer and steer them all";
    homepage = "https://github.com/OneNoted/blud";
    license = with lib.licenses; [
      mit
      ofl
    ];
    sourceProvenance = [ lib.sourceTypes.binaryNativeCode ];
    platforms = [ "x86_64-linux" ];
    mainProgram = "blud";
  };
})
