package com.jeff.assistant

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.provider.Settings

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

object JeffPrefs {
    private const val PREFS_NAME = "jeff_vision_prefs"
    private const val KEY_PREFIX = "allow_"
    private const val KEY_VOICE = "voice_name_v2"
    private const val KEY_SCREEN_LOCK = "screen_privacy_lock_v1"
    private const val KEY_BG_WAKE = "bg_wake_enabled_v2"

    fun isScreenPrivacyLocked(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SCREEN_LOCK, true)
    }

    fun setScreenPrivacyLocked(context: Context, locked: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SCREEN_LOCK, locked)
            .apply()
        context.sendBroadcast(
            Intent(JeffOverlayService.ACTION_CONTEXT_REFRESH).setPackage(context.packageName)
        )
    }

    fun isBackgroundWakeEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_BG_WAKE, true)
    }

    fun setBackgroundWakeEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BG_WAKE, enabled)
            .apply()
    }

    fun getVoiceName(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_VOICE, "Algieba") ?: "Algieba"
    }

    fun setVoiceName(context: Context, voice: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VOICE, voice)
            .apply()
    }

    fun isAppAllowed(context: Context, packageName: String?): Boolean {
        if (isScreenPrivacyLocked(context)) return false
        if (packageName.isNullOrBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_PREFIX + packageName, false)
    }

    fun setAppAllowed(context: Context, packageName: String?, allowed: Boolean) {
        if (packageName.isNullOrBlank()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PREFIX + packageName, allowed)
            .apply()
        context.sendBroadcast(
            Intent(JeffOverlayService.ACTION_CONTEXT_REFRESH).setPackage(context.packageName)
        )
    }

    fun setAllAppsAllowed(context: Context, packages: List<String>, allowed: Boolean) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        for (pkg in packages) {
            if (pkg.isNotBlank()) {
                editor.putBoolean(KEY_PREFIX + pkg, allowed)
            }
        }
        editor.apply()
        context.sendBroadcast(
            Intent(JeffOverlayService.ACTION_CONTEXT_REFRESH).setPackage(context.packageName)
        )
    }

    fun getAppLabel(context: Context, packageName: String?): String {
        if (packageName.isNullOrBlank()) return "מסך הבית"
        return try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    fun getInstalledApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        @Suppress("DEPRECATION")
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        val seen = HashSet<String>()
        val result = ArrayList<InstalledAppInfo>()

        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val label = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
            val icon = try {
                ri.loadIcon(pm)
            } catch (_: Exception) {
                pm.defaultActivityIcon
            }
            result.add(InstalledAppInfo(pkg, label, icon))
        }

        result.sortBy { it.label.lowercase() }
        return result
    }

    private val appAliases: Map<String, List<String>> = mapOf(
        "וואטסאפ" to listOf("whatsapp", "וואטסאפ"),
        "ווטסאפ" to listOf("whatsapp", "וואטסאפ"),
        "וטסאפ" to listOf("whatsapp", "וואטסאפ"),
        "whatsapp" to listOf("whatsapp", "וואטסאפ"),
        "יוטיוב" to listOf("youtube", "יוטיוב"),
        "youtube" to listOf("youtube", "יוטיוב"),
        "כרום" to listOf("chrome", "כרום"),
        "דפדפן" to listOf("chrome", "samsung internet", "browser", "דפדפן"),
        "chrome" to listOf("chrome", "כרום"),
        "הגדרות" to listOf("settings", "הגדרות"),
        "settings" to listOf("settings", "הגדרות"),
        "מצלמה" to listOf("camera", "מצלמה"),
        "camera" to listOf("camera", "מצלמה"),
        "אינסטגרם" to listOf("instagram", "אינסטגרם"),
        "instagram" to listOf("instagram", "אינסטגרם"),
        "פייסבוק" to listOf("facebook", "פייסבוק"),
        "facebook" to listOf("facebook", "פייסבוק"),
        "טיקטוק" to listOf("tiktok", "טיקטוק"),
        "tiktok" to listOf("tiktok", "טיקטוק"),
        "טלגרם" to listOf("telegram", "טלגרם"),
        "telegram" to listOf("telegram", "טלגרם"),
        "וייז" to listOf("waze", "וייז"),
        "וויז" to listOf("waze", "וייז"),
        "waze" to listOf("waze", "וייז"),
        "מפות" to listOf("maps", "מפות"),
        "maps" to listOf("maps", "מפות"),
        "ג'ימייל" to listOf("gmail", "ג'ימייל"),
        "גמייל" to listOf("gmail", "ג'ימייל"),
        "מייל" to listOf("gmail", "email", "mail", "דוא\"ל"),
        "gmail" to listOf("gmail", "ג'ימייל"),
        "הודעות" to listOf("messages", "messaging", "הודעות"),
        "סמס" to listOf("messages", "messaging", "הודעות"),
        "messages" to listOf("messages", "הודעות"),
        "טלפון" to listOf("phone", "dialer", "טלפון", "חייגן"),
        "שיחות" to listOf("phone", "dialer", "טלפון"),
        "חייגן" to listOf("phone", "dialer", "טלפון"),
        "אנשי קשר" to listOf("contacts", "אנשי קשר"),
        "גלריה" to listOf("gallery", "photos", "גלריה", "תמונות"),
        "תמונות" to listOf("photos", "gallery", "תמונות", "גלריה"),
        "שעון" to listOf("clock", "שעון"),
        "מחשבון" to listOf("calculator", "מחשבון"),
        "יומן" to listOf("calendar", "יומן", "לוח שנה"),
        "לוח שנה" to listOf("calendar", "לוח שנה", "יומן"),
        "ספוטיפיי" to listOf("spotify", "ספוטיפיי"),
        "spotify" to listOf("spotify", "ספוטיפיי"),
        "חנות" to listOf("play store", "vending", "חנות play"),
        "גוגל פליי" to listOf("play store", "vending", "חנות play"),
        "פתקים" to listOf("notes", "keep", "פתקים"),
        "קבצים" to listOf("files", "myfiles", "קבצים")
    )

    fun goHome(context: Context): Boolean {
        val acc = JeffAccessibilityService.instance
        if (acc != null && acc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)) {
            return true
        }
        return try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(homeIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun findAndLaunchApp(context: Context, rawQuery: String): Boolean {
        val cleaned = rawQuery.trim()
            .lowercase()
            .removePrefix("את ")
            .removePrefix("אפליקציית ")
            .removePrefix("אפליקציה ")
            .removePrefix("ל")
            .trim()
        if (cleaned.isEmpty()) return false

        if (cleaned == "בית" || cleaned == "הבית" || cleaned == "מסך הבית" || cleaned == "home" || cleaned.contains("מסך הבית")) {
            return goHome(context)
        }

        val candidates = LinkedHashSet<String>()
        candidates.add(cleaned)
        if (cleaned.startsWith("ה") && cleaned.length > 2) {
            candidates.add(cleaned.substring(1))
        }
        for ((alias, targets) in appAliases) {
            if (cleaned == alias || cleaned.contains(alias)) {
                candidates.addAll(targets)
            }
        }

        val apps = getInstalledApps(context)
        val matched = apps.firstOrNull { app ->
            val lbl = app.label.lowercase()
            candidates.any { c -> lbl == c }
        } ?: apps.firstOrNull { app ->
            val lbl = app.label.lowercase()
            val pkg = app.packageName.lowercase()
            candidates.any { c -> lbl.contains(c) || pkg.contains(c) }
        }

        if (matched != null) {
            val launch = context.packageManager.getLaunchIntentForPackage(matched.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                context.startActivity(launch)
                return true
            }
        }

        if (candidates.any { it == "settings" || it == "הגדרות" }) {
            val settingsIntent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return true
        }

        return false
    }
}
