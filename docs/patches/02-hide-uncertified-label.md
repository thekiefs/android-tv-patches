# Patch #2 — Hide UN-certified label

## Target

- App: Zoom for Home TV (`us.zoom.tv`)
- Version: `6.7.0.9021` (versionCode `269`), minSdk 23
- Input: the `.apks` split bundle
- Default: enabled
- Source: `patches/src/main/kotlin/dev/androidtv/patches/label/`

## Problem

On a device that is not in Zoom's product whitelist, Zoom overlays an `UN-certified` status label
on the main screen and in meetings. The label is cosmetic; it does not block launching or calling.

## Change

File: `Fingerprints.kt` (`DeviceStatusLabelVisibilityFingerprint`) and
`HideUncertifiedLabelPatch.kt`

The label text is produced by `Lus/zoom/bizcommon/utils/i;->g()Ljava/lang/String;`, which returns
`"UN-certified"` when `VendorUtil.isInProductWhiteList()` is false (and `"Beta"` or `"Test"` in the
corresponding build modes). Whether the label views are shown is controlled separately by
`Lus/zoom/bizcommon/utils/i;->o()Z`, which is called only from the three label sites:

- `MeetingVideoViewsFragment` (meeting overlay `txtBeta`)
- `MainBoardViewModel` and `MainBoardLifecycleObserver$j` (main screen label)

The fingerprint matches `i.o()Z` by class, name, return type, and the calls to
`VendorUtil.isInProductWhiteList()`, `VendorUtil.isInBetaList()`, and `i.n()`. The patch makes
`o()` return `false` immediately (`returnEarly(false)`), so the label views stay hidden (`GONE`).
The global vendor whitelist, beta/test detection, and all other app logic are left unchanged.

## Verification

- `./gradlew buildAndroid` (including `checkAndroidApi`) succeeds.
- Applying the built `.mpp` to the original `.apks` bundle with Morphe Patcher 2.9.0
  (`validate = true`) succeeds; the patched `i.o()Z` starts with `const/4 v0, 0x0` and
  `return v0`, and the modified class is moved to a new DEX file by the patcher.
- On the SHIELD, a signed split build whose base APK carries the patched DEX files from the Morphe
  output was installed over the existing app (same test key; UID, data, and permissions preserved).
  The `UN-certified` label is absent on the main screen and in a Test meeting, and Patch #1
  behaviour (launch and BRIO camera preview) is unaffected.

## Notes

- This patch is separate from Patch #1 so it can be disabled independently if the status label is
  wanted.
- The label is only hidden; the app's internal notion of the device being uncertified is unchanged.
