# Spider-Man 3 Recomp ? Android Port (arm64-v8a / Vulkan)

An unofficial Android (`arm64-v8a`, Vulkan) port of [b4ttycre4se/Spider-Man-3-Recomp](https://github.com/b4ttycre4se/Spider-Man-3-Recomp) ? a static recompilation of the Xbox 360 version of *Spider-Man 3* (Title ID `415607E2`), built with ReXGlue (`0.10.0`) / ShiftGlue SDK (SDL3 + Vulkan).

> **Legal Notice:** This project does **not** include any copyrighted game assets, binaries, or dumps. You must provide your own legally obtained Xbox 360 *Spider-Man 3* files.

---

## Features

- **Native Android `arm64-v8a` + Vulkan** build (`minSdkVersion 29`, ARMv8.2-A).
- **Android Launcher & Settings (`SetupActivity` / `LauncherSettings`):**
  - Configure `resolution_scale`, `readback_resolve`, `native_2x_msaa`, `async_shader_compilation`, `vsync`, `vulkan_present_mode`, `present_letterbox`, and post-processing effects.
  - Switch Vulkan driver (`auto`, `system`, or bundled `turnip-gen8-v37`).
  - Built-in game file verifier and in-app folder importer (`IMPORT DATA` via Android Storage Access Framework ? no manual `Android/data` access needed).
- **On-Screen Touch Controls (`TouchOverlay`):**
  - Left virtual stick + touch camera drag (`RS`) + dedicated Spider-Man 3 action buttons (`SWING`, `SENSE`, `JUMP`, `WEB`, `HIT`, `HVY`, `RAGE`, `DODGE`, `MAP`, `MENU`, `PAUSE`).
  - Physical/Bluetooth gamepads are also supported via SDL3.
- **Xbox 360 Menu Compatibility Fix:**
  - Patched save enumeration handling (`ERROR_NO_MORE_FILES` / `18` alongside `ERROR_FUNCTION_FAILED` / `1627` in `loc_828839A4`) so the game advances cleanly past the "Press Start" screen when no saves exist.

---

## Tested Hardware & Status

- **Device:** OPPO K13 Turbo Pro (Snapdragon 8s Gen 4 / Adreno 825, System Vulkan driver)
- **Status:** Early bootable Android build ? Vulkan rendering, audio, touch controls, and progression past "Press Start" into the main menu are working.

---

## Setup Instructions

1. Install the APK (`studio.deimos.sm3recomp`).
2. Extract your Xbox 360 *Spider-Man 3* disc/ISO so you have: `default.xex`, `amalga.toc`, `packs/`, `movies/`, `sound/`.
3. Transfer the files using either method:
   - **On device:** Place the folder anywhere on internal storage (e.g. `Download/SpiderMan3`), open the app, tap **IMPORT DATA**, and select that folder.
   - **Via PC (ADB):** Run `python tools/sm3_android.py push-data` (`assets/` -> `/sdcard/Android/data/studio.deimos.sm3recomp/files/game/base/`).
4. Tap **PLAY** in the launcher.

---

## Building from Source (Windows -> Android)

```powershell
cmake --build out/build/android-arm64-release --target spiderman3 -j 4
python tools/sm3_android.py package
python tools/sm3_android.py install
python tools/sm3_android.py push-data
```

## License & Credits

- Licensed under the repository `LICENSE` (see upstream [b4ttycre4se/Spider-Man-3-Recomp](https://github.com/b4ttycre4se/Spider-Man-3-Recomp) and BSD-3-Clause terms for ReXGlue / Xenia components).
- Credits: **b4ttycre4se** (Spider-Man 3 Recomp), **ReXGlue / ShiftGlue SDK**, and **Xenia** contributors.
