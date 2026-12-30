# Liquid Glass Launcher (5D Depth • Borderless • Universal 32-bit & 64-bit)

[![Download APK](https://img.shields.io/badge/Download-APK_v1.1.0_(437KB)-00B4D8?style=for-the-badge&logo=android&logoColor=white)](https://github.com/magrerounak194-arch/LiquidGlassLauncher/raw/main/releases/LiquidGlassLauncher-Universal-32-64bit-v1.1.apk)

A lightweight, crash-safe, ultra-smooth Android Home Launcher that transforms **every installed and system app** into **borderless translucent liquid-glass water-droplet icons** — with **zero background box or white plate**, **no app drawer**, **blurred transparent water-drop liquid glass clock**, **7 icon themes**, **3D/4D/5D depth effects**, and **custom Home + Lock Screen Live Depth Wallpapers**.

## Direct Download
- **[Download LiquidGlassLauncher-Universal-32-64bit-v1.1.apk](https://github.com/magrerounak194-arch/LiquidGlassLauncher/raw/main/releases/LiquidGlassLauncher-Universal-32-64bit-v1.1.apk)** (`437 KB`, signed with v1 + v2 + v3 schemes — upgrades directly over v1.0.0!)
- Previous version: [v1.0.0 APK](https://github.com/magrerounak194-arch/LiquidGlassLauncher/raw/main/releases/LiquidGlassLauncher-Universal-32-64bit-v1.0.apk)
- All releases: [Releases Page](https://github.com/magrerounak194-arch/LiquidGlassLauncher/releases)

## What's New in v1.1.0
- **White Background Fix (Icon Engine v2)**: Aggressively strips white, off-white, and light-gray adaptive backgrounds AND baked-in white circles/squircles inside transparent borders (Samsung/MIUI/ColorOS/Pixel), plus 2-pass anti-aliased white-halo cleanup — while preserving inner whites (like Chrome's inner white ring or WhatsApp's white handset!).
- **7 Liquid Glass Icon Themes**: `Crystal Clear (Photo Style)`, `Aqua Frost Glass`, `Obsidian Dark Glass`, `Neon Prism 5D`, `Rose Gold Liquid`, `Emerald Dew`, and `Pure Transparent Ghost` (also accessible directly from the Home screen long-press menu!).
- **Blurred Transparent Water-Drop Clock**: Real frosted/blurred wallpaper backdrop refraction inside thick 3D rounded water-drop numerals, live tilt-reactive specular sheen, crisp Fresnel icy rim, mini 3D dew droplets, and translucent blurred date/battery pill (plus configurable Water-Drop Glass Blur slider).
- **Lock Screen Custom Live Depth Wallpaper**:
  - Separate Custom Lock Screen Photo picker (or Same as Home / 4 presets)
  - Built-in Android **`LiquidDepthWallpaperService`** (true tilt-reactive live depth parallax + moving caustic sheen + floating dew particles on **BOTH Home & Lock Screen**)
  - One-tap **Apply Custom Depth to Lock Screen Only** (`WallpaperManager.FLAG_LOCK`, Android 7.0–16)
  - Built-in **Live Lock Screen Preview** screen

## Core Features
- **No App Drawer Mode**: All system and installed apps appear directly on swipeable home screen pages + borderless floating bottom dock.
- **3D / 4D / 5D Depth Effects Everywhere**: Tilt-reactive 3D perspective, 4D multi-plane parallax, and 5D dynamic light caustic sheen + scroll-linked depth.
- **Smooth Sliding & App Open/Close Animations**: 7 page animations + 4 app launch animations.
- **Universal 32-bit & 64-bit + Android 5.0–16**: Pure Dalvik/ART bytecode (`minSdk 21`, `targetSdk 35`), RAM-adaptive optimizer for 2GB / 4GB / 6GB / 8GB+ devices, and `CrashGuard` stability protection.

## Build from Source
```bash
chmod +x build.sh
./build.sh
```
