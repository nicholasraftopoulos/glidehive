package com.glidehive.keyboard

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

data class GlideHiveTheme(
    val id: String,
    val label: String,
    val isDark: Boolean,
    val keyboardBg: Int,
    val barBg: Int,
    val chipBg: Int,
    val chipText: Int,
    val chipAccentBg: Int,
    val chipAccentText: Int,
    val keyFillUniform: Int,
    val keyFillTier0: Int,
    val keyFillTier1: Int,
    val keyFillTier2: Int,
    val keyFillTier3: Int,
    val keyActiveFill: Int,
    val keyActiveHeartFill: Int,
    val strokeUniform: Int,
    val strokeTier0: Int,
    val strokeTier1: Int,
    val strokeTier2: Int,
    val strokeTier3: Int,
    val activeStroke: Int,
    val mainText: Int,
    val heartText: Int,
    val altDigit: Int,
    val altSymbol: Int,
    val trailGlow: Int,
    val trailCore: Int,
    val guideGlow: Int,
    val popupBg: Int,
    val popupText: Int,
    val popupSubText: Int,
    val utilKeyBg: Int,
    val utilKeyText: Int,
    val accentKeyBg: Int,
    val accentKeyText: Int
)

object GlideHiveThemes {
    val midnight = GlideHiveTheme(
        id = "midnight",
        label = "Midnight Amber",
        isDark = true,
        keyboardBg = Color.parseColor("#0B111A"),
        barBg = Color.parseColor("#111926"),
        chipBg = Color.parseColor("#1A2638"),
        chipText = Color.parseColor("#F1F5F9"),
        chipAccentBg = Color.parseColor("#2E2616"),
        chipAccentText = Color.parseColor("#FDE68A"),
        keyFillUniform = Color.parseColor("#16202E"),
        keyFillTier0 = Color.parseColor("#2A2216"),
        keyFillTier1 = Color.parseColor("#182638"),
        keyFillTier2 = Color.parseColor("#141E2C"),
        keyFillTier3 = Color.parseColor("#101824"),
        keyActiveFill = Color.parseColor("#264362"),
        keyActiveHeartFill = Color.parseColor("#4A381D"),
        strokeUniform = Color.argb(65, 148, 163, 184),
        strokeTier0 = Color.argb(215, 245, 158, 11),
        strokeTier1 = Color.argb(125, 56, 189, 248),
        strokeTier2 = Color.argb(70, 148, 163, 184),
        strokeTier3 = Color.argb(45, 148, 163, 184),
        activeStroke = Color.parseColor("#38BDF8"),
        mainText = Color.parseColor("#F8FAFC"),
        heartText = Color.parseColor("#FDE68A"),
        altDigit = Color.parseColor("#38BDF8"),
        altSymbol = Color.parseColor("#F59E0B"),
        trailGlow = Color.parseColor("#38BDF8"),
        trailCore = Color.parseColor("#7DD3FC"),
        guideGlow = Color.parseColor("#FBBF24"),
        popupBg = Color.parseColor("#1E293B"),
        popupText = Color.parseColor("#FFFFFF"),
        popupSubText = Color.parseColor("#94A3B8"),
        utilKeyBg = Color.parseColor("#1A2535"),
        utilKeyText = Color.parseColor("#E2E8F0"),
        accentKeyBg = Color.parseColor("#F59E0B"),
        accentKeyText = Color.parseColor("#0B111A")
    )

