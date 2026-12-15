package com.tungsten.fcl.xerox

import android.app.Activity
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Performance Kit: (1) safe options.txt presets, (2) a curated performance-mod list with
 * "Quick Download" (Modrinth API: newest RELEASE build compatible with the chosen Minecraft
 * version + loader), (3) plain-language tips. Nothing here is guaranteed to raise FPS on every
 * device; the presets only touch settings that are already present in options.txt.
 */
object XeroxPerformance {
    private const val UA = "XEROX-Client/14 (Minecraft launcher; Modrinth API client)"
    private const val BACKUP_SUFFIX = ".xerox.bak"

    private class KitMod(val title: String, val slug: String, val loaders: List<String>, val note: String)

    // Slugs are from memory: if one is not found the downloader says so instead of guessing.
    private val kit = listOf(
        KitMod("Sodium", "sodium", listOf("fabric", "quilt"), "محرك رسم أسرع بكتير (أكبر زيادة FPS). محتاج OpenGL 3.2+، جرّبه مع الـ renderer بتاعك."),
        KitMod("Embeddium", "embeddium", listOf("forge", "neoforge"), "نسخة Sodium للـ Forge/NeoForge."),
        KitMod("Lithium", "lithium", listOf("fabric", "quilt"), "يحسّن منطق اللعبة (mob AI، فيزياء، tick)."),
        KitMod("FerriteCore", "ferrite-core", listOf("fabric", "quilt", "forge", "neoforge"), "يقلل استهلاك الرام."),
        KitMod("ModernFix", "modernfix", listOf("fabric", "quilt", "forge", "neoforge"), "تشغيل أسرع ورام أقل."),
        KitMod("Entity Culling", "entityculling", listOf("fabric", "quilt", "forge", "neoforge"), "ميرسمش الكيانات المستخبية."),
        KitMod("ImmediatelyFast", "immediatelyfast", listOf("fabric", "forge", "neoforge"), "يسرّع رسم الواجهة والنصوص."),
        KitMod("More Culling", "moreculling", listOf("fabric", "quilt", "forge", "neoforge"), "Culling إضافي."),
        KitMod("Dynamic FPS", "dynamic-fps", listOf("fabric", "quilt", "forge", "neoforge"), "يقلل الـ FPS لما اللعبة في الخلفية (بطارية).")
    )

    private val loaderNames = listOf("fabric", "quilt", "forge", "neoforge")

    fun show(activity: Activity) {
        val items = arrayOf(
            "⚙️ XEROX Performance Profiles",
            "⚡ إزالة حد 120 FPS (260 = الحد الأقصى)",
            "⚙️ تحسين إعدادات الرسوم (FPS)",
            "📦 XEROX Mod Center — Performance Mods",
            "🤖 XEROX AI Assistant",
            "ℹ️ نصايح للأداء"
        )
        AlertDialog.Builder(activity).setTitle("XEROX AI Performance Engine")
            .setItems(items) { _, i ->
                when (i) {
                    0 -> chooseProfile(activity)
                    1 -> removeFpsCap(activity)
                    2 -> optimizeOptions(activity)
                    3 -> quickDownload(activity)
                    4 -> XeroxAssistant.show(activity)
                    else -> tips(activity)
                }
            }.show()
    }

    /** Remove only the launcher's own/default 120 FPS cap without changing graphics quality. */
    private fun removeFpsCap(activity: Activity) {
        val files = optionFiles()
        if (files.isEmpty()) {
            Toast.makeText(activity, "مفيش options.txt. شغّل اللعبة مرة واحدة الأول.", Toast.LENGTH_LONG).show()
            return
        }
        val result = try {
            applyPreset(files, mapOf("maxFps" to { _: String -> "260" }))
        } catch (e: Exception) {
            "فشل إزالة حد FPS: ${e.message}"
        }
        AlertDialog.Builder(activity)
            .setTitle("إزالة حد FPS")
            .setMessage(result + "\n\nالقيمة 260 هي أعلى قيمة في شريط Minecraft Java. اقفل اللعبة وافتحها من جديد لتطبيق التغيير.")
            .setPositiveButton("تمام", null)
            .show()
    }

