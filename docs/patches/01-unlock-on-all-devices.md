# Patch #1 — Unlock on all devices (crash fix)

## Target

- App: Zoom for Home TV (`us.zoom.tv`)
- Version: `6.7.0.9021` (versionCode `269`), minSdk 23
- Input: the `.apks` split bundle (`armeabi-v7a` native split)
- Default: enabled
- Source: `patches/src/main/kotlin/dev/androidtv/patches/unlock/`

## Problem

Zoom for Home TV normally refuses to start on Android TV devices that are not on Zoom's certified
device list, and it dies silently when the APK is re-signed with a non-Zoom key.

Two separate checks have to be handled:

1. **Device gates in DEX.** `LauncherActivity.onResume()` calls two static methods on
   `com.zipow.videobox.vendors.VendorUtil` and continues with the app only when both return `true`:
   - `isInProductWhiteList()` — rejects devices outside Zoom's product allow-list.
   - `hasZoomForTVFeature()` — requires the `com.zoom.zoomforhome.tv` feature.

2. **Native anti-tamper check.** At the end of `Mainboard.initMainboard()`, `libzLoader.so` calls
   `checkSignature()`. That function compares the installed APK's signing certificate SHA-1 with
   three hard-coded Zoom certificate hashes and calls `kill(getpid(), 9)` when none match. Its return
   value is ignored by the caller. Any patched and re-signed APK would therefore be killed by
   `SIGKILL` shortly after launch even if the DEX gates were bypassed.

## Changes

### 1. DEX — force the two launcher gates to `true`

File: `Fingerprints.kt` (`LauncherOnResumeFingerprint`)
and `UnlockOnAllDevicesPatch.kt`

The fingerprint matches `Lus/zoom/zoompresence/LauncherActivity;->onResume()V` using this exact
sequence, in order:

1. `invoke-static {}, Lcom/zipow/videobox/vendors/VendorUtil;->isInProductWhiteList()Z`
2. `move-result` immediately after it
3. `invoke-static {}, Lcom/zipow/videobox/vendors/VendorUtil;->hasZoomForTVFeature()Z`
4. `move-result` immediately after it

Each matched `move-result` is replaced with `const/4 v<result>, 0x1`, forcing the gate result to
`true`. The original calls remain in place, and nothing else in `onResume()` is modified. Global
vendor detection, permission checks, and other compatibility logic are left intact.

### 2. Native — bypass `checkSignature()` in `libzLoader.so`

File: `NativeSignatureCheck.kt`

- Entry: `lib/armeabi-v7a/libzLoader.so`
- Original file SHA-256 (validated before patching):
  `6e269bf9a2ee5ab7d4f185414b52b7585fac1d28a27ff91176ab73de16b70913`
- File offset / mapped virtual address of `checkSignature()`: `0xdd68`
- Change:

  | Offset | Original | Patched | Meaning |
  |---|---|---|---|
  | `0xdd68` | `b0 b5` | `70 47` | `push {r4,r5,r7,lr}` → `bx lr` |
  | `0xdd69` | | | |

  The first instruction of `checkSignature()` becomes `bx lr`, so the function returns immediately.
  Because the caller ignores its return value, execution continues normally.
- Patched library SHA-256:
  `9e3a16d463ac0d9c0465c84edafe2c5005eca2419d075c473e0a6f180d6b65da`
- Only these two bytes differ; the library size (153000 bytes) is unchanged.

The patch refuses to run if the library's SHA-256 or the expected prologue bytes at `0xdd68` do not
match, so it fails closed on any other app version. It also reports a clear error if the input does
not contain the `armeabi-v7a` split library (for example, a bare `base.apk`).

## Intentionally unchanged

- `libzLoader.so` still runs its anti-debug thread, which periodically checks
  `Debug.isDebuggerConnected()` / `/proc/<pid>/status` (`TracerPid`) and kills the process with
  `SIGKILL` if a debugger is attached. Do not attach a debugger to this build.
- Other checks in `LauncherActivity.onResume()` and elsewhere in the app.
- Camera detection/enumeration. No camera-specific code is changed; UVC cameras are handled by
  Android's Camera2 stack once Android exposes them. On the test SHIELD, Zoom's Test meeting opened
  Camera 0 and displayed live Logitech BRIO video with only the two Patch #1 changes applied (the
  camera had to be unplugged and replugged first to restore the kernel's UVC driver binding).
- The `UN-certified` status label. It is cosmetic and hidden by Patch #2.

## Verification

Performed on 2026-12-24:

1. **Build and API check.** `./gradlew buildAndroid` completes successfully, including
   `checkAndroidApi`. Output: `patches/build/libs/patches-1.0.0.mpp` (36 KB).

2. **Apply the built `.mpp` to the original bundle.** Using Morphe Patcher 2.9.0 with
   `validate = true`:
   - Merged the original untouched
     `Zoom-for-Home-TV_6.7.0.9021_apkcube.apks`
     (SHA-256 `7d500de847c1b88f3b3a511576a68960f4dd955e0928bc71e331a63d91e721cb`)
     with `ApkMerger.mergeBundle`.
   - Loaded the `.mpp` with `loadPatchesFromJar`; the patch is compatible with `us.zoom.tv`
     6.7.0.9021 (version 269) and enabled by default.
   - The patch reports success; package metadata reported by the patcher is
     `pkg=us.zoom.tv`, `version=6.7.0.9021`, `code=269`.

3. **Inspect patched output.**
   - `LauncherActivity.onResume()` originally had `move-result v0` after both gate calls; after
     patching, both are `const/4 v0, 0x1`. The patcher rewrites the modified class into a new DEX
     entry (normal patcher behaviour), so `LauncherActivity` appears in the new DEX instead of
     `classes7.dex`.
   - `lib/armeabi-v7a/libzLoader.so` differs from the original at exactly offsets `0xdd68` and
     `0xdd69` and hashes to `9e3a16d4…b65da`.
   - Every other entry is byte-identical, apart from the patcher's standard signature-file removal
     and DEX/baseline-profile updates.

4. **On-device reference test.** A separately built, signed split bundle containing the same two
   changes was installed over the existing app on an NVIDIA SHIELD (Android 11) with app data and
   permissions preserved, and it launched to the main screen without a crash. After the USB BRIO was
   replugged, Zoom's Test meeting opened Camera 0 through Camera2 and displayed live video. That
   validates the two changes themselves. The `.mpp` output was verified with the harness above but
   not installed on-device, since Morphe outputs an unsigned merged APK that would need signing and
   an update install.

## Notes for use

- Keep the original bundle untouched; apply the patch to a fresh copy of the `.apks`.
- The patch handles the startup kill caused by re-signing, so the patched APK may be signed with a
  local test key.
- Do not publish or distribute patched copies of the app.
