package com.tungsten.fcl.xerox

import android.app.Activity
import android.os.Environment
import android.os.StatFs
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.tungsten.fclauncher.utils.FCLPath
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Zip helpers shared by the terminal and the extra tools. */
object XeroxFiles {
    fun zipDir(src: File, dst: File) {
        dst.parentFile?.mkdirs()
        ZipOutputStream(dst.outputStream().buffered()).use { zip ->
            val base = src.parentFile ?: src
            src.walkTopDown().forEach { f ->
                val name = f.relativeTo(base).path.replace(File.separatorChar, '/')
                if (f.isDirectory) {
                    if (name.isNotEmpty()) zip.putNextEntry(ZipEntry("$name/")).also { zip.closeEntry() }
                } else {
                    zip.putNextEntry(ZipEntry(name))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    /** Extracts [zip] into [dstDir]; entries that would escape [dstDir] are skipped (zip-slip protection). */
    fun unzip(zip: File, dstDir: File): Int {
        dstDir.mkdirs()
        val root = dstDir.canonicalPath
        var n = 0
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                val out = File(dstDir, e.name).canonicalFile
                if (out.path == root || out.path.startsWith(root + File.separator)) {
                    if (e.isDirectory) out.mkdirs() else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zin.copyTo(it) }
                        n++
                    }
                }
                e = zin.nextEntry
            }
        }
        return n
    }

    fun size(f: File): Long = if (f.isFile) f.length() else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun human(b: Long): String = when {
        b >= 1L shl 30 -> "%.2f GB".format(b / (1L shl 30).toDouble())
        b >= 1L shl 20 -> "%.1f MB".format(b / (1L shl 20).toDouble())
        else -> "${b / 1024} KB"
    }
}

/** v7 extra tools. */
object XeroxExtras {

    private fun chooseRoot(activity: Activity, onPick: (File) -> Unit) {
        val roots = XeroxAdmin.roots()
        when (roots.size) {
            0 -> Toast.makeText(activity, "مفيش فولدر لعبة", Toast.LENGTH_SHORT).show()
            1 -> onPick(roots[0])
            else -> AlertDialog.Builder(activity).setTitle("فولدر اللعبة")
                .setItems(roots.map { it.path }.toTypedArray()) { _, i -> onPick(roots[i]) }.show()
        }
    }

    // ---------------------------------------------------------------- World backup
    fun worldBackup(activity: Activity) {
        if (!XeroxAdmin.hasAccess(XeroxAdmin.Feature.WORLD_BACKUP)) return
        chooseRoot(activity) { root ->
            val worlds = File(root, "saves").listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }.orEmpty()
            if (worlds.isEmpty()) { Toast.makeText(activity, "مفيش عوالم", Toast.LENGTH_SHORT).show(); return@chooseRoot }
            AlertDialog.Builder(activity).setTitle("باك أب لأنهي عالم؟")
                .setItems(worlds.map { it.name }.toTypedArray()) { _, i ->
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val dst = File(root, "xerox_creator/backups/${worlds[i].name}_$stamp.zip")
                    Toast.makeText(activity, "جاري الباك أب...", Toast.LENGTH_SHORT).show()
                    Thread {
                        val msg = try { XeroxFiles.zipDir(worlds[i], dst); "تم: ${dst.path}" } catch (e: Exception) { "فشل: ${e.message}" }
                        activity.runOnUiThread { AlertDialog.Builder(activity).setMessage(msg).setPositiveButton("تمام", null).show() }
                    }.start()
                }.show()
        }
    }

    // ---------------------------------------------------------------- Storage report
    fun storageReport(activity: Activity) {
        if (!XeroxAdmin.hasAccess(XeroxAdmin.Feature.STORAGE_REPORT)) return
        Thread {
            val sb = StringBuilder()
            for (root in XeroxAdmin.roots()) {
                sb.append(root.path).append('\n')
                listOf("saves", "mods", "resourcepacks", "shaderpacks", "versions", "libraries", "assets", "xerox_creator").forEach {
                    val d = File(root, it)
                    if (d.exists()) sb.append("  %-14s %s\n".format(it, XeroxFiles.human(XeroxFiles.size(d))))
                }
                sb.append('\n')
            }
            val st = StatFs(Environment.getExternalStorageDirectory().path)
            sb.append("فاضي على الجهاز: ").append(XeroxFiles.human(st.availableBytes))
            activity.runOnUiThread { showText(activity, "Storage Report", sb.toString()) }
        }.start()
    }

    // ---------------------------------------------------------------- Log viewer
    fun logViewer(activity: Activity) {
        if (!XeroxAdmin.hasAccess(XeroxAdmin.Feature.LOG_VIEWER)) return
        val dir = FCLPath.LOG_DIR
        val f = if (dir != null) File(dir, FCLPath.LATEST_GAME_LOG) else null
        if (f == null || !f.isFile) { Toast.makeText(activity, "مفيش لوج", Toast.LENGTH_SHORT).show(); return }
        val lines = f.readLines().takeLast(250)
        showText(activity, "latest_game.log (آخر ${lines.size} سطر)", lines.joinToString("\n"))
    }

    // ---------------------------------------------------------------- Mod manager
    fun modManager(activity: Activity) {
        if (!XeroxAdmin.hasAccess(XeroxAdmin.Feature.MOD_MANAGER)) return
        val dirs = ArrayList<File>()
        for (root in XeroxAdmin.roots()) {
            File(root, "mods").takeIf { it.isDirectory }?.let { dirs.add(it) }
            File(root, "versions").listFiles()?.forEach { v -> File(v, "mods").takeIf { it.isDirectory }?.let { dirs.add(it) } }
        }
        if (dirs.isEmpty()) { Toast.makeText(activity, "مفيش فولدر mods", Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(activity).setTitle("فولدر المودات")
            .setItems(dirs.map { it.path }.toTypedArray()) { _, i -> toggleMods(activity, dirs[i]) }.show()
    }

    private fun toggleMods(activity: Activity, dir: File) {
        val mods = dir.listFiles()?.filter { it.isFile && (it.name.endsWith(".jar") || it.name.endsWith(".jar.disabled")) }
            ?.sortedBy { it.name.lowercase() }.orEmpty()
        if (mods.isEmpty()) { Toast.makeText(activity, "مفيش مودات", Toast.LENGTH_SHORT).show(); return }
        val checked = BooleanArray(mods.size) { mods[it].name.endsWith(".jar") }
        AlertDialog.Builder(activity).setTitle("✔ = شغال")
            .setMultiChoiceItems(mods.map { it.name.removeSuffix(".disabled") }.toTypedArray(), checked) { _, which, on -> checked[which] = on }
            .setPositiveButton("تطبيق") { _, _ ->
                var changed = 0
                mods.forEachIndexed { i, f ->
                    val isOn = f.name.endsWith(".jar")
                    if (checked[i] != isOn) {
                        val target = if (checked[i]) File(dir, f.name.removeSuffix(".disabled")) else File(dir, f.name + ".disabled")
                        if (f.renameTo(target)) changed++
                    }
                }
                Toast.makeText(activity, "اتغير $changed", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun showText(activity: Activity, title: String, text: String) {
        val tv = TextView(activity).apply {
            this.text = text
            textSize = 11f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(40, 20, 40, 20)
        }
        AlertDialog.Builder(activity).setTitle(title).setView(ScrollView(activity).apply { addView(tv) })
            .setPositiveButton("تمام", null).show()
    }
}
