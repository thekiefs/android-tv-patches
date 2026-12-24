package dev.androidtv.patches.whatsapp.banner

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.resourceXml
import dev.androidtv.patches.whatsapp.shared.Constants

/**
 * Show the WhatsApp logo as the Android TV launcher banner.
 *
 * WhatsApp's APK has no `android:banner` attribute on `<application>`, so the Android TV home screen
 * shows a blank tile for the app. This patch adds a 320x180 WhatsApp logo banner drawable to the APK
 * and sets `android:banner` on `<application>` to reference it. App code is unchanged.
 *
 * The patch is intentionally limited to WhatsApp 2.27.1.71 (version code 270107149). See
 * `docs/patches/whatsapp/tv-banner.md` for details.
 */
@Suppress("unused")
val whatsAppBannerPatch = patch(
    name = "Show WhatsApp banner on Android TV",
    description = "Adds a WhatsApp logo TV banner (320x180) so the Android TV home screen tile is not blank.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY)

    execute {
        val banner = object {}.javaClass.classLoader
            .getResourceAsStream("whatsapp/whatsapp_tv_banner.png")
            ?: throw PatchException("Bundled WhatsApp TV banner image is missing")

        resourceFile("res/drawable-xhdpi/whatsapp_tv_banner.png", copy = false).apply {
            parentFile.mkdirs()
            banner.use { writeBytes(it.readBytes()) }
        }

        resourceXml("AndroidManifest.xml").use { manifest ->
            val application = manifest.root.children("application").firstOrNull()
                ?: throw PatchException("AndroidManifest.xml has no <application> element")
            application.setAttribute("android:banner", "@drawable/whatsapp_tv_banner")
        }
    }
}
