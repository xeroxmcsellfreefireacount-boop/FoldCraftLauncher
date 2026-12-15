package com.tungsten.fcl.xerox

import android.app.Activity
import android.app.ActivityManager
import android.os.Build
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import java.io.File
import java.util.Locale

/**
 * Offline XEROX helper. It gives device-aware, rule-based recommendations without
 * pretending to be a remote generative model or uploading device data.
 */
object XeroxAssistant {
    fun show(activity: Activity) {
        val am = activity.getSystemService(Activity.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val totalGb = memory.totalMem / (1024.0 * 1024.0 * 1024.0)
        val freeGb = memory.availMem / (1024.0 * 1024.0 * 1024.0)
        val lowRam = am.isLowRamDevice
        val model = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        val advice = buildString {
            appendLine("XEROX AI Assistant — تحليل محلي")
            appendLine("الجهاز: $model")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine(String.format(Locale.US, "RAM: %.1f GB إجمالي / %.1f GB متاح حالياً", totalGb, freeGb))
            appendLine()
            appendLine("التوصيات:")
            when {
                Build.MANUFACTURER.equals("Lenovo", ignoreCase = true) &&
                    (model.contains("TB305", ignoreCase = true) || model.contains("Tab One", ignoreCase = true)) -> {
                    appendLine("• الجهاز مطابق لعائلة Lenovo Tab One / Helio G85: استخدم وضع Helio G85 في Performance Profiles.")
                    appendLine("• ابدأ بمسافة رؤية 5 وSimulation Distance 4، بدون Shaders أو Resource Packs عالية الدقة.")
                    appendLine("• جرّب MobileGlues أولاً ثم قارن Renderer آخر بنفس العالم والإعدادات.")
                    appendLine("• اترك الذاكرة على Auto كبداية؛ لا تحجز كل RAM للعبة.")
                }
                lowRam || totalGb < 4.0 -> {
                    appendLine("• ابدأ بوضع Maximum FPS أو Battery Saver.")
                    appendLine("• Render Distance: من 4 إلى 6، وSimulation Distance: من 4 إلى 5.")
                    appendLine("• تجنّب الشيدرز وحزم الموارد عالية الدقة.")
                    appendLine("• لا تخصص معظم RAM للعبة؛ اترك مساحة للنظام.")
                }
                totalGb < 6.0 -> {
                    appendLine("• ابدأ بوضع Adaptive أو Balanced.")
                    appendLine("• Render Distance: من 6 إلى 8.")
                    appendLine("• اختبر Renderer مختلفاً واحداً في كل مرة، مع نفس العالم والإعدادات.")
                }
                else -> {
                    appendLine("• ابدأ بوضع Adaptive، ثم ارفع جودة الرسوم تدريجياً.")
                    appendLine("• Render Distance: من 8 إلى 10 كبداية، حسب الحرارة وثبات الإطارات.")
                    appendLine("• لا تفترض أن زيادة RAM أو تغيير Renderer سيحسن الأداء دائماً.")
                }
            }
            appendLine("• إذا ارتفعت حرارة الجهاز أو هبط الأداء بعد دقائق، قلّل الإعدادات واترك الجهاز يبرد.")
            appendLine()
            appendLine("• شاشة الجهاز 60Hz؛ عداد FPS ممكن يعرض أكثر من 60، لكن الشاشة لا تعرض أكثر من 60 تحديثاً مرئياً في الثانية.")
            appendLine("مهم: ده تحليل إرشادي محلي، مش قياس FPS مباشر ولا اتصال بخدمة AI سحابية. مفيش بيانات بتترفع.")
        }
        val text = TextView(activity).apply {
            this.text = advice
            textSize = 14f
            setPadding(28, 24, 28, 24)
        }
        AlertDialog.Builder(activity)
            .setTitle("XEROX AI Assistant")
            .setView(ScrollView(activity).apply { addView(text) })
            .setPositiveButton("فتح Performance Kit") { _, _ -> XeroxPerformance.show(activity) }
            .setNegativeButton("إغلاق", null)
            .show()
    }
}
