package id.panduku

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.Executors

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

    /** Ambil foto layar aktif (Android 11+). Dipakai tab Pandu bila teks layar
     *  tidak terbaca (mis. soal berupa gambar). Hanya saat user menekan tombolnya. */
    fun screenshot(callback: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback(null)
            return
        }
        val executor = Executors.newSingleThreadExecutor()
        val main = Handler(Looper.getMainLooper())
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY, executor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        var bmp: Bitmap? = null
                        try {
                            val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                            bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        } catch (_: Exception) {
                        } finally {
                            try { result.hardwareBuffer.close() } catch (_: Exception) {}
                        }
                        main.post { callback(bmp) }
                    }

                    override fun onFailure(errorCode: Int) {
                        main.post { callback(null) }
                    }
                }
            )
        } catch (_: Exception) {
            callback(null)
        }
    }
}
