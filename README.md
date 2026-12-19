# AOS — Virtual Android 8.1 Phone

A modern, animated, rootless **VMOS-style Android 8.1 Oreo virtual phone** app built on the open-source **Twoyi** container engine (MPL-2.0), redesigned with a clean **Obsidian + Phosphor Icons** UI/UX.

## Features
- **AOS Control Hub:** Modern dashboard showing live container state (`FIRST BOOT`, `READY`, `RUNNING`), host ARM64 environment, free sandbox storage, and Android 12+ tips.
- **Animated Boot Experience:** Concentric glowing pulse rings with a toggleable live boot console (`BootLogTexture`).
- **Draggable Floating Control Pill:** VMOS-style edge-snapping control ball with quick actions (**AOS Hub**, **Back**, **Import**, **Settings**, **Reboot**, **Power Off**).
- **Virtual Phone Specs:** Configure target refresh rate (`30 / 45 / 60 FPS`) and virtual display density (`Auto / 320 / 420 / 480 DPI`).
- **App Importer:** Searchable installed-app picker with filter chips (**Hide System**, **64-bit Only**) and external APK import.
- **Modern Settings & Diagnostics:** Card-based controls for File Manager, custom `rootfs_3rd.7z` ROM replacement, Factory Reset, and local ZIP bugreport export.
- **Zero Telemetry:** Microsoft AppCenter analytics/crash reporting removed.

## Important Technical Notes
- **Package ID:** `applicationId` stays `io.twoyi` intentionally because the prebuilt Android 8.1 `rootfs.7z` and `libOpenglRender.so` connect over `/data/data/io.twoyi/rootfs/opengles*` UNIX sockets.
- **Architecture:** `arm64-v8a` only (32-bit guest APKs are not supported).
- **Android 12+:** Disable the system **Phantom Process Killer** in Developer Options / ADB if Android stops the virtual OS child processes unexpectedly.

## Automated CI Build
GitHub Actions (`.github/workflows/build.yml`) automatically:
1. Downloads the official Android 8.1 `rootfs.7z` and `rom.ini` from Twoyi `0.5.4` release (no 200 MB binary blobs stored in Git).
2. Builds `libtwoyi.so` from Rust (`app/rs/`) using `cargo-ndk` + NDK r22b (with upstream fallback if Rust toolchain compatibility breaks).
3. Assembles and signs `AOS-v<version>-arm64-phone-64bit.apk` and publishes a GitHub Release.

## License & Attribution
- Licensed under the **Mozilla Public License 2.0 (MPL-2.0)** — see [LICENSE](LICENSE).
- Powered by [twoyi/twoyi](https://github.com/twoyi/twoyi) by weishu (`tiann`).
- UI icons from [Phosphor Icons](https://phosphoricons.com) (MIT License).
