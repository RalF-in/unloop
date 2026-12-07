# Unloop

A minimalist, transparent glassmorphic Android app that breaks endless app loops during **Focus Mode**.

## Features
- **Repeating Focus Loops**: Set a global or per-app **Active Usage Limit**, **Freeze Cooldown**, and **Away Reset Window** (returning within the window resumes counting; staying away longer resets to zero).
- **Customizable Kick-Out Behavior**:
  - **Silent Bounce** — instant return to Home screen with zero popup.
  - **Minimal Glass Pill** — translucent top countdown pill over Home.
  - **Frosted Glass Screen** — blurred translucent pause screen with a live countdown ring.
- **Stealth & Silence**: Automatically activates strict Do Not Disturb during Focus Mode (blocking calls, messages, alarms, and hiding notifications while optionally allowing media audio) with only a tiny status-bar dot indicator, and cleanly restores your previous DND state when Focus Mode ends.
- **Optional Exit Lock**: Free toggle by default, or lock via **Hold to Unlock**, **PIN**, or **Timed Lock**.
- **Transparent Glass UI**: Floats transparently over your wallpaper with adjustable glass opacity, backdrop tint, and accent glow.

## Building Locally
```bash
./gradlew testDebugUnitTest assembleRelease
```
The signed APK is generated at `app/build/outputs/apk/release/app-release.apk`.
