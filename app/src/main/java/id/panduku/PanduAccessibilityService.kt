package id.panduku

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/** Layanan aksesibilitas PanduKu: hanya menyediakan pembacaan layar saat diminta
 *  panel floating. Tidak melakukan klik, ketik, atau gesture apa pun. */
class PanduAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: PanduAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Tidak perlu memantau event; pembacaan dilakukan saat user menekan tombol.
    }

    override fun onInterrupt() {
        // Tidak ada yang perlu dihentikan.
    }

    /** Baca layar aktif sekarang. Null bila layanan belum aktif / tidak ada jendela. */
    fun readScreen(): ScreenReader.Snap? {
        val root = rootInActiveWindow ?: return null
        return try {
            ScreenReader.snapshot(root, packageName)
        } finally {
            @Suppress("DEPRECATION") root.recycle()
        }
    }
}
