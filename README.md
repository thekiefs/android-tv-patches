# Android TV Patches

Patch bundle for Android TV apps, built for use with Morphe Manager or Morphe Desktop. The first
supported app is **Zoom for Home TV** (`us.zoom.tv`). This project is independent and is not
affiliated with Zoom or the Morphe project.

Repository: <https://github.com/thekiefs/android-tv-patches>

<a href="https://morphe.software/add-source?github=thekiefs/android-tv-patches">
  <img src=".github/assets/add-to-morphe.svg" alt="Add to Morphe" height="48">
</a>

## Patches

| Patch | Default | Target | Summary |
|---|---|---|---|
| #1 Unlock on all devices (crash fix) | Enabled | Zoom for Home TV 6.7.0.9021 (versionCode 269), `.apks` (`armeabi-v7a`) | Runs on uncertified Android TV devices and prevents the silent startup kill after re-signing. |
| #2 Hide UN-certified label | Enabled | Zoom for Home TV 6.7.0.9021 (versionCode 269), `.apks` (`armeabi-v7a`) | Hides the "UN-certified" device status label on the main screen and in meetings. |

Patch #1 combines two changes that are both required on a re-signed build:

- **DEX:** forces the results of the two device-compatibility gates in `LauncherActivity.onResume()`
  (`isInProductWhiteList()` and `hasZoomForTVFeature()`) to `true`. Other checks are unchanged.
- **Native:** makes `checkSignature()` in `lib/armeabi-v7a/libzLoader.so` return immediately, bypassing
  the anti-tamper check that sends `SIGKILL` when the APK is signed with a key other than Zoom's.

See [docs/patches/01-unlock-on-all-devices.md](docs/patches/01-unlock-on-all-devices.md) for the root
cause analysis, exact byte changes, and verification results, and
[docs/patches/02-hide-uncertified-label.md](docs/patches/02-hide-uncertified-label.md) for the label
patch.

### USB cameras

No camera-specific patch is needed or included. The working build differs from the original app only
in the Patch #1 DEX and native changes; with those applied, Zoom's Test meeting opened a USB Logitech
BRIO through Android's standard Camera2 path (camera ID 0) and showed live video.

If a UVC camera is not detected, check `adb shell dumpsys media.camera` first. A USB-host camera app
that claimed the camera's UVC/audio interfaces can leave them unbound after it is uninstalled; on the
test SHIELD this left Android reporting 0 cameras until the camera was physically unplugged and
replugged, which rebound `uvcvideo` and `snd-usb-audio`. A patch cannot rebind kernel drivers without
root, and this is device state rather than Zoom behaviour.

## Building

Requires JDK 21.

```sh
./gradlew buildAndroid
```

Output: `patches/build/libs/patches-1.0.0.mpp`

`buildAndroid` also runs `checkAndroidApi`, which verifies the bundle only uses Android APIs.

Apply the `.mpp` with Morphe Desktop, or load it like any other local patch bundle. The patch only
supports the exact app build named above; the native patch validates the SHA-256 of `libzLoader.so`
and fails closed on any other library.

## Verification

Validated on 2026-12-24 with Morphe Patcher 2.9.0 (`validate = true`) against the original untouched
`.apks` bundle (SHA-256 `7d500de847c1b88f3b3a511576a68960f4dd955e0928bc71e331a63d91e721cb`):

- The bundle merges and patches cleanly; both patches report success.
- Both `LauncherActivity.onResume()` gates become `const/4 v0, 0x1`, and `i.o()Z` starts with
  `const/4 v0, 0x0` followed by `return v0` (the patcher moves the modified classes into a new DEX
  file, which is normal patcher behaviour).
- `lib/armeabi-v7a/libzLoader.so` changes only at file offsets `0xdd68` and `0xdd69`; the patched
  library matches the standalone SHIELD test build (SHA-256
  `9e3a16d463ac0d9c0465c84edafe2c5005eca2419d075c473e0a6f180d6b65da`).
- All other APK entries are unchanged by the patches themselves; the patcher only removes the old
  signature files and updates its DEX/baseline-profile bookkeeping.

On-device, the SHIELD was updated with a signed split build whose base APK carries the patched DEX
files from the Morphe output (same test key, UID/data/permissions preserved). Zoom launches without
the startup kill, the `UN-certified` label is gone from both the main screen and a Test meeting, and
the Logitech BRIO camera still opens and shows live video. The `.mpp` output itself has not been
installed as a merged APK on-device.

## License

Licensed under the [GNU General Public License v3.0](LICENSE). See [NOTICE](NOTICE) for the upstream
project name restriction.