    val obsidian = GlideHiveTheme(
        id = "obsidian",
        label = "Obsidian Emerald",
        isDark = true,
        keyboardBg = Color.parseColor("#06080A"),
        barBg = Color.parseColor("#0C1014"),
        chipBg = Color.parseColor("#141C22"),
        chipText = Color.parseColor("#ECFDF5"),
        chipAccentBg = Color.parseColor("#0D2B22"),
        chipAccentText = Color.parseColor("#6EE7B7"),
        keyFillUniform = Color.parseColor("#12171C"),
        keyFillTier0 = Color.parseColor("#0F2A22"),
        keyFillTier1 = Color.parseColor("#132026"),
        keyFillTier2 = Color.parseColor("#10171D"),
        keyFillTier3 = Color.parseColor("#0C1217"),
        keyActiveFill = Color.parseColor("#14533D"),
        keyActiveHeartFill = Color.parseColor("#1B6B4F"),
        strokeUniform = Color.argb(60, 148, 163, 184),
        strokeTier0 = Color.argb(215, 16, 185, 129),
        strokeTier1 = Color.argb(120, 52, 211, 153),
        strokeTier2 = Color.argb(65, 148, 163, 184),
        strokeTier3 = Color.argb(42, 148, 163, 184),
        activeStroke = Color.parseColor("#34D399"),
        mainText = Color.parseColor("#F8FAFC"),
        heartText = Color.parseColor("#6EE7B7"),
        altDigit = Color.parseColor("#34D399"),
        altSymbol = Color.parseColor("#FBBF24"),
        trailGlow = Color.parseColor("#10B981"),
        trailCore = Color.parseColor("#6EE7B7"),
        guideGlow = Color.parseColor("#34D399"),
        popupBg = Color.parseColor("#111A20"),
        popupText = Color.parseColor("#FFFFFF"),
        popupSubText = Color.parseColor("#94A3B8"),
        utilKeyBg = Color.parseColor("#141C22"),
        utilKeyText = Color.parseColor("#E2E8F0"),
        accentKeyBg = Color.parseColor("#10B981"),
        accentKeyText = Color.parseColor("#04150E")
    )

    val ocean = GlideHiveTheme(
        id = "ocean",
        label = "Deep Ocean",
        isDark = true,
        keyboardBg = Color.parseColor("#081321"),
        barBg = Color.parseColor("#0E1D31"),
        chipBg = Color.parseColor("#162B47"),
        chipText = Color.parseColor("#E0F2FE"),
        chipAccentBg = Color.parseColor("#103A5C"),
        chipAccentText = Color.parseColor("#7DD3FC"),
        keyFillUniform = Color.parseColor("#13253D"),
        keyFillTier0 = Color.parseColor("#16395E"),
        keyFillTier1 = Color.parseColor("#132B49"),
        keyFillTier2 = Color.parseColor("#10223A"),
        keyFillTier3 = Color.parseColor("#0C1A2D"),
        keyActiveFill = Color.parseColor("#1D4E89"),
        keyActiveHeartFill = Color.parseColor("#0284C7"),
        strokeUniform = Color.argb(70, 125, 211, 252),
        strokeTier0 = Color.argb(220, 56, 189, 248),
        strokeTier1 = Color.argb(125, 96, 165, 250),
        strokeTier2 = Color.argb(70, 125, 211, 252),
        strokeTier3 = Color.argb(45, 125, 211, 252),
        activeStroke = Color.parseColor("#7DD3FC"),
        mainText = Color.parseColor("#F0F9FF"),
        heartText = Color.parseColor("#7DD3FC"),
        altDigit = Color.parseColor("#38BDF8"),
        altSymbol = Color.parseColor("#FCD34D"),
        trailGlow = Color.parseColor("#0EA5E9"),
        trailCore = Color.parseColor("#BAE6FD"),
        guideGlow = Color.parseColor("#38BDF8"),
        popupBg = Color.parseColor("#102A43"),
        popupText = Color.parseColor("#FFFFFF"),
        popupSubText = Color.parseColor("#93C5FD"),
        utilKeyBg = Color.parseColor("#142942"),
        utilKeyText = Color.parseColor("#E0F2FE"),
        accentKeyBg = Color.parseColor("#0EA5E9"),
        accentKeyText = Color.parseColor("#081321")
    )

    val paper = GlideHiveTheme(
        id = "paper",
        label = "Crisp Paper",
        isDark = false,
        keyboardBg = Color.parseColor("#E8EEF5"),
        barBg = Color.parseColor("#DCE4EE"),
        chipBg = Color.parseColor("#FFFFFF"),
        chipText = Color.parseColor("#0F172A"),
        chipAccentBg = Color.parseColor("#FEF3C7"),
        chipAccentText = Color.parseColor("#92400E"),
        keyFillUniform = Color.parseColor("#FFFFFF"),
        keyFillTier0 = Color.parseColor("#FFFBEB"),
        keyFillTier1 = Color.parseColor("#F8FAFC"),
        keyFillTier2 = Color.parseColor("#FFFFFF"),
        keyFillTier3 = Color.parseColor("#F1F5F9"),
        keyActiveFill = Color.parseColor("#DBEAFE"),
        keyActiveHeartFill = Color.parseColor("#FDE68A"),
        strokeUniform = Color.argb(110, 100, 116, 139),
        strokeTier0 = Color.argb(230, 217, 119, 6),
        strokeTier1 = Color.argb(150, 2, 132, 199),
        strokeTier2 = Color.argb(105, 100, 116, 139),
        strokeTier3 = Color.argb(80, 100, 116, 139),
        activeStroke = Color.parseColor("#0284C7"),
        mainText = Color.parseColor("#0F172A"),
        heartText = Color.parseColor("#92400E"),
        altDigit = Color.parseColor("#0369A1"),
        altSymbol = Color.parseColor("#B45309"),
        trailGlow = Color.parseColor("#0284C7"),
        trailCore = Color.parseColor("#0369A1"),
        guideGlow = Color.parseColor("#D97706"),
        popupBg = Color.parseColor("#FFFFFF"),
        popupText = Color.parseColor("#0F172A"),
        popupSubText = Color.parseColor("#475569"),
        utilKeyBg = Color.parseColor("#CBD5E1"),
        utilKeyText = Color.parseColor("#0F172A"),
        accentKeyBg = Color.parseColor("#0284C7"),
        accentKeyText = Color.parseColor("#FFFFFF")
    )

