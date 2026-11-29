package id.panduku

import android.view.accessibility.AccessibilityNodeInfo

/** Membaca isi layar dari pohon node aksesibilitas menjadi teks bernomor.
 *  Hanya MEMBACA — PanduKu tidak menekan tombol atau mengisi apa pun.
 *  Layar login (ada kolom password) ditandai agar AI tidak dipanggil di sana. */
object ScreenReader {

    data class Snap(
        val text: String,
        val hasPassword: Boolean,
        val packageName: String,
        val elementCount: Int
    )

    private const val MAX_NODES = 1200
    private const val MAX_DEPTH = 40
    private const val MAX_CHARS = 8000

    fun snapshot(root: AccessibilityNodeInfo?, ownPackage: String): Snap? {
        if (root == null) return null
        val pkg = root.packageName?.toString() ?: ""
        val lines = mutableListOf<String>()
        var hasPassword = false
        var count = 0

        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (count >= MAX_NODES || depth > MAX_DEPTH) return
            count++
            val nodePkg = node.packageName?.toString() ?: ""
            if (nodePkg == ownPackage) {
                // Lewati panel PanduKu sendiri.
                return
            }
            if (node.isPassword) hasPassword = true
            val txt = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val label = when {
                txt.isNotEmpty() -> txt
                desc.isNotEmpty() -> desc
                else -> ""
            }
            if (label.isNotEmpty() && node.isVisibleToUser) {
                val kind = when {
                    node.isEditable -> "isian"
                    node.isCheckable -> "pilihan"
                    node.isClickable -> "klik"
                    else -> "teks"
                }
                val line = "[$kind] $label"
                if (lines.lastOrNull() != line) lines.add(line)
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                walk(child, depth + 1)
                @Suppress("DEPRECATION") child.recycle()
            }
        }

        walk(root, 0)
        var joined = lines.joinToString("\n")
        if (joined.length > MAX_CHARS) joined = joined.substring(0, MAX_CHARS)
        return Snap(joined, hasPassword, pkg, lines.size)
    }
}
