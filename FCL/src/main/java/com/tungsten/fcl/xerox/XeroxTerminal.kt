package com.tungsten.fcl.xerox

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/**
 * Secret terminal. Built-in commands only (no real shell), locked inside one game folder:
 * every path is canonicalised and must stay under the chosen root.
 */
object XeroxTerminal {

    fun show(activity: Activity) {
        if (!XeroxAdmin.hasAccess(XeroxAdmin.Feature.TERMINAL)) return
        val roots = XeroxAdmin.roots()
        if (roots.isEmpty()) return
        val session = Session(roots)

        val dialog = Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val out = TextView(activity).apply {
            setTextColor(Color.parseColor("#33FF66"))
            typeface = Typeface.MONOSPACE
            textSize = 12f
            setPadding(24, 24, 24, 24)
            setTextIsSelectable(true)
        }
        val scroll = ScrollView(activity).apply { addView(out) }
        val input = EditText(activity).apply {
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            hint = "help"
            typeface = Typeface.MONOSPACE
            textSize = 14f
            maxLines = 1
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEND
            setBackgroundColor(Color.parseColor("#1A1A1A"))
            setPadding(24, 24, 24, 24)
        }
        fun print(text: String) {
            out.append(text + "\n")
            scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
        print("XEROX terminal — اكتب help\n" + session.prompt())
        input.setOnEditorActionListener { _, _, _ ->
            val line = input.text.toString()
            input.text.clear()
            print("> $line")
            if (line.trim() == "exit") {
                dialog.dismiss()
            } else if (line.trim() == "clear") {
                out.text = ""
                print(session.prompt())
            } else {
                print(session.run(line))
                print(session.prompt())
            }
            true
        }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            gravity = Gravity.BOTTOM
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        dialog.setContentView(root)
        dialog.setOnDismissListener { /* nothing persists */ }
        dialog.show()
        input.requestFocus()
    }

    private class Session(private val roots: List<File>) {
        private var root: File = roots.first().canonicalFile
        private var cwd: File = root

        fun prompt(): String = "${rel(cwd)} $"

        private fun rel(f: File): String {
            val r = f.canonicalPath.removePrefix(root.canonicalPath)
            return if (r.isEmpty()) "/" else r
        }

        private fun resolve(path: String): File? {
            val f = (if (path.startsWith("/")) File(root, path) else File(cwd, path)).canonicalFile
            val rp = root.canonicalPath
            return if (f.path == rp || f.path.startsWith(rp + File.separator)) f else null
        }

        private fun tokenize(line: String): List<String> {
            val tokens = ArrayList<String>()
            val sb = StringBuilder()
            var quote = false
            var has = false
            for (c in line) {
                when {
                    c == '"' -> { quote = !quote; has = true }
                    c == ' ' && !quote -> { if (has) { tokens.add(sb.toString()); sb.clear(); has = false } }
                    else -> { sb.append(c); has = true }
                }
            }
            if (has) tokens.add(sb.toString())
            return tokens
        }

        fun run(line: String): String {
            val t = tokenize(line)
            if (t.isEmpty()) return ""
            val a = t.drop(1)
            return try {
                when (t[0]) {
                    "help" -> HELP
                    "pwd" -> rel(cwd)
                    "root" -> {
                        if (a.isEmpty()) roots.mapIndexed { i, r -> "${i + 1}) ${r.path}${if (r.canonicalFile == root) "  *" else ""}" }.joinToString("\n")
                        else {
                            val i = a[0].toIntOrNull()?.minus(1)
                            if (i == null || i !in roots.indices) "رقم غلط" else {
                                root = roots[i].canonicalFile; cwd = root; "root = ${root.path}"
                            }
                        }
                    }
                    "ls" -> {
                        val long = a.contains("-l")
                        val target = resolve(a.firstOrNull { !it.startsWith("-") } ?: ".") ?: return DENIED
                        if (!target.exists()) return "مش موجود"
                        val files = target.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: return "فاضي"
                        files.joinToString("\n") {
                            val name = it.name + if (it.isDirectory) "/" else ""
                            if (long) "%10d  %s".format(if (it.isDirectory) 0L else it.length(), name) else name
                        }.ifEmpty { "(فاضي)" }
                    }
                    "cd" -> {
                        val target = resolve(a.firstOrNull() ?: "/") ?: return DENIED
                        if (target.isDirectory) { cwd = target; "" } else "مش فولدر"
                    }
                    "cat" -> {
                        val f = resolve(need(a, 0)) ?: return DENIED
                        if (!f.isFile) return "مش ملف"
                        if (f.length() > 20_000) return "الملف كبير (${f.length()} بايت). استخدم grep."
                        val bytes = f.readBytes()
                        if (bytes.any { it == 0.toByte() }) "ملف binary (زي level.dat) — مش نص، مينفعش يتعرض." else String(bytes, Charsets.UTF_8)
                    }
                    "mkdir" -> { val f = resolve(need(a, 0)) ?: return DENIED; if (f.mkdirs()) "تم" else "فشل/موجود" }
                    "touch" -> { val f = resolve(need(a, 0)) ?: return DENIED; f.parentFile?.mkdirs(); f.createNewFile(); "تم" }
                    "write", "append" -> {
                        val f = resolve(need(a, 0)) ?: return DENIED
                        val text = a.drop(1).joinToString(" ").replace("\\n", "\n")
                        f.parentFile?.mkdirs()
                        if (t[0] == "write") f.writeText(text) else f.appendText(text)
                        "تم"
                    }
                    "replace" -> {
                        val f = resolve(need(a, 0)) ?: return DENIED
                        if (a.size < 3) return "replace <file> <old> <new>"
                        val s = f.readText()
                        if (!s.contains(a[1])) "النص مش موجود" else { f.writeText(s.replace(a[1], a[2])); "تم" }
                    }
                    "rm" -> {
                        val recursive = a.contains("-r")
                        val f = resolve(a.firstOrNull { !it.startsWith("-") } ?: return "rm [-r] <path>") ?: return DENIED
                        if (f == root) return DENIED
                        if (f.isDirectory && !recursive) "فولدر: استخدم rm -r"
                        else if (f.deleteRecursively()) "اتمسح" else "فشل"
                    }
                    "cp" -> {
                        val src = resolve(need(a, 0)) ?: return DENIED
                        val dst = resolve(need(a, 1)) ?: return DENIED
                        src.copyRecursively(dst, overwrite = true); "تم"
                    }
                    "mv" -> {
                        val src = resolve(need(a, 0)) ?: return DENIED
                        val dst = resolve(need(a, 1)) ?: return DENIED
                        if (src == root) return DENIED
                        if (src.renameTo(dst)) "تم" else { src.copyRecursively(dst, overwrite = true); src.deleteRecursively(); "تم" }
                    }
                    "zip" -> {
                        val src = resolve(need(a, 0)) ?: return DENIED
                        val dst = resolve(need(a, 1)) ?: return DENIED
                        if (!src.isDirectory) return "zip <folder> <out.zip>"
                        XeroxFiles.zipDir(src, dst); "تم"
                    }
                    "unzip" -> {
                        val src = resolve(need(a, 0)) ?: return DENIED
                        val dst = resolve(a.getOrNull(1) ?: ".") ?: return DENIED
                        "اتفك ${XeroxFiles.unzip(src, dst)} ملف"
                    }
                    "find" -> {
                        val q = need(a, 0).lowercase()
                        cwd.walkTopDown().filter { it.name.lowercase().contains(q) }.take(100)
                            .joinToString("\n") { rel(it) }.ifEmpty { "ملقيتش" }
                    }
                    "grep" -> {
                        val q = need(a, 0)
                        val f = resolve(need(a, 1)) ?: return DENIED
                        f.readLines().withIndex().filter { it.value.contains(q) }.take(100)
                            .joinToString("\n") { "${it.index + 1}: ${it.value}" }.ifEmpty { "ملقيتش" }
                    }
                    "tree" -> {
                        val depth = a.firstOrNull()?.toIntOrNull() ?: 2
                        val sb = StringBuilder()
                        fun walk(d: File, level: Int) {
                            if (level > depth) return
                            d.listFiles()?.sortedBy { it.name.lowercase() }?.take(60)?.forEach {
                                sb.append("  ".repeat(level)).append(it.name).append(if (it.isDirectory) "/" else "").append('\n')
                                if (it.isDirectory) walk(it, level + 1)
                            }
                        }
                        walk(cwd, 0); sb.toString().trimEnd().ifEmpty { "(فاضي)" }
                    }
                    else -> "أمر مش معروف: ${t[0]} (help)"
                }
            } catch (e: IllegalArgumentException) {
                e.message ?: "ناقص باراميتر"
            } catch (e: Exception) {
                "خطأ: ${e.message}"
            }
        }

        private fun need(a: List<String>, i: Int): String =
            a.getOrNull(i) ?: throw IllegalArgumentException("ناقص باراميتر (help)")

        companion object {
            const val DENIED = "ممنوع: برة فولدر اللعبة"
            const val HELP = """help | pwd | root [n] | ls [-l] [p] | cd p | cat f | tree [n]
mkdir p | touch f | write f text | append f text | replace f old new
rm [-r] p | cp a b | mv a b | zip dir out.zip | unzip f.zip [dir]
find name | grep text f | clear | exit
(المسارات بين " " لو فيها مسافات؛ \n = سطر جديد؛ الشغل جوه فولدر اللعبة بس)"""
        }
    }
}