    val sand = GlideHiveTheme(
        id = "sand",
        label = "Warm Sand",
        isDark = false,
        keyboardBg = Color.parseColor("#EFE9DF"),
        barBg = Color.parseColor("#E5DDD0"),
        chipBg = Color.parseColor("#FAF7F2"),
        chipText = Color.parseColor("#292524"),
        chipAccentBg = Color.parseColor("#FDE6C4"),
        chipAccentText = Color.parseColor("#9A3412"),
        keyFillUniform = Color.parseColor("#FAF7F2"),
        keyFillTier0 = Color.parseColor("#FFF3E0"),
        keyFillTier1 = Color.parseColor("#FCF9F4"),
        keyFillTier2 = Color.parseColor("#F7F2EA"),
        keyFillTier3 = Color.parseColor("#EFE8DC"),
        keyActiveFill = Color.parseColor("#FED7AA"),
        keyActiveHeartFill = Color.parseColor("#FDBA74"),
        strokeUniform = Color.argb(115, 120, 113, 108),
        strokeTier0 = Color.argb(230, 194, 65, 12),
        strokeTier1 = Color.argb(145, 180, 83, 9),
        strokeTier2 = Color.argb(105, 120, 113, 108),
        strokeTier3 = Color.argb(80, 120, 113, 108),
        activeStroke = Color.parseColor("#C2410C"),
        mainText = Color.parseColor("#1C1917"),
        heartText = Color.parseColor("#9A3412"),
        altDigit = Color.parseColor("#0F766E"),
        altSymbol = Color.parseColor("#C2410C"),
        trailGlow = Color.parseColor("#EA580C"),
        trailCore = Color.parseColor("#C2410C"),
        guideGlow = Color.parseColor("#EA580C"),
        popupBg = Color.parseColor("#FFFDF9"),
        popupText = Color.parseColor("#1C1917"),
        popupSubText = Color.parseColor("#57534E"),
        utilKeyBg = Color.parseColor("#DDD4C6"),
        utilKeyText = Color.parseColor("#1C1917"),
        accentKeyBg = Color.parseColor("#C2410C"),
        accentKeyText = Color.parseColor("#FFFFFF")
    )

    val mint = GlideHiveTheme(
        id = "mint",
        label = "Daylight Mint",
        isDark = false,
        keyboardBg = Color.parseColor("#E3F0EC"),
        barBg = Color.parseColor("#D5E7E1"),
        chipBg = Color.parseColor("#F7FCFA"),
        chipText = Color.parseColor("#0F2922"),
        chipAccentBg = Color.parseColor("#CCFBF1"),
        chipAccentText = Color.parseColor("#115E59"),
        keyFillUniform = Color.parseColor("#F7FCFA"),
        keyFillTier0 = Color.parseColor("#CCFBF1"),
        keyFillTier1 = Color.parseColor("#F0FDFA"),
        keyFillTier2 = Color.parseColor("#F7FCFA"),
        keyFillTier3 = Color.parseColor("#EBF5F2"),
        keyActiveFill = Color.parseColor("#99F6E4"),
        keyActiveHeartFill = Color.parseColor("#5EEAD4"),
        strokeUniform = Color.argb(110, 71, 85, 105),
        strokeTier0 = Color.argb(230, 13, 148, 136),
        strokeTier1 = Color.argb(150, 15, 118, 110),
        strokeTier2 = Color.argb(100, 71, 85, 105),
        strokeTier3 = Color.argb(75, 71, 85, 105),
        activeStroke = Color.parseColor("#0F766E"),
        mainText = Color.parseColor("#0F2922"),
        heartText = Color.parseColor("#115E59"),
        altDigit = Color.parseColor("#0F766E"),
        altSymbol = Color.parseColor("#B45309"),
        trailGlow = Color.parseColor("#14B8A6"),
        trailCore = Color.parseColor("#0F766E"),
        guideGlow = Color.parseColor("#0D9488"),
        popupBg = Color.parseColor("#FFFFFF"),
        popupText = Color.parseColor("#0F2922"),
        popupSubText = Color.parseColor("#475569"),
        utilKeyBg = Color.parseColor("#C3DDD5"),
        utilKeyText = Color.parseColor("#0F2922"),
        accentKeyBg = Color.parseColor("#0F766E"),
        accentKeyText = Color.parseColor("#FFFFFF")
    )