    // ------------------------------------------------------------------ adaptive performance profiles
    private fun chooseProfile(activity: Activity) {
        val files = optionFiles()
        if (files.isEmpty()) {
            Toast.makeText(activity, "مفيش options.txt. شغّل اللعبة مرة واحدة الأول.", Toast.LENGTH_LONG).show()
            return
        }
        val labels = arrayOf(
            "Adaptive — يختار إعدادات بداية حسب RAM",
            "Maximum FPS — أقل جودة وإزالة حد FPS",
            "Lenovo Tab One / Helio G85 — إعداد مخصص",
            "Balanced — توازن",
            "Battery Saver — استهلاك أقل",
            "استرجاع الإعدادات الأصلية"
        )
        AlertDialog.Builder(activity).setTitle("اختار وضع الأداء")
            .setItems(labels) { _, index ->
                val message = try {
                    when (index) {
                        0 -> {
                            val am = activity.getSystemService(Activity.ACTIVITY_SERVICE) as android.app.ActivityManager
                            val info = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
                            val max = info.totalMem < 4L * 1024L * 1024L * 1024L
                            applyPreset(files, preset(max)) + if (max) "\nAdaptive اختار إعدادات خفيفة لأن RAM أقل من 4GB." else "\nAdaptive اختار إعدادات متوازنة حسب RAM الجهاز."
                        }
                        1 -> applyPreset(files, preset(true))
                        2 -> applyPreset(files, preset(true, helioG85 = true))
                        3 -> applyPreset(files, preset(false))
                        4 -> {
                            val battery = preset(true, helioG85 = true).toMutableMap()
                            battery["renderDistance"] = { _ -> "4" }
                            battery["simulationDistance"] = { _ -> "3" }
                            battery["particles"] = { _ -> "0" }
                            battery["maxFps"] = { _ -> "60" }
                            applyPreset(files, battery)
                        }
                        else -> restore(files)
                    }
                } catch (e: Exception) { "فشل تطبيق الوضع: ${e.message}" }
                AlertDialog.Builder(activity).setTitle("نتيجة وضع الأداء").setMessage(message)
                    .setPositiveButton("تمام", null).show()
            }.show()
    }

    // ------------------------------------------------------------------ options.txt presets
    private fun preset(max: Boolean, helioG85: Boolean = false): Map<String, (String) -> String> {
        val p = LinkedHashMap<String, (String) -> String>()
        // Mali-G52 MC2 is an entry-level GPU: keep chunk and simulation load conservative.
        p["renderDistance"] = { _ -> if (helioG85) "5" else if (max) "6" else "8" }
        p["simulationDistance"] = { _ -> if (helioG85) "4" else if (max) "5" else "8" }
        p["particles"] = { _ -> if (max) "2" else "1" }
        p["graphicsMode"] = { _ -> "0" }
        p["fancyGraphics"] = { _ -> "false" }
        p["ao"] = { old -> if (old == "true" || old == "false") "false" else "0" }
        p["entityShadows"] = { _ -> "false" }
        p["biomeBlendRadius"] = { _ -> if (max || helioG85) "0" else "2" }
        p["mipmapLevels"] = { _ -> if (max || helioG85) "0" else "2" }
        p["enableVsync"] = { _ -> "false" }
        // 260 is the maximum value of Java Edition's maxFps slider (unlimited).
        // The old 120 value silently capped every normal/adaptive profile at 120 FPS.
        p["maxFps"] = { _ -> "260" }
        p["entityDistanceScaling"] = { _ -> if (max || helioG85) "0.5" else "0.75" }
        p["renderClouds"] = { _ -> "\"false\"" }
        return p
    }

    private fun optionFiles(): List<File> {
        val out = ArrayList<File>()
        for (root in XeroxAdmin.roots()) {
            File(root, "options.txt").takeIf { it.isFile }?.let { out.add(it) }
            root.resolve("versions").listFiles()?.forEach { v ->
                File(v, "options.txt").takeIf { it.isFile }?.let { out.add(it) }
            }
        }
        return out
    }

