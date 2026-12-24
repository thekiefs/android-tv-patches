# Zoom TV Patches

Standalone patch bundle for **Zoom for Home TV** (`us.zoom.tv`), built for use with Morphe Manager or
Morphe Desktop. This project is independent and is not affiliated with Zoom or the Morphe project.

## Patches

| Patch | Default | Target | Summary |
|---|---|---|---|
| #1 Unlock on all devices (crash fix) | Enabled | Zoom for Home TV 6.7.0.9021 (versionCode 269), `.apks` (`armeabi-v7a`) | Runs on uncertified Android TV devices and prevents the silent startup kill after re-signing. |

Patch #1 combines two changes that are both required on a re-signed build:

- **DEX:** forces the results of the two device-compatibility gates in `LauncherActivity.onResume()`
  (`isInProductWhiteList()` and `hasZoomForTVFeature()`) to `true`. Other checks are unchanged.
- **Native:** makes `checkSignature()` in `lib/armeabi-v7a/libzLoader.so` return immediately, bypassing
  the anti-tamper check that sends `SIGKILL` when the APK is signed with a key other than Zoom's.

See [docs/patches/01-unlock-on-all-devices.md](docs/patches/01-unlock-on-all-devices.md) for the root
cause analysis, exact byte changes, and verification results.

Camera detection (for example, a USB Logitech BRIO on Android TV) is separate follow-up work and is not
included in Patch #1.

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

- The bundle merges and patches cleanly; the patch reports success.
- Both `LauncherActivity.onResume()` gates become `const/4 v0, 0x1` (the patcher moves the modified
  class into a new DEX file, which is normal patcher behaviour).
- `lib/armeabi-v7a/libzLoader.so` changes only at file offsets `0xdd68` and `0xdd69`; the patched
  library matches the standalone SHIELD test build (SHA-256
  `9e3a16d463ac0d9c0465c84edafe2c5005eca2419d075c473e0a6f180d6b65da`).
- All other APK entries are unchanged by the patch itself; the patcher only removes the old signature
  files and updates its DEX/baseline-profile bookkeeping.

The standalone split build with the same DEX and native changes was installed on an NVIDIA SHIELD and
launched successfully with the existing app data preserved. The `.mpp` output itself has not been
installed on-device (it is an unsigned merged APK and would need signing and a device update).

## License

Licensed under the [GNU General Public License v3.0](LICENSE). See [NOTICE](NOTICE) for the upstream
project name restriction.
