package com.tungsten.fcl.xerox

import android.app.Activity
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.io.File

/** Mod template / data pack / resource pack generators (admin only). Files are written under the game folder. */
object XeroxCreators {
    private const val D = "$"

    // label to (datapack format, resourcepack format)
    private val versions = listOf(
        "1.21.x" to (48 to 34),
        "1.20.5 / 1.20.6" to (41 to 32),
        "1.20.2 – 1.20.4" to (26 to 22),
        "1.20 / 1.20.1" to (15 to 15),
        "1.19.4" to (12 to 13)
    )

    private fun id(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_').ifEmpty { "xerox" }

    private fun chooseRoot(activity: Activity, onPick: (File) -> Unit) {
        val roots = XeroxAdmin.roots()
        when (roots.size) {
            0 -> Toast.makeText(activity, "مفيش فولدر لعبة", Toast.LENGTH_SHORT).show()
            1 -> onPick(roots[0])
            else -> AlertDialog.Builder(activity).setTitle("فولدر اللعبة")
                .setItems(roots.map { it.path }.toTypedArray()) { _, i -> onPick(roots[i]) }.show()
        }
    }

    private fun chooseVersion(activity: Activity, onPick: (Pair<Int, Int>) -> Unit) {
        AlertDialog.Builder(activity).setTitle("نسخة ماينكرافت")
            .setItems(versions.map { it.first }.toTypedArray()) { _, i -> onPick(versions[i].second) }.show()
    }

    private fun ask(activity: Activity, title: String, fields: List<Pair<String, String>>, onOk: (List<String>) -> Unit) {
        val boxes = fields.map { (hint, def) ->
            EditText(activity).apply {
                this.hint = hint
                setText(def)
                inputType = InputType.TYPE_CLASS_TEXT
            }
        }
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
            boxes.forEach { addView(it) }
        }
        AlertDialog.Builder(activity).setTitle(title).setView(ScrollView(activity).apply { addView(col) })
            .setPositiveButton("إنشاء") { _, _ -> onOk(boxes.map { it.text.toString().trim() }) }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun done(activity: Activity, where: File) {
        AlertDialog.Builder(activity).setTitle("تم").setMessage("اتعمل في:\n${where.path}\n\nتقدر تعدله من التيرمينال السري.")
            .setPositiveButton("تمام", null).show()
    }

    // ---------------------------------------------------------------- Data pack
    fun dataPack(activity: Activity) {
        if (!XeroxAdmin.hasAccess(XeroxAdmin.Feature.DATA_PACK)) return
        chooseRoot(activity) { root ->
            chooseVersion(activity) { (dataFormat, _) ->
                ask(activity, "Data Pack Creator", listOf("اسم الباك" to "my_datapack", "Namespace" to "mypack", "الوصف" to "Made with XEROX")) { f ->
                    val name = id(f[0]); val ns = id(f[1])
                    val worlds = File(root, "saves").listFiles()?.filter { it.isDirectory }?.sortedBy { it.name } ?: emptyList()
                    val labels = (listOf("📁 xerox_creator/datapacks (إخراج عام)") + worlds.map { "🌍 ${it.name}" }).toTypedArray()
                    AlertDialog.Builder(activity).setTitle("احفظ فين؟").setItems(labels) { _, i ->
                        val base = if (i == 0) File(root, "xerox_creator/datapacks") else File(worlds[i - 1], "datapacks")
                        val pack = File(base, name)
                        val fn = if (dataFormat >= 48) "function" else "functions"
                        File(pack, "data/$ns/$fn").mkdirs()
                        File(pack, "data/minecraft/tags/$fn").mkdirs()
                        File(pack, "pack.mcmeta").writeText(
                            """{
  "pack": {
    "pack_format": $dataFormat,
    "description": ${jsonStr(f[2])}
  }
}
"""
                        )
                        File(pack, "data/$ns/$fn/hello.mcfunction").writeText("say Hello from $name!\n")
                        File(pack, "data/minecraft/tags/$fn/load.json").writeText("""{ "values": ["$ns:hello"] }
""")
                        done(activity, pack)
                    }.show()
                }
            }
        }
    }

    // ---------------------------------------------------------------- Resource pack
    fun resourcePack(activity: Activity) {
        if (!XeroxAdmin.hasAccess(XeroxAdmin.Feature.RESOURCE_PACK)) return
        chooseRoot(activity) { root ->
            chooseVersion(activity) { (_, resFormat) ->
                ask(activity, "Resource Pack Studio", listOf("اسم الباك" to "my_resourcepack", "الوصف" to "Made with XEROX")) { f ->
                    val pack = File(root, "resourcepacks/${id(f[0])}")
                    listOf("textures/block", "textures/item", "models/block", "models/item", "lang", "sounds").forEach {
                        File(pack, "assets/minecraft/$it").mkdirs()
                    }
                    File(pack, "pack.mcmeta").writeText(
                        """{
  "pack": {
    "pack_format": $resFormat,
    "description": ${jsonStr(f[1])}
  }
}
"""
                    )
                    File(pack, "README.txt").writeText("حط الـ PNG بتاعك في assets/minecraft/textures/... بنفس اسم الملف الأصلي. pack.png (128x128) اختياري.\n")
                    done(activity, pack)
                }
            }
        }
    }

    // ---------------------------------------------------------------- Mod template (Fabric)
    fun modTemplate(activity: Activity) {
        if (!XeroxAdmin.hasAccess(XeroxAdmin.Feature.MOD_TEMPLATE)) return
        chooseRoot(activity) { root ->
            ask(
                activity, "Mod Template (Fabric)",
                listOf("Mod ID" to "mymod", "اسم المود" to "My Mod", "Package" to "com.example.mymod", "Minecraft" to "1.21", "Fabric Loader" to "0.16.5", "Fabric API" to "0.100.1+1.21")
            ) { f ->
                val modId = id(f[0]); val pkg = f[2].lowercase().replace(Regex("[^a-z0-9_.]"), "").ifEmpty { "com.example.$modId" }
                val safeName = f[1].replace("\"", "")
                val cls = modId.split('_').joinToString("") { it.replaceFirstChar { c -> c.uppercase() } } + "Mod"
                val dir = File(root, "xerox_creator/mods/$modId")
                val src = File(dir, "src/main/java/${pkg.replace('.', '/')}").apply { mkdirs() }
                File(dir, "src/main/resources/assets/$modId").mkdirs()

                File(dir, "settings.gradle").writeText(
                    """pluginManagement {
    repositories {
        maven { url = 'https://maven.fabricmc.net/' }
        mavenCentral()
        gradlePluginPortal()
    }
}
"""
                )
                File(dir, "gradle.properties").writeText(
                    """org.gradle.jvmargs=-Xmx1G
minecraft_version=${f[3]}
loader_version=${f[4]}
fabric_version=${f[5]}
loom_version=1.7-SNAPSHOT
mod_version=1.0.0
maven_group=$pkg
archives_base_name=$modId
"""
                )
                File(dir, "build.gradle").writeText(
                    """plugins {
    id 'fabric-loom' version "${D}{loom_version}"
}

version = project.mod_version
group = project.maven_group
base { archivesName = project.archives_base_name }

dependencies {
    minecraft "com.mojang:minecraft:${D}{project.minecraft_version}"
    mappings loom.officialMojangMappings()
    modImplementation "net.fabricmc:fabric-loader:${D}{project.loader_version}"
    modImplementation "net.fabricmc.fabric-api:fabric-api:${D}{project.fabric_version}"
}

processResources {
    inputs.property "version", project.version
    filesMatching("fabric.mod.json") { expand "version": project.version }
}

tasks.withType(JavaCompile).configureEach { options.release = 21 }
java { withSourcesJar() }
"""
                )
                File(dir, "src/main/resources/fabric.mod.json").writeText(
                    """{
  "schemaVersion": 1,
  "id": "$modId",
  "version": "${D}{version}",
  "name": ${jsonStr(f[1])},
  "description": "Created with XEROX Mod Template Generator.",
  "environment": "*",
  "entrypoints": { "main": ["$pkg.$cls"] },
  "depends": {
    "fabricloader": ">=${f[4]}",
    "minecraft": "~${f[3]}",
    "java": ">=21",
    "fabric-api": "*"
  }
}
"""
                )
                File(src, "$cls.java").writeText(
                    """package $pkg;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class $cls implements ModInitializer {
    public static final String MOD_ID = "$modId";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("${safeName} loaded!");
    }
}
"""
                )
                File(dir, "README.txt").writeText("Fabric template. لازم تبنيه على كمبيوتر فيه JDK 21: gradlew build\nغيّر نسخ Loader / Fabric API لو Gradle اشتكى منهم.\n")
                done(activity, dir)
            }
        }
    }

    private fun jsonStr(s: String): String =
        "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
}