    val all: List<GlideHiveTheme> = listOf(midnight, obsidian, ocean, paper, sand, mint)

    fun byId(id: String?): GlideHiveTheme = all.firstOrNull { it.id == id } ?: midnight
}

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

    // --- GlideHive v2 Preferences ---
    var themeId: String
        get() = sp.getString("theme_id", DEFAULT_THEME_ID) ?: DEFAULT_THEME_ID
        set(value) = sp.edit().putString("theme_id", value).apply()

    var glideGuide: Boolean
        get() = sp.getBoolean("glide_guide", DEFAULT_GLIDE_GUIDE)
        set(value) = sp.edit().putBoolean("glide_guide", value).apply()

    var onDeviceLearning: Boolean
        get() = sp.getBoolean("on_device_learning", DEFAULT_ON_DEVICE_LEARNING)
        set(value) = sp.edit().putBoolean("on_device_learning", value).apply()

    var autoCapI: Boolean
        get() = sp.getBoolean("auto_cap_i", DEFAULT_AUTO_CAP_I)
        set(value) = sp.edit().putBoolean("auto_cap_i", value).apply()

    var smartPeriod: Boolean
        get() = sp.getBoolean("smart_period", DEFAULT_SMART_PERIOD)
        set(value) = sp.edit().putBoolean("smart_period", value).apply()

    var showSubLabels: Boolean
        get() = sp.getBoolean("show_sub_labels", DEFAULT_SHOW_SUB_LABELS)
        set(value) = sp.edit().putBoolean("show_sub_labels", value).apply()

    // Local privacy-safe aggregate counters (never contain words or text)
    val wordsTypedCount: Int
        get() = sp.getInt("stat_words_typed", 0)

    val glidesCompletedCount: Int
        get() = sp.getInt("stat_glides_completed", 0)

    val phraseTapsCount: Int
        get() = sp.getInt("stat_phrase_taps", 0)

    fun incrementWordsTyped() {
        sp.edit().putInt("stat_words_typed", wordsTypedCount + 1).apply()
    }

    fun incrementGlides() {
        sp.edit().putInt("stat_glides_completed", glidesCompletedCount + 1).apply()
    }

    fun incrementPhraseTaps() {
        sp.edit().putInt("stat_phrase_taps", phraseTapsCount + 1).apply()
    }

    fun resetStats() {
        sp.edit()
            .putInt("stat_words_typed", 0)
            .putInt("stat_glides_completed", 0)
            .putInt("stat_phrase_taps", 0)
            .apply()
    }

    fun getTheme(): GlideHiveTheme = GlideHiveThemes.byId(themeId)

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
            .putString("theme_id", DEFAULT_THEME_ID)
            .putBoolean("glide_guide", DEFAULT_GLIDE_GUIDE)
            .putBoolean("on_device_learning", DEFAULT_ON_DEVICE_LEARNING)
            .putBoolean("auto_cap_i", DEFAULT_AUTO_CAP_I)
            .putBoolean("smart_period", DEFAULT_SMART_PERIOD)
            .putBoolean("show_sub_labels", DEFAULT_SHOW_SUB_LABELS)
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

        const val DEFAULT_THEME_ID = "midnight"
        const val DEFAULT_GLIDE_GUIDE = true
        const val DEFAULT_ON_DEVICE_LEARNING = true
        const val DEFAULT_AUTO_CAP_I = true
        const val DEFAULT_SMART_PERIOD = true
        const val DEFAULT_SHOW_SUB_LABELS = true
    }
}
