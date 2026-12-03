package com.glidehive.keyboard

import android.content.Context
import android.content.SharedPreferences

class GlideHivePrefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("glidehive_prefs", Context.MODE_PRIVATE)

    var hand: String
        get() = sp.getString("hand", DEFAULT_HAND) ?: DEFAULT_HAND
        set(value) = sp.edit().putString("hand", value).apply()

    var heightScale: Int
        get() = sp.getInt("height_scale", DEFAULT_HEIGHT_SCALE)
        set(value) = sp.edit().putInt("height_scale", value.coerceIn(85, 130)).apply()

    var oneHandWidth: Int
        get() = sp.getInt("one_hand_width", DEFAULT_ONE_HAND_WIDTH)
        set(value) = sp.edit().putInt("one_hand_width", value.coerceIn(76, 95)).apply()

    var bottomLiftDp: Int
        get() = sp.getInt("bottom_lift_dp", DEFAULT_BOTTOM_LIFT_DP)
        set(value) = sp.edit().putInt("bottom_lift_dp", value.coerceIn(0, 48)).apply()

    var holdMs: Int
        get() = sp.getInt("hold_ms", DEFAULT_HOLD_MS)
        set(value) = sp.edit().putInt("hold_ms", value.coerceIn(150, 380)).apply()

    var heartGlow: Boolean
        get() = sp.getBoolean("heart_glow", DEFAULT_HEART_GLOW)
        set(value) = sp.edit().putBoolean("heart_glow", value).apply()

    var haptics: Boolean
        get() = sp.getBoolean("haptics", DEFAULT_HAPTICS)
        set(value) = sp.edit().putBoolean("haptics", value).apply()

    var autoReturnSym: Boolean
        get() = sp.getBoolean("auto_return_sym", DEFAULT_AUTO_RETURN_SYM)
        set(value) = sp.edit().putBoolean("auto_return_sym", value).apply()

    var liveMidGlide: Boolean
        get() = sp.getBoolean("live_mid_glide", DEFAULT_LIVE_MID_GLIDE)
        set(value) = sp.edit().putBoolean("live_mid_glide", value).apply()

    fun getUserWords(): List<String> {
        val raw = sp.getStringSet("user_words", emptySet()) ?: emptySet()
        return raw.sortedBy { it.lowercase() }
    }

    fun addUserWord(word: String): Boolean {
        val clean = word.trim()
        if (clean.length < 2) return false
        val next = (sp.getStringSet("user_words", emptySet()) ?: emptySet()).toMutableSet()
        next.removeAll { it.equals(clean, ignoreCase = true) }
        next.add(clean)
        sp.edit().putStringSet("user_words", next).apply()
        return true
    }

    fun removeUserWord(word: String) {
        val next = (sp.getStringSet("user_words", emptySet()) ?: emptySet()).toMutableSet()
        next.removeAll { it.equals(word, ignoreCase = true) }
        sp.edit().putStringSet("user_words", next).apply()
    }

    fun resetTuningDefaults() {
        sp.edit()
            .putString("hand", DEFAULT_HAND)
            .putInt("height_scale", DEFAULT_HEIGHT_SCALE)
            .putInt("one_hand_width", DEFAULT_ONE_HAND_WIDTH)
            .putInt("bottom_lift_dp", DEFAULT_BOTTOM_LIFT_DP)
            .putInt("hold_ms", DEFAULT_HOLD_MS)
            .putBoolean("heart_glow", DEFAULT_HEART_GLOW)
            .putBoolean("haptics", DEFAULT_HAPTICS)
            .putBoolean("auto_return_sym", DEFAULT_AUTO_RETURN_SYM)
            .putBoolean("live_mid_glide", DEFAULT_LIVE_MID_GLIDE)
            .apply()
    }

    companion object {
        const val DEFAULT_HAND = "right"
        const val DEFAULT_HEIGHT_SCALE = 104
        const val DEFAULT_ONE_HAND_WIDTH = 88
        const val DEFAULT_BOTTOM_LIFT_DP = 14
        const val DEFAULT_HOLD_MS = 230
        const val DEFAULT_HEART_GLOW = true
        const val DEFAULT_HAPTICS = true
        const val DEFAULT_AUTO_RETURN_SYM = true
        const val DEFAULT_LIVE_MID_GLIDE = true
    }
}