    private fun optimizeOptions(activity: Activity) {
        val files = optionFiles()
        if (files.isEmpty()) {
            Toast.makeText(activity, "مفيش options.txt. شغّل اللعبة مرة واحدة الأول.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(activity).setTitle("Preset")
            .setItems(arrayOf("متوازن (مسافة رؤية 8، بدون حد 120 FPS)", "أقصى FPS (مسافة رؤية 6، بدون حد FPS)", "↩ استرجاع الأصلي")) { _, i ->
                val msg = try {
                    if (i == 2) restore(files) else applyPreset(files, preset(i == 1))
                } catch (e: Exception) {
                    "فشل: ${e.message}"
                }
                AlertDialog.Builder(activity).setMessage(msg).setPositiveButton("تمام", null).show()
            }.show()
    }

    private fun applyPreset(files: List<File>, map: Map<String, (String) -> String>): String {
        var total = 0
        for (f in files) {
            val bak = File(f.path + BACKUP_SUFFIX)
            if (!bak.exists()) f.copyTo(bak)
            val lines = f.readLines().map { line ->
                val idx = line.indexOf(':')
                if (idx <= 0) line else {
                    val key = line.substring(0, idx)
                    val fn = map[key]
                    if (fn != null) {
                        val neu = key + ":" + fn(line.substring(idx + 1))
                        if (neu != line) total++
                        neu
                    } else line
                }
            }
            f.writeText(lines.joinToString("\n") + "\n")
        }
        return "اتعدّل $total إعداد في ${files.size} ملف.\nفي نسخة احتياطية جنب كل ملف (.xerox.bak). الإعدادات اللي مش موجودة في الملف ما اتلمستش."
    }

    private fun restore(files: List<File>): String {
        var n = 0
        for (f in files) {
            val bak = File(f.path + BACKUP_SUFFIX)
            if (bak.isFile) { bak.copyTo(f, overwrite = true); n++ }
        }
        return if (n == 0) "مفيش نسخة احتياطية." else "اترجع $n ملف."
    }

    // ------------------------------------------------------------------ Quick Download
    private class Inst(val dir: File, val root: File, val mc: String?, val loader: String?)

    private fun installed(): List<Inst> {
        val out = ArrayList<Inst>()
        val mcRegex = Regex("""\d+\.\d+(?:\.\d+)?""")
        for (root in XeroxAdmin.roots()) {
            root.resolve("versions").listFiles()?.filter { it.isDirectory && File(it, it.name + ".json").isFile }
                ?.sortedBy { it.name.lowercase() }?.forEach { d ->
                    val n = d.name.lowercase()
                    val loader = when {
                        n.contains("neoforge") -> "neoforge"
                        n.contains("forge") -> "forge"
                        n.contains("fabric") -> "fabric"
                        n.contains("quilt") -> "quilt"
                        else -> null
                    }
                    out.add(Inst(d, root, mcRegex.find(n)?.value, loader))
                }
        }
        return out
    }

    private fun quickDownload(activity: Activity) {
        val list = installed()
        if (list.isEmpty()) {
            Toast.makeText(activity, "مفيش نسخ متثبتة", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(activity).setTitle("اختار النسخة")
            .setItems(list.map { it.dir.name }.toTypedArray()) { _, i ->
                val inst = list[i]
                if (inst.mc == null) {
                    Toast.makeText(activity, "مقدرتش أعرف نسخة ماينكرافت من الاسم", Toast.LENGTH_LONG).show()
                } else if (inst.loader == null) {
                    AlertDialog.Builder(activity).setTitle("الـ Loader؟")
                        .setItems(loaderNames.toTypedArray()) { _, k -> pickMod(activity, inst, loaderNames[k]) }.show()
                } else pickMod(activity, inst, inst.loader)
            }.show()
    }

    private fun pickMod(activity: Activity, inst: Inst, loader: String) {
        val mods = kit.filter { loader in it.loaders }
        if (mods.isEmpty()) {
            Toast.makeText(activity, "مفيش مودات في القائمة للـ loader ده", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = (listOf("⬇ حمّل الكل (${mods.size})") + mods.map { "⬇ ${it.title} — ${it.note}" }).toTypedArray()
        AlertDialog.Builder(activity).setTitle("Quick Download — ${inst.mc} / $loader")
            .setItems(labels) { _, i ->
                val chosen = if (i == 0) mods else listOf(mods[i - 1])
                val modsDir = File(inst.dir, "mods").takeIf { it.isDirectory } ?: File(inst.root, "mods")
                Toast.makeText(activity, "جاري التحميل...", Toast.LENGTH_SHORT).show()
                Thread {
                    val report = StringBuilder()
                    for (m in chosen) {
                        report.append(m.title).append(": ")
                        report.append(try { download(m.slug, inst.mc!!, loader, modsDir) } catch (e: Exception) { "فشل (${e.message})" })
                        report.append('\n')
                    }
                    report.append("\nالفولدر: ").append(modsDir.path)
                    activity.runOnUiThread {
                        AlertDialog.Builder(activity).setTitle("النتيجة").setMessage(report.toString())
                            .setPositiveButton("تمام", null).show()
                    }
                }.start()
            }.show()
    }

    private fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.setRequestProperty("User-Agent", UA)
        try {
            if (c.responseCode == 404) throw IllegalStateException("مش موجود على Modrinth")
            if (c.responseCode != 200) throw IllegalStateException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** Newest release build for [mc] + [loader] (falls back to beta/alpha only if no release exists). */
    private fun download(slug: String, mc: String, loader: String, dir: File): String {
        val url = "https://api.modrinth.com/v2/project/" + URLEncoder.encode(slug, "UTF-8") +
            "/version?game_versions=" + URLEncoder.encode("[\"$mc\"]", "UTF-8") +
            "&loaders=" + URLEncoder.encode("[\"$loader\"]", "UTF-8")
        val arr = JSONArray(httpGet(url))
        val versions = (0 until arr.length()).map { arr.getJSONObject(it) }
            .sortedByDescending { it.optString("date_published") }
        var best: JSONObject? = null
        for (type in listOf("release", "beta", "alpha")) {
            best = versions.firstOrNull { it.optString("version_type") == type }
            if (best != null) break
        }
        if (best == null) return "مفيش إصدار متوافق مع $mc"
        val files = best.getJSONArray("files")
        var file = files.getJSONObject(0)
        for (i in 0 until files.length()) {
            if (files.getJSONObject(i).optBoolean("primary")) { file = files.getJSONObject(i); break }
        }
        val name = File(file.getString("filename")).name
        val target = File(dir, name)
        if (target.isFile) return "متثبت بالفعل ($name)"
        dir.mkdirs()
        val part = File(dir, "$name.part")
        val c = URL(file.getString("url")).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", UA)
        val md = MessageDigest.getInstance("SHA-512")
        try {
            if (c.responseCode != 200) return "فشل التحميل: HTTP ${c.responseCode}"
            c.inputStream.use { input -> part.outputStream().use { out ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
            } }
        } finally {
            c.disconnect()
        }
        val expected = file.optJSONObject("hashes")?.optString("sha512").orEmpty()
        val actual = md.digest().joinToString("") { "%02x".format(it) }
        if (expected.isNotEmpty() && !expected.equals(actual, ignoreCase = true)) {
            part.delete()
            return "فشل: الـ hash مش مطابق (الملف اتمسح)"
        }
        part.renameTo(target)
        return "تم: $name (${best.optString("version_type")} ${best.optString("version_number")})"
    }

    // ------------------------------------------------------------------ Tips
    private fun tips(activity: Activity) {
        val text = """
• الـ renderer أهم إعداد على الموبايل. جرّب أكتر من واحد على نفس العالم وقارن.
• قلّل مسافة الرؤية (Render distance) لـ 6–8 ومسافة المحاكاة لـ 5.
• الرسوميات Fast، الجزيئات Minimal، الظلال والـ Smooth Lighting مقفولين.
• ما تدّيش اللعبة رام أكتر من نص رام الجهاز تقريبًا. رام زيادة ممكن يبطّئ.
• قفّل التطبيقات اللي في الخلفية وطفّي موفّر البطارية وقت اللعب (الموفّر بيقلل سرعة المعالج).
• الجهاز بيسخن فبيقلل سرعته؛ غلاف تقيل أو شحن وقت اللعب بيأثر.
• مودات الأداء (Sodium, Lithium, FerriteCore...) بتفرق جامد، بس جرّب واحد واحد: بعضها ممكن يتعارض مع renderer معين.
• الأرقام دي إرشادات عامة؛ النتيجة الفعلية بتختلف حسب الجهاز والنسخة.
""".trimIndent()
        val tv = TextView(activity).apply { this.text = text; textSize = 13f; setPadding(40, 20, 40, 20) }
        AlertDialog.Builder(activity).setTitle("نصايح الأداء")
            .setView(ScrollView(activity).apply { addView(tv) })
            .setPositiveButton("تمام", null).show()
    }
}
