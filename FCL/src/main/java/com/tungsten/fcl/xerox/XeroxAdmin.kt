package com.tungsten.fcl.xerox

import android.app.Activity
import android.content.Context
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.tungsten.fclauncher.utils.FCLPath
import java.io.File
import java.security.MessageDigest

/**
 * Secret admin panel.
 *
 * - Entry is hidden: tap the About description 7 times quickly.
 * - The code is NEVER stored in the app. Only a salted, iterated SHA-256 hash is, so reading the
 *   APK does not reveal the code (it can still be brute-forced offline if someone extracts the hash,
 *   because a 4-digit code only has 10,000 combinations; the on-device lockout stops tapping attempts).
 * - Unlocked state lives in memory only: closing the app locks everything again.
 * - Features have a tier. Admin unlocks ALL. A future "light" code can unlock only light features.
 */
object XeroxAdmin {
    private const val SALT = "3540a0b7e5671c5fbcbd478caee207fc"
    private const val HASH = "7ad0139c33727a76651ddf333fb5bc995378aeb44e0e0c8dfb2be2d3bd4635a8"
    private const val ROUNDS = 50000

    // Light code: unlocks ONLY features marked light = true.
    private const val LIGHT_SALT = "4f083276866a53c40c28619988253935"
    private const val LIGHT_HASH = "cb84d5b151c503bcb92eaac278d6e82f8800a663abb4056fa17acde765438fd8"

    private const val PREFS = "launcher"
    private const val KEY_FAILS = "xerox_admin_fails"
    private const val KEY_LOCK_UNTIL = "xerox_admin_lock_until"
    private const val FREE_ATTEMPTS = 5

    enum class Feature(val title: String, val light: Boolean) {
        TERMINAL("Secret Terminal", false),
        MOD_TEMPLATE("Mod Template Generator", false),
        DATA_PACK("Data Pack Creator", false),
        RESOURCE_PACK("Resource Pack Studio", false),
        SPECIAL_ACCOUNT("Special Account (spaces / symbols / emoji)", false),
        MOD_MANAGER("Mod Manager (enable / disable)", false),
        LOG_VIEWER("Game Log Viewer", false),
        PIN("PIN Lock", true),
        WORLD_BACKUP("World Backup (zip)", true),
        STORAGE_REPORT("Storage Report", true)
    }

    @Volatile private var adminSession = false
    @Volatile private var lightSession = false

    @JvmStatic
    fun hasAccess(feature: Feature): Boolean = adminSession || (feature.light && lightSession)

    @JvmStatic
    fun lock() {
        adminSession = false
        lightSession = false
    }

    /** Game folders the secret tools may touch. */
    fun roots(): List<File> =
        // Do not recreate the legacy shared directory on every launch. Only inspect it
        // when it already exists; new installations use app-specific private storage.
        listOfNotNull(FCLPath.PRIVATE_COMMON_DIR, FCLPath.SHARED_COMMON_DIR)
            .map { File(it) }
            .filter { it.isDirectory }

    private fun hash(salt: String, code: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var h = md.digest((salt + code).toByteArray(Charsets.UTF_8))
        repeat(ROUNDS - 1) {
            md.reset()
            md.update(h)
            md.update(salt.toByteArray(Charsets.UTF_8))
            h = md.digest()
        }
        return h.joinToString("") { "%02x".format(it) }
    }

    private fun matches(expectedHex: String, actualHex: String): Boolean =
        MessageDigest.isEqual(expectedHex.toByteArray(), actualHex.toByteArray())

    /** Returns seconds still locked, or 0. */
    private fun lockedSeconds(context: Context): Long {
        val until = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LOCK_UNTIL, 0L)
        return ((until - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
    }

    private fun registerFailure(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val fails = prefs.getInt(KEY_FAILS, 0) + 1
        val editor = prefs.edit().putInt(KEY_FAILS, fails)
        if (fails >= FREE_ATTEMPTS) {
            // 1, 2, 4, 8 ... minutes (max 64) after every further wrong try
            val minutes = 1L shl (fails - FREE_ATTEMPTS).coerceAtMost(6)
            editor.putLong(KEY_LOCK_UNTIL, System.currentTimeMillis() + minutes * 60_000L)
        }
        editor.apply()
    }

    private fun registerSuccess(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_FAILS, 0).putLong(KEY_LOCK_UNTIL, 0L).apply()
    }

