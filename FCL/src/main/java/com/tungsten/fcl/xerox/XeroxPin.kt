package com.tungsten.fcl.xerox

import android.app.Activity
import android.content.Context
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Launcher PIN lock (light feature). When a PIN is set, the launcher asks for it every time it starts.
 * Only a salted hash is stored. The admin can remove a forgotten PIN from the panel.
 */
object XeroxPin {
    private const val PREFS = "launcher"
    private const val K_HASH = "xerox_pin_hash"
    private const val K_SALT = "xerox_pin_salt"
    private const val K_FAILS = "xerox_pin_fails"
    private const val K_LOCK = "xerox_pin_lock_until"
    private const val ROUNDS = 20000
    private const val FREE = 5

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @JvmStatic
    fun isEnabled(c: Context): Boolean = prefs(c).getString(K_HASH, null) != null

    private fun hash(salt: String, pin: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var h = md.digest((salt + pin).toByteArray(Charsets.UTF_8))
        repeat(ROUNDS - 1) { md.reset(); md.update(h); md.update(salt.toByteArray(Charsets.UTF_8)); h = md.digest() }
        return h.joinToString("") { "%02x".format(it) }
    }

    private fun check(c: Context, pin: String): Boolean {
        val p = prefs(c)
        val salt = p.getString(K_SALT, null) ?: return false
        val expected = p.getString(K_HASH, null) ?: return false
        return MessageDigest.isEqual(expected.toByteArray(), hash(salt, pin).toByteArray())
    }

    private fun save(c: Context, pin: String) {
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val salt = bytes.joinToString("") { "%02x".format(it) }
        prefs(c).edit().putString(K_SALT, salt).putString(K_HASH, hash(salt, pin))
            .putInt(K_FAILS, 0).putLong(K_LOCK, 0L).apply()
    }

    private fun clear(c: Context) {
        prefs(c).edit().remove(K_SALT).remove(K_HASH).putInt(K_FAILS, 0).putLong(K_LOCK, 0L).apply()
    }

    private fun lockedSeconds(c: Context): Long =
        ((prefs(c).getLong(K_LOCK, 0L) - System.currentTimeMillis()) / 1000).coerceAtLeast(0)

    private fun fail(c: Context) {
        val p = prefs(c)
        val n = p.getInt(K_FAILS, 0) + 1
        val e = p.edit().putInt(K_FAILS, n)
        if (n >= FREE) e.putLong(K_LOCK, System.currentTimeMillis() + (1L shl (n - FREE).coerceAtMost(6)) * 60_000L)
        e.apply()
    }

    private fun field(a: Activity, hint: String) = EditText(a).apply {
        this.hint = hint
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        setPadding(60, 40, 60, 40)
    }

    /** Called from MainActivity on start: blocks the launcher until the right PIN is entered. */
    @JvmStatic
    fun lockIfNeeded(activity: Activity) {
        if (!isEnabled(activity)) return
        activity.window.decorView.post {
            if (!activity.isFinishing && !activity.isDestroyed) askToUnlock(activity)
        }
    }

    private fun askToUnlock(activity: Activity) {
        val box = field(activity, "PIN")
        val dialog = AlertDialog.Builder(activity)
            .setTitle("PIN")
            .setView(box)
            .setCancelable(false)
            .setPositiveButton("فتح", null)
            .setNegativeButton("خروج") { _, _ -> activity.finishAffinity() }
            .create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val wait = lockedSeconds(activity)
            if (wait > 0) {
                Toast.makeText(activity, "مقفول، جرب بعد ${(wait + 59) / 60} دقيقة", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val pin = box.text.toString()
            box.text.clear()
            if (check(activity, pin)) {
                prefs(activity).edit().putInt(K_FAILS, 0).putLong(K_LOCK, 0L).apply()
                dialog.dismiss()
            } else {
                fail(activity)
                Toast.makeText(activity, "PIN غلط", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Settings for the PIN, reachable from the admin panel (admin code or light code). */
    fun showMenu(activity: Activity) {
        val on = isEnabled(activity)
        val isAdmin = XeroxAdmin.hasAccess(XeroxAdmin.Feature.SPECIAL_ACCOUNT) // true only for the full admin session
        val items = ArrayList<String>()
        items.add(if (on) "تغيير الـ PIN" else "تعيين PIN")
        if (on) items.add(if (isAdmin) "مسح الـ PIN (أدمن)" else "مسح الـ PIN")
        AlertDialog.Builder(activity)
            .setTitle("PIN Lock — ${if (on) "شغال" else "مقفول"}")
            .setItems(items.toTypedArray()) { _, i ->
                if (i == 0) setNew(activity, on) else clearFlow(activity, isAdmin)
            }
            .show()
    }

    private fun setNew(activity: Activity, replacing: Boolean) {
        fun enterNew() {
            val a = field(activity, "PIN جديد (4–8 أرقام)")
            val b = field(activity, "أكده")
            val col = android.widget.LinearLayout(activity).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                addView(a); addView(b)
            }
            AlertDialog.Builder(activity).setTitle("PIN جديد").setView(col)
                .setPositiveButton("حفظ") { _, _ ->
                    val p1 = a.text.toString(); val p2 = b.text.toString()
                    when {
                        p1.length !in 4..8 -> Toast.makeText(activity, "من 4 لـ 8 أرقام", Toast.LENGTH_SHORT).show()
                        p1 != p2 -> Toast.makeText(activity, "مش متطابقين", Toast.LENGTH_SHORT).show()
                        else -> { save(activity, p1); Toast.makeText(activity, "اتحفظ", Toast.LENGTH_SHORT).show() }
                    }
                }
                .setNegativeButton(android.R.string.cancel, null).show()
        }
        if (!replacing || XeroxAdmin.hasAccess(XeroxAdmin.Feature.SPECIAL_ACCOUNT)) enterNew()
        else verifyOld(activity) { enterNew() }
    }

    private fun clearFlow(activity: Activity, isAdmin: Boolean) {
        if (isAdmin) { clear(activity); Toast.makeText(activity, "اتمسح", Toast.LENGTH_SHORT).show() }
        else verifyOld(activity) { clear(activity); Toast.makeText(activity, "اتمسح", Toast.LENGTH_SHORT).show() }
    }

    private fun verifyOld(activity: Activity, ok: () -> Unit) {
        val box = field(activity, "PIN الحالي")
        AlertDialog.Builder(activity).setTitle("PIN الحالي").setView(box)
            .setPositiveButton("تأكيد") { _, _ ->
                val wait = lockedSeconds(activity)
                if (wait > 0) Toast.makeText(activity, "مقفول، جرب بعد ${(wait + 59) / 60} دقيقة", Toast.LENGTH_SHORT).show()
                else if (check(activity, box.text.toString())) ok()
                else { fail(activity); Toast.makeText(activity, "PIN غلط", Toast.LENGTH_SHORT).show() }
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
}
