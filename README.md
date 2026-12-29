# Liquid Glass Launcher (5D Depth • Borderless • Universal 32-bit & 64-bit)

[![Download APK](https://img.shields.io/badge/Download-APK_v1.0.0_(425KB)-00B4D8?style=for-the-badge&logo=android&logoColor=white)](https://github.com/magrerounak194-arch/LiquidGlassLauncher/releases/latest/download/LiquidGlassLauncher-Universal-32-64bit-v1.0.apk)

A lightweight, crash-safe, ultra-smooth Android Home Launcher that transforms **every installed and system app** into **borderless translucent liquid-glass water-droplet icons** — with **zero background box or outer layer**, **no app drawer**, **transparent liquid glass clock**, **3D/4D/5D depth effects**, and **custom wallpaper depth**.

## Direct Download
- **[Download LiquidGlassLauncher-Universal-32-64bit-v1.0.apk](https://github.com/magrerounak194-arch/LiquidGlassLauncher/releases/latest/download/LiquidGlassLauncher-Universal-32-64bit-v1.0.apk)** (`425 KB`, signed with v1 + v2 + v3 schemes)
- Or browse all releases: [Releases Page](https://github.com/magrerounak194-arch/LiquidGlassLauncher/releases)

## Key Features
- **Borderless Liquid Glass Water-Droplet Icons**: Every system & installed app icon is dynamically rendered with glossy curved reflections, Fresnel icy rim highlights, internal caustic refraction glow, and realistic water droplets — with **zero background box, border, or layer** around/behind icons. Smart edge flood-fill strips flat white/solid outer plates while keeping interior details intact.
- **No App Drawer Mode**: All system and installed apps appear directly across swipeable home screen pages + borderless floating bottom dock.
- **Transparent Liquid Glass Clock**: Hollow/translucent crystal typography (`Liquid Glass Digital`, `Minimal Thin Glass`, `Bold Crystal Glass`, `Liquid Analog Orb`, `Hidden`) with Fresnel edges, water-droplet glints, 3D tilt, and date/battery shimmer pill.
- **3D / 4D / 5D Depth Effects Everywhere**: Tilt-reactive 3D perspective, 4D multi-plane parallax (wallpaper, ambient dew bokeh particles, clock, icon rows, dock), and 5D dynamic light caustic sheen + scroll-linked depth.
- **Smooth Sliding & App Open/Close Animations**: 7 page animations (`Liquid Depth 5D`, `3D Glass Cube`, `Carousel Arc`, `Stack Depth`, `Zoom Flip`, `Accordion`, `Classic`) + 4 app launch animations (`Liquid Zoom Spring`, `Glass Fade`, `3D Pop`, `Minimal`).
- **Custom Wallpaper & Depth Effects**: Supports system live/static wallpaper, custom gallery photos (low-RAM safe downsampling), and 4 built-in presets (`Midnight Ocean Glass`, `Emerald Aurora`, `Sunset Prism`, `Obsidian Crystal`) with parallax, glass blur, and dim/vignette controls.
- **Universal 32-bit & 64-bit + All Android Versions**: Pure Dalvik/ART bytecode (no ABI-locked native `.so` libraries) — works on ARMv7 (32-bit), ARM64 (64-bit), x86, and x86_64 across **Android 5.0 (API 21) through Android 15/16 (targetSdk 35)**.
- **RAM-Adaptive & Crash-Safe (2GB / 4GB / 6GB / 8GB+)**: Auto-detects device RAM and tunes icon resolution, LRU bitmap cache, worker threads, blur divisor, and particle count. Includes `CrashGuard` recovery and diagnostic log viewer.

## Build from Source (CLI)
Requires JDK 17/21, Python 3 (Pillow), and Android SDK Build-Tools 35.0.0 (`android-35`):
```bash
chmod +x build.sh
./build.sh
```
Output APK: `LiquidGlassLauncher-Universal-32-64bit-v1.0.apk`

An optional Android Studio project configuration (`build.gradle`, `settings.gradle`, `app/build.gradle`) is also included.