    /** Entry point called by the hidden gesture. */
    @JvmStatic
    fun open(activity: Activity) {
        if (adminSession || lightSession) {
            showPanel(activity)
            return
        }
        val locked = lockedSeconds(activity)
        if (locked > 0) {
            Toast.makeText(activity, "مقفول، جرب بعد ${(locked + 59) / 60} دقيقة", Toast.LENGTH_SHORT).show()
            return
        }
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "••••"
            setPadding(60, 40, 60, 40)
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle("Admin")
            .setView(input)
            .setPositiveButton("فتح", null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val code = input.text.toString()
            input.text.clear()
            val wait = lockedSeconds(activity)
            if (wait > 0) {
                Toast.makeText(activity, "مقفول، جرب بعد ${(wait + 59) / 60} دقيقة", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                return@setOnClickListener
            }
            val adminOk = matches(HASH, hash(SALT, code))
            val lightOk = LIGHT_HASH.isNotEmpty() && matches(LIGHT_HASH, hash(LIGHT_SALT, code))
            when {
                adminOk -> {
                    adminSession = true
                    registerSuccess(activity)
                    dialog.dismiss()
                    showPanel(activity)
                }
                lightOk -> {
                    lightSession = true
                    registerSuccess(activity)
                    dialog.dismiss()
                    showPanel(activity)
                }
                else -> {
                    registerFailure(activity)
                    Toast.makeText(activity, "الكود غلط", Toast.LENGTH_SHORT).show()
                    if (lockedSeconds(activity) > 0) dialog.dismiss()
                }
            }
        }
    }

    private fun showPanel(activity: Activity) {
        val items = Feature.values().filter { hasAccess(it) }
        val labels = (items.map { it.title } + "🔒 Lock").toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle("Admin Panel")
            .setItems(labels) { _, which ->
                if (which == items.size) {
                    lock()
                    Toast.makeText(activity, "اتقفل", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                when (items[which]) {
                    Feature.TERMINAL -> XeroxTerminal.show(activity)
                    Feature.MOD_TEMPLATE -> XeroxCreators.modTemplate(activity)
                    Feature.DATA_PACK -> XeroxCreators.dataPack(activity)
                    Feature.RESOURCE_PACK -> XeroxCreators.resourcePack(activity)
                    Feature.SPECIAL_ACCOUNT -> XeroxSpecialAccount.showToggle(activity)
                    Feature.MOD_MANAGER -> XeroxExtras.modManager(activity)
                    Feature.LOG_VIEWER -> XeroxExtras.logViewer(activity)
                    Feature.PIN -> XeroxPin.showMenu(activity)
                    Feature.WORLD_BACKUP -> XeroxExtras.worldBackup(activity)
                    Feature.STORAGE_REPORT -> XeroxExtras.storageReport(activity)
                }
            }
            .show()
    }
}

/**
 * "Special Account": an offline-style account whose name is kept exactly as typed
 * (spaces, symbols, emoji) instead of being rewritten with underscores.
 * Only usable after the admin enabled it. Call [normalizeName] from the account-creation code.
 */
object XeroxSpecialAccount {
    private const val KEY = "xerox_special_account"

    @JvmStatic
    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean(KEY, false)

    /**
     * Special Account names: spaces, symbols and emoji (incl. ZWJ / variation selectors) are all kept.
     * Only control characters are dropped. Counts code points, so an emoji is one character.
     */
    @JvmStatic
    fun sanitize(raw: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val cp = raw.codePointAt(i)
            if (!Character.isISOControl(cp)) sb.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return sb.toString().trim()
    }

    @JvmStatic
    fun isValidName(raw: String): Boolean {
        val n = sanitize(raw)
        return n.isNotEmpty() && n.codePointCount(0, n.length) <= MAX_CODE_POINTS
    }

    /** Servers usually cap names at 16 chars, so emoji names are meant for offline / singleplayer / LAN. */
    private const val MAX_CODE_POINTS = 32

    /** Keeps the name as typed for a Special Account; otherwise returns [fallback]'s result. */
    @JvmStatic
    fun normalizeName(context: Context, raw: String, fallback: (String) -> String): String =
        if (isEnabled(context)) sanitize(raw) else fallback(raw)

    fun showToggle(activity: Activity) {
        val prefs = activity.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        val on = prefs.getBoolean(KEY, false)
        AlertDialog.Builder(activity)
            .setTitle("Special Account")
            .setMessage("الاسم بيتحفظ زي ما هو (مسافات / رموز / إيموجي) من غير _.\nالحالة: ${if (on) "شغال" else "مقفول"}")
            .setPositiveButton(if (on) "قفل" else "تشغيل") { _, _ ->
                if (!XeroxAdmin.hasAccess(XeroxAdmin.Feature.SPECIAL_ACCOUNT)) return@setPositiveButton
                prefs.edit().putBoolean(KEY, !on).apply()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
