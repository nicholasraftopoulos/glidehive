package com.glidehive.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import kotlin.math.abs

class GlideHiveImeService : InputMethodService(), HexKeyboardView.Listener {

    private lateinit var prefs: GlideHivePrefs
    private lateinit var phraseEngine: PhraseEngine
    private val decoder = GlideDecoder()
    private val bgExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    // Root UI containers
    private lateinit var rootLayout: LinearLayout
    private lateinit var suggestBar: LinearLayout
    private lateinit var kbdShell: LinearLayout
    private lateinit var sideGutter: LinearLayout
    private lateinit var kbdMain: LinearLayout
    private lateinit var hexView: HexKeyboardView
    private lateinit var symContainer: LinearLayout
    private lateinit var symTitleView: TextView
    private lateinit var symGridRow: LinearLayout
    private lateinit var emojiContainer: LinearLayout
    private lateinit var emojiTabsRow: LinearLayout
    private lateinit var emojiGridContainer: LinearLayout
    private lateinit var actionDock: LinearLayout

    // Key action views
    private lateinit var btnFlipGutter: TextView
    private lateinit var btnShiftGutter: TextView
    private lateinit var btnUndoGutter: TextView
    private lateinit var btnSwitchGutter: TextView
    private lateinit var btnShiftFull: TextView
    private lateinit var btnMode: TextView
    private lateinit var btnEmoji: TextView
    private lateinit var btnSpace: TextView
    private lateinit var btnDelete: LinearLayout
    private lateinit var delIconView: TextView
    private lateinit var delSubView: TextView
    private lateinit var btnEnter: TextView
    private lateinit var btnAutoReturn: TextView

    // Keyboard state
    private enum class ShiftState { AUTO, ONCE, LOCK, OFF }
    private var shiftState = ShiftState.AUTO
    private var inSymbolsMode = false
    private var inEmojiMode = false
    private var selectedEmojiCat = 0
    private var isPasswordField = false
    private var isUrlOrEmailField = false
    private var lastCommittedWord: String? = null
    private var lastCommittedHadTrailingSpace = false
    private var lastUndoEntry: UndoEntry? = null
    private var lastSpaceTapMs = 0L

    private sealed class UndoEntry {
        data class Inserted(val charCount: Int) : UndoEntry()
        data class Deleted(val text: String) : UndoEntry()
    }

    override fun onCreate() {
        super.onCreate()
        prefs = GlideHivePrefs(this)
        phraseEngine = PhraseEngine(applicationContext)
        bgExecutor.execute {
            decoder.loadDictionary(applicationContext, prefs.getUserWords())
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bgExecutor.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
    }

    override fun onCreateInputView(): View {
        buildKeyboardUi()
        applyPrefsToUi()
        return rootLayout
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!::rootLayout.isInitialized) return

        // Reload Quick Phrases and learned data so MainActivity changes apply instantly
        phraseEngine = PhraseEngine(applicationContext)

        bgExecutor.execute {
            for (w in prefs.getUserWords()) {
                if (!decoder.isKnown(w)) decoder.addCustomWord(w)
            }
        }

        val inputType = info?.inputType ?: InputType.TYPE_CLASS_TEXT
        val cls = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        isPasswordField = cls == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        )

        isUrlOrEmailField = cls == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_URI ||
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
        )

        lastCommittedWord = null
        shiftState = ShiftState.AUTO

        val wantsNumbers = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
        setPanelMode(symbols = wantsNumbers, emoji = false)
        updateEnterLabel(info)
        applyPrefsToUi()
        renderNextWordSuggestions()
        syncShiftVisuals()
        updateGlideGuide()
    }

    // =========================================================================
    // UI CONSTRUCTION & THEMING HELPERS
    // =========================================================================
    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun roundedBg(fillColor: Int, strokeColor: Int? = null, radiusDp: Int = 12, strokePx: Int = 2): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fillColor)
            if (strokeColor != null) setStroke(strokePx, strokeColor)
        }
    }

    private fun currentTheme(): GlideHiveTheme = prefs.getTheme()

    @SuppressLint("ClickableViewAccessibility")
    private fun buildKeyboardUi() {
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // 1. Suggestion Strip (42dp)
        suggestBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(42)
            )
        }
        rootLayout.addView(suggestBar)

        // 2. Main Shell (Side Gutter + Keyboard Main)
        kbdShell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(2), dp(6), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        rootLayout.addView(kbdShell)

        // Side Utility Gutter (Flip Hand, Caps, Undo, Switch Keyboard)
        sideGutter = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.FILL_VERTICAL
        }

        btnFlipGutter = makeGutterButton("⇄\nHand") {
            prefs.hand = if (prefs.hand == "right") "left" else "right"
            buzz(10L)
            applyPrefsToUi()
            showTransientStatus(if (prefs.hand == "left") "Left-Thumb Dock" else "Right-Thumb Dock")
        }
        btnShiftGutter = makeGutterButton("⇧\nCaps") {
            cycleShift()
        }
        btnUndoGutter = makeGutterButton("↶\nUndo") {
            performUndo()
        }
        btnSwitchGutter = makeGutterButton("⌨\nKbd") {
            buzz(10L)
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }

        listOf(btnFlipGutter, btnShiftGutter, btnUndoGutter, btnSwitchGutter).forEachIndexed { idx, v ->
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            if (idx > 0) lp.topMargin = dp(5)
            sideGutter.addView(v, lp)
        }

        // Keyboard Main Column (Hex View + Symbols View + Emoji View + Bottom Dock)
        kbdMain = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        hexView = HexKeyboardView(this).apply {
            listener = this@GlideHiveImeService
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        kbdMain.addView(hexView)

        symContainer = buildSymbolsContainer()
        symContainer.visibility = View.GONE
        kbdMain.addView(symContainer)

        emojiContainer = buildEmojiContainer()
        emojiContainer.visibility = View.GONE
        kbdMain.addView(emojiContainer)

        actionDock = buildActionDock()
        val dockLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)).apply {
            topMargin = dp(6)
        }
        kbdMain.addView(actionDock, dockLp)
    }

    private fun makeGutterButton(label: String, onTap: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setOnClickListener { onTap() }
        }
    }

    private fun buildSymbolsContainer(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(4))
        }
        symTitleView = TextView(this).apply {
            text = "Numbers & symbols — 1 screen"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnAutoReturn = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener {
                prefs.autoReturnSym = !prefs.autoReturnSym
                buzz(8L)
                updateAutoReturnBadge()
            }
        }
        header.addView(symTitleView)
        header.addView(btnAutoReturn)
        container.addView(header)

        symGridRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(symGridRow)
        return container
    }

    private fun rebuildSymbolsGrid(isLeftHand: Boolean) {
        val t = currentTheme()
        symGridRow.removeAllViews()
        symTitleView.setTextColor(t.popupSubText)

        val symCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val rows = listOf(
            Triple(listOf(".", ",", "?", "!", "'", "\""), t.altDigit, t.mainText),
            Triple(listOf("(", ")", "[", "]", "{", "}"), t.activeStroke, t.mainText),
            Triple(listOf("$", "%", "+", "-", "*", "_"), t.altSymbol, t.mainText),
            Triple(listOf("@", "#", "&", "/", ":", ";"), t.strokeTier0, t.mainText),
            Triple(listOf("<", ">", "\\", "|", "~", "^"), t.strokeUniform, t.mainText)
        )
        rows.forEachIndexed { rIdx, (chars, strokeColor, textColor) ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            chars.forEachIndexed { cIdx, ch ->
                val btn = TextView(this).apply {
                    text = ch
                    setTextColor(textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    background = roundedBg(t.keyFillUniform, strokeColor, 9, 2)
                    setOnClickListener { onSymbolButtonPressed(ch, isDigit = false) }
                }
                val lp = LinearLayout.LayoutParams(0, dp(38), 1f)
                if (cIdx > 0) lp.leftMargin = dp(4)
                rowLayout.addView(btn, lp)
            }
            val rLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (rIdx > 0) rLp.topMargin = dp(4)
            symCol.addView(rowLayout, rLp)
        }

        val numCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(t.barBg, t.strokeTier1, 12, 2)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val numRows = listOf(
            listOf("7", "8", "9"),
            listOf("4", "5", "6"),
            listOf("1", "2", "3"),
            listOf("0", ".", "=")
        )
        numRows.forEachIndexed { rIdx, digits ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            digits.forEachIndexed { cIdx, d ->
                val btn = TextView(this).apply {
                    text = d
                    setTextColor(t.mainText)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    background = if (d == "0") {
                        roundedBg(t.chipAccentBg, t.activeStroke, 8, 2)
                    } else {
                        roundedBg(t.keyFillTier1, t.strokeUniform, 8, 2)
                    }
                    setOnClickListener { onSymbolButtonPressed(d, isDigit = (d[0].isDigit() || d == ".")) }
                }
                val lp = LinearLayout.LayoutParams(0, dp(47), 1f)
                if (cIdx > 0) lp.leftMargin = dp(4)
                rowLayout.addView(btn, lp)
            }
            val rLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (rIdx > 0) rLp.topMargin = dp(4)
            numCol.addView(rowLayout, rLp)
        }

        val symLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.38f)
        val numLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f)

        if (isLeftHand) {
            numLp.rightMargin = dp(6)
            symGridRow.addView(numCol, numLp)
            symGridRow.addView(symCol, symLp)
        } else {
            symLp.rightMargin = dp(6)
            symGridRow.addView(symCol, symLp)
            symGridRow.addView(numCol, numLp)
        }
    }

    // =========================================================================
    // OFFLINE NATIVE EMOJI DRAWER (ZERO DEPENDENCIES, THEME-MATCHED)
    // =========================================================================
    private fun buildEmojiContainer(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(218)
            )
        }

        val tabScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36))
        }
        emojiTabsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tabScroll.addView(emojiTabsRow)
        container.addView(tabScroll)

        val gridScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dp(4)
            }
        }
        emojiGridContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        gridScroll.addView(emojiGridContainer)
        container.addView(gridScroll)

        return container
    }

    private fun renderEmojiDrawer() {
        val t = currentTheme()
        emojiTabsRow.removeAllViews()
        EMOJI_CATEGORIES.forEachIndexed { idx, (label, _) ->
            val selected = idx == selectedEmojiCat
            val tab = TextView(this).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (selected) t.chipAccentText else t.popupSubText)
                background = if (selected) roundedBg(t.chipAccentBg, t.activeStroke, 10, 2) else roundedBg(t.utilKeyBg, null, 10, 0)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setOnClickListener {
                    selectedEmojiCat = idx
                    buzz(6L)
                    renderEmojiDrawer()
                }
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (idx > 0) lp.leftMargin = dp(6)
            emojiTabsRow.addView(tab, lp)
        }

        emojiGridContainer.removeAllViews()
        val emojis = EMOJI_CATEGORIES[selectedEmojiCat].second
        val cols = 7
        var i = 0
        while (i < emojis.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            for (c in 0 until cols) {
                val idx = i + c
                val btn = TextView(this).apply {
                    text = if (idx < emojis.size) emojis[idx] else ""
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                    gravity = Gravity.CENTER
                    if (idx < emojis.size) {
                        val em = emojis[idx]
                        setOnClickListener {
                            currentInputConnection?.commitText(em, 1)
                            lastCommittedWord = null
                            lastUndoEntry = UndoEntry.Inserted(em.length)
                            buzz(7L)
                        }
                    }
                }
                row.addView(btn, LinearLayout.LayoutParams(0, dp(42), 1f))
            }
            emojiGridContainer.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            i += cols
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildActionDock(): LinearLayout {
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        btnMode = TextView(this).apply {
            text = "123#"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setOnClickListener {
                buzz(8L)
                setPanelMode(symbols = !inSymbolsMode, emoji = false)
            }
            setOnLongClickListener {
                buzz(12L)
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showInputMethodPicker()
                true
            }
        }

        btnEmoji = TextView(this).apply {
            text = "😊"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            gravity = Gravity.CENTER
            setOnClickListener {
                buzz(8L)
                setPanelMode(symbols = false, emoji = !inEmojiMode)
            }
        }

        btnShiftFull = TextView(this).apply {
            text = "⇧"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setOnClickListener { cycleShift() }
        }

        btnSpace = TextView(this).apply {
            text = "Space  ◄ slide ►"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        attachSpaceTouchHandler(btnSpace)

        delIconView = TextView(this).apply {
            text = "⌫"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        delSubView = TextView(this).apply {
            text = "←word · ⌦→"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        btnDelete = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(delIconView)
            addView(delSubView)
        }
        attachDeleteTouchHandler(btnDelete)

        btnEnter = TextView(this).apply {
            text = "↵"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setOnClickListener {
                buzz(10L)
                handleEnterKey()
            }
        }

        return dock
    }

    private fun layoutDockButtons(hand: String) {
        actionDock.removeAllViews()
        val isFull = hand == "full"
        val isLeft = hand == "left"

        val modeLp = LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT)
        val emojiLp = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT)
        val shiftLp = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT)
        val spaceLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        val delLp = LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.MATCH_PARENT)
        val enterLp = LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT)

        val ordered: List<Pair<View, LinearLayout.LayoutParams>> = when {
            isFull -> listOf(
                btnMode to modeLp,
                btnEmoji to emojiLp,
                btnShiftFull to shiftLp,
                btnSpace to spaceLp,
                btnDelete to delLp,
                btnEnter to enterLp
            )
            isLeft -> listOf(
                btnEnter to enterLp,
                btnDelete to delLp,
                btnSpace to spaceLp,
                btnEmoji to emojiLp,
                btnMode to modeLp
            )
            else -> listOf(
                btnMode to modeLp,
                btnEmoji to emojiLp,
                btnSpace to spaceLp,
                btnDelete to delLp,
                btnEnter to enterLp
            )
        }

        ordered.forEachIndexed { idx, (view, lp) ->
            if (idx > 0) lp.leftMargin = dp(4)
            actionDock.addView(view, lp)
        }
    }

    private fun applyPrefsToUi() {
        val t = currentTheme()
        @Suppress("DEPRECATION")
        window?.window?.navigationBarColor = t.keyboardBg

        rootLayout.setBackgroundColor(t.keyboardBg)
        rootLayout.setPadding(0, dp(2), 0, dp(prefs.bottomLiftDp))
        suggestBar.setBackgroundColor(t.barBg)

        hexView.applyConfig(prefs)
        updateAutoReturnBadge()

        // Apply theme to utility gutter & dock keys
        val gutterBg = roundedBg(t.utilKeyBg, t.strokeUniform, 12, 2)
        listOf(btnFlipGutter, btnUndoGutter, btnSwitchGutter).forEach {
            it.background = gutterBg.constantState?.newDrawable()?.mutate() ?: roundedBg(t.utilKeyBg, t.strokeUniform, 12, 2)
            it.setTextColor(t.utilKeyText)
        }

        btnMode.setTextColor(t.utilKeyText)
        btnMode.background = roundedBg(t.utilKeyBg, t.strokeUniform, 13, 2)

        btnEmoji.background = if (inEmojiMode) {
            roundedBg(t.chipAccentBg, t.activeStroke, 13, 2)
        } else {
            roundedBg(t.utilKeyBg, t.strokeUniform, 13, 2)
        }

        resetSpaceStyle()
        resetDeleteStyle()

        btnEnter.setTextColor(t.accentKeyText)
        btnEnter.background = roundedBg(t.accentKeyBg, t.activeStroke, 13, 2)

        val hand = prefs.hand
        kbdShell.removeAllViews()
        val mainWeight = prefs.oneHandWidth.toFloat()
        val gutterWeight = (100 - prefs.oneHandWidth).coerceAtLeast(10).toFloat()

        when (hand) {
            "full" -> {
                val mainLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                kbdShell.addView(kbdMain, mainLp)
            }
            "left" -> {
                val mainLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, mainWeight)
                val gutLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, gutterWeight).apply {
                    leftMargin = dp(5)
                }
                kbdShell.addView(kbdMain, mainLp)
                kbdShell.addView(sideGutter, gutLp)
            }
            else -> {
                val gutLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, gutterWeight).apply {
                    rightMargin = dp(5)
                }
                val mainLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, mainWeight)
                kbdShell.addView(sideGutter, gutLp)
                kbdShell.addView(kbdMain, mainLp)
            }
        }

        rebuildSymbolsGrid(isLeftHand = hand == "left")
        renderEmojiDrawer()
        layoutDockButtons(hand)
        syncShiftVisuals()
        updateGlideGuide()
    }

    private fun resetSpaceStyle() {
        val t = currentTheme()
        btnSpace.text = "Space  ◄ slide ►"
        btnSpace.setTextColor(t.popupSubText)
        btnSpace.background = roundedBg(t.utilKeyBg, t.strokeUniform, 13, 2)
    }

    private fun resetDeleteStyle() {
        val t = currentTheme()
        if (t.isDark) {
            btnDelete.background = roundedBg(Color.parseColor("#3B1624"), Color.parseColor("#F43F5E"), 13, 2)
            delIconView.setTextColor(Color.parseColor("#FFE4E6"))
            delSubView.setTextColor(Color.parseColor("#FDA4AF"))
        } else {
            btnDelete.background = roundedBg(Color.parseColor("#FFE4E6"), Color.parseColor("#E11D48"), 13, 2)
            delIconView.setTextColor(Color.parseColor("#9F1239"))
            delSubView.setTextColor(Color.parseColor("#BE123C"))
        }
    }

    private fun updateAutoReturnBadge() {
        val t = currentTheme()
        val on = prefs.autoReturnSym
        btnAutoReturn.text = if (on) "Snap to ABC: ON" else "Snap to ABC: OFF"
        btnAutoReturn.setTextColor(if (on) t.chipAccentText else t.popupSubText)
        btnAutoReturn.background = if (on) {
            roundedBg(t.chipAccentBg, t.activeStroke, 99, 2)
        } else {
            roundedBg(t.utilKeyBg, t.strokeUniform, 99, 2)
        }
    }

    private fun setPanelMode(symbols: Boolean, emoji: Boolean) {
        inSymbolsMode = symbols
        inEmojiMode = emoji
        hexView.visibility = if (!symbols && !emoji) View.VISIBLE else View.GONE
        symContainer.visibility = if (symbols) View.VISIBLE else View.GONE
        emojiContainer.visibility = if (emoji) View.VISIBLE else View.GONE
        btnMode.text = if (symbols || emoji) "ABC" else "123#"
        if (emoji) renderEmojiDrawer()
        val t = currentTheme()
        btnEmoji.background = if (emoji) {
            roundedBg(t.chipAccentBg, t.activeStroke, 13, 2)
        } else {
            roundedBg(t.utilKeyBg, t.strokeUniform, 13, 2)
        }
        updateGlideGuide()
    }

    // =========================================================================
    // SPACE CURSOR SLIDER & MULTI-GESTURE DELETE (⌫)
    // =========================================================================
    @SuppressLint("ClickableViewAccessibility")
    private fun attachSpaceTouchHandler(view: TextView) {
        var startX = 0f
        var lastStepX = 0f
        var sliding = false
        val slideThreshold = dp(14).toFloat()
        val stepPx = dp(16).toFloat()

        view.setOnTouchListener { _, event ->
            val t = currentTheme()
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    lastStepX = event.x
                    sliding = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!sliding && abs(event.x - startX) > slideThreshold) {
                        sliding = true
                        view.text = "◄ Sliding Cursor ►"
                        view.setTextColor(t.chipAccentText)
                        view.background = roundedBg(t.chipAccentBg, t.activeStroke, 13, 2)
                    }
                    if (sliding) {
                        val diff = event.x - lastStepX
                        if (abs(diff) >= stepPx) {
                            val steps = (diff / stepPx).toInt()
                            val keyCode = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
                            repeat(abs(steps)) { sendDownUpKeyEvents(keyCode) }
                            lastStepX += steps * stepPx
                            lastCommittedWord = null
                            buzz(4L)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    resetSpaceStyle()
                    if (!sliding && event.actionMasked == MotionEvent.ACTION_UP) {
                        handleSpaceTap()
                    }
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDeleteTouchHandler(view: LinearLayout) {
        var startX = 0f
        var swiped = false
        var repeated = false
        val swipeThreshold = dp(30).toFloat()

        val repeatRunnable = object : Runnable {
            override fun run() {
                deleteOneChar()
                buzz(4L)
                mainHandler.postDelayed(this, 85L)
            }
        }
        val holdRunnable = Runnable {
            if (!swiped) {
                repeated = true
                deleteOneChar()
                buzz(6L)
                mainHandler.postDelayed(repeatRunnable, 85L)
            }
        }

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    swiped = false
                    repeated = false
                    mainHandler.postDelayed(holdRunnable, 360L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - startX
                    if (abs(dx) > dp(12)) {
                        mainHandler.removeCallbacks(holdRunnable)
                        mainHandler.removeCallbacks(repeatRunnable)
                    }
                    if (!swiped && dx < -swipeThreshold) {
                        swiped = true
                        view.background = roundedBg(Color.parseColor("#9F1239"), Color.parseColor("#FB7185"), 13, 2)
                        deleteWholeWord()
                    } else if (!swiped && dx > swipeThreshold) {
                        swiped = true
                        view.background = roundedBg(Color.parseColor("#92400E"), Color.parseColor("#F59E0B"), 13, 2)
                        forwardDeleteOneChar()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(holdRunnable)
                    mainHandler.removeCallbacks(repeatRunnable)
                    resetDeleteStyle()
                    if (!swiped && !repeated && event.actionMasked == MotionEvent.ACTION_UP) {
                        deleteOneChar()
                        buzz(8L)
                    }
                    true
                }
                else -> false
            }
        }
    }

    // =========================================================================
    // HEX KEYBOARD CALLBACKS & TEXT COMMITTING
    // =========================================================================
    override fun onLetterTap(letter: Char) {
        val ic = currentInputConnection ?: return
        val out = if (shouldCapitalizeNow()) letter.uppercaseChar().toString() else letter.toString()
        ic.commitText(out, 1)
        lastCommittedWord = null
        lastUndoEntry = UndoEntry.Inserted(1)
        if (shiftState == ShiftState.ONCE) shiftState = ShiftState.AUTO
        syncShiftVisuals()
        updateTapSuggestions()
        updateGlideGuide()
    }

    override fun onSymbolTap(symbol: String) {
        onSymbolButtonPressed(symbol, isDigit = symbol.length == 1 && symbol[0].isDigit())
    }

    override fun onLiveGlide(unitX: FloatArray, unitY: FloatArray, count: Int, currentChar: Char) {
        bgExecutor.execute {
            val preds = decoder.decode(unitX, unitY, count, maxResults = 3)
            mainHandler.post {
                renderLiveGlidePreview(currentChar, preds)
            }
        }
    }

    override fun onGlideComplete(unitX: FloatArray, unitY: FloatArray, count: Int) {
        bgExecutor.execute {
            val preds = decoder.decode(unitX, unitY, count, maxResults = 4)
            mainHandler.post {
                if (preds.isEmpty()) {
                    renderNextWordSuggestions()
                    updateGlideGuide()
                    return@post
                }
                prefs.incrementGlides()
                commitGlidedWord(preds[0])
                renderGlideSuggestions(preds)
                buzz(10L)
                updateGlideGuide()
            }
        }
    }

    override fun onHaptic(ms: Long) = buzz(ms)

    private fun commitGlidedWord(rawWord: String) {
        val ic = currentInputConnection ?: return
        val prevWords = getPreviousWords(excludeCurrent = false)
        val before = ic.getTextBeforeCursor(40, 0)?.toString() ?: ""

        // If user glided a TLD like "com" right after ". ", retract space cleanly
        val retractedTld = prefs.smartPeriod && phraseEngine.shouldRetractSpaceBeforeTld(before, rawWord)
        val needsLeadingSpace = !retractedTld && before.isNotEmpty() && !before.last().isWhitespace() &&
            before.last() !in setOf('(', '[', '{', '"', '\'', '/', '-')

        val formatted = if (retractedTld) rawWord.lowercase() else applyCasing(rawWord)
        val insert = (if (needsLeadingSpace) " " else "") + formatted + " "

        ic.beginBatchEdit()
        if (retractedTld) ic.deleteSurroundingText(1, 0)
        ic.commitText(insert, 1)
        ic.endBatchEdit()

        lastCommittedWord = formatted
        lastCommittedHadTrailingSpace = true
        lastUndoEntry = UndoEntry.Inserted(insert.length)
        if (shiftState == ShiftState.ONCE) shiftState = ShiftState.AUTO

        prefs.incrementWordsTyped()
        if (prefs.onDeviceLearning) {
            phraseEngine.learnCommittedWord(prevWords, formatted, isPasswordField)
        }
        syncShiftVisuals()
    }

    private fun replaceLastGlidedWord(newRaw: String) {
        val ic = currentInputConnection ?: return
        val prev = lastCommittedWord ?: return
        val delLen = prev.length + if (lastCommittedHadTrailingSpace) 1 else 0
        val wasCap = prev.isNotEmpty() && prev[0].isUpperCase()
        val formatted = if (prefs.autoCapI) {
            phraseEngine.fixAutoCapitalization(newRaw, isSentenceStart = wasCap)
        } else if (wasCap && newRaw.isNotEmpty() && newRaw[0].isLowerCase()) {
            newRaw.replaceFirstChar { it.uppercaseChar() }
        } else {
            newRaw
        }
        val replacement = formatted + if (lastCommittedHadTrailingSpace) " " else ""
        ic.beginBatchEdit()
        ic.deleteSurroundingText(delLen, 0)
        ic.commitText(replacement, 1)
        ic.endBatchEdit()

        lastCommittedWord = formatted
        lastUndoEntry = UndoEntry.Inserted(replacement.length)
        if (prefs.onDeviceLearning) {
            val prevWords = getPreviousWords(excludeCurrent = true)
            phraseEngine.learnCommittedWord(prevWords, formatted, isPasswordField)
        }
        buzz(8L)
        syncShiftVisuals()
        renderNextWordSuggestions()
        updateGlideGuide()
    }

    private fun fixTypedPronounIBeforeBoundary(): Boolean {
        if (!prefs.autoCapI || isPasswordField) return false
        val ic = currentInputConnection ?: return false
        val typed = getCurrentTypedWord() ?: return false
        val fixed = phraseEngine.fixAutoCapitalization(typed, isSentenceStart = false)
        if (fixed != typed) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(typed.length, 0)
            ic.commitText(fixed, 1)
            ic.endBatchEdit()
            return true
        }
        return false
    }

    private fun onSymbolButtonPressed(ch: String, isDigit: Boolean) {
        val ic = currentInputConnection ?: return

        // Auto-cap standalone "i" before apostrophe or closing punctuation
        if (ch == "'" || ch in setOf(".", ",", "?", "!", ":", ";", ")")) {
            val typedBefore = getCurrentTypedWord()
            if (typedBefore != null) {
                fixTypedPronounIBeforeBoundary()
                if (ch != "'" && prefs.onDeviceLearning) {
                    val prevWords = getPreviousWords(excludeCurrent = true)
                    phraseEngine.learnCommittedWord(prevWords, typedBefore, isPasswordField)
                    prefs.incrementWordsTyped()
                }
            }
        }

        val before = ic.getTextBeforeCursor(40, 0)?.toString() ?: ""

        // Smart full-stop handling
        if (ch == ".") {
            if (before.endsWith(" ") && before.length >= 2 && !before[before.length - 2].isWhitespace()) {
                val trimmed = before.dropLast(1)
                val addSpace = prefs.smartPeriod && phraseEngine.shouldAutoSpaceAfterPeriod(trimmed, isUrlOrEmailField)
                ic.beginBatchEdit()
                ic.deleteSurroundingText(1, 0)
                ic.commitText(if (addSpace) ". " else ".", 1)
                ic.endBatchEdit()
                lastUndoEntry = UndoEntry.Inserted(if (addSpace) 2 else 1)
            } else {
                val addSpace = prefs.smartPeriod && phraseEngine.shouldAutoSpaceAfterPeriod(before, isUrlOrEmailField)
                ic.commitText(if (addSpace) ". " else ".", 1)
                lastUndoEntry = UndoEntry.Inserted(if (addSpace) 2 else 1)
            }
        } else {
            val snugPunct = ch.length == 1 && ch[0] in setOf(',', '?', '!', ':', ';', ')')
            if (snugPunct && before.endsWith(" ") && before.length >= 2 && !before[before.length - 2].isWhitespace()) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(1, 0)
                ic.commitText("$ch ", 1)
                ic.endBatchEdit()
                lastUndoEntry = UndoEntry.Inserted(2)
            } else {
                ic.commitText(ch, 1)
                lastUndoEntry = UndoEntry.Inserted(ch.length)
            }
        }

        lastCommittedWord = null
        buzz(8L)
        syncShiftVisuals()
        if (inSymbolsMode && prefs.autoReturnSym && !isDigit) {
            setPanelMode(symbols = false, emoji = false)
        }
        renderNextWordSuggestions()
        updateGlideGuide()
    }

    private fun handleSpaceTap() {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()

        // 1. Check current typed word for Auto-Cap "I", smart TLD retraction, and local learning
        val typed = getCurrentTypedWord()
        if (!typed.isNullOrEmpty()) {
            val fullBefore = ic.getTextBeforeCursor(60, 0)?.toString() ?: ""
            val beforeWord = fullBefore.dropLast(typed.length)

            if (prefs.smartPeriod && phraseEngine.shouldRetractSpaceBeforeTld(beforeWord, typed)) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(typed.length + 1, 0)
                ic.commitText("${typed.lowercase()} ", 1)
                ic.endBatchEdit()
                lastUndoEntry = UndoEntry.Inserted(typed.length + 1)
                lastSpaceTapMs = now
                lastCommittedWord = null
                buzz(7L)
                renderNextWordSuggestions()
                syncShiftVisuals()
                updateGlideGuide()
                return
            }

            val fixed = if (prefs.autoCapI && !isPasswordField) {
                phraseEngine.fixAutoCapitalization(typed, isSentenceStart = false)
            } else {
                typed
            }

            val prevWords = getPreviousWords(excludeCurrent = true)
            if (fixed != typed) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(typed.length, 0)
                ic.commitText("$fixed ", 1)
                ic.endBatchEdit()
                lastUndoEntry = UndoEntry.Inserted(fixed.length + 1)
            } else {
                ic.commitText(" ", 1)
                lastUndoEntry = UndoEntry.Inserted(1)
            }

            prefs.incrementWordsTyped()
            if (prefs.onDeviceLearning) {
                phraseEngine.learnCommittedWord(prevWords, fixed, isPasswordField)
            }
            buzz(7L)
            lastSpaceTapMs = now
            lastCommittedWord = null
            renderNextWordSuggestions()
            syncShiftVisuals()
            updateGlideGuide()
            return
        }

        // 2. Double-space -> full-stop shortcut
        val before = ic.getTextBeforeCursor(3, 0)?.toString() ?: ""
        if (now - lastSpaceTapMs < 300L && before.endsWith(" ") &&
            before.length >= 2 && before[before.length - 2].isLetterOrDigit() && !isUrlOrEmailField
        ) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            ic.endBatchEdit()
            lastUndoEntry = UndoEntry.Inserted(2)
            buzz(10L)
        } else {
            ic.commitText(" ", 1)
            lastUndoEntry = UndoEntry.Inserted(1)
            buzz(7L)
        }
        lastSpaceTapMs = now
        lastCommittedWord = null
        renderNextWordSuggestions()
        syncShiftVisuals()
        updateGlideGuide()
    }

    private fun deleteOneChar() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(1, 0)?.toString()
        if (!before.isNullOrEmpty()) {
            ic.deleteSurroundingText(1, 0)
            lastUndoEntry = UndoEntry.Deleted(before)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
        lastCommittedWord = null
        syncShiftVisuals()
        updateTapSuggestions()
        updateGlideGuide()
    }

    private fun forwardDeleteOneChar() {
        val ic = currentInputConnection ?: return
        val after = ic.getTextAfterCursor(1, 0)?.toString()
        if (!after.isNullOrEmpty()) {
            ic.deleteSurroundingText(0, 1)
            buzz(12L)
            showTransientStatus("Forward deleted ⌦")
        }
        lastCommittedWord = null
    }

    private fun deleteWholeWord() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(60, 0)?.toString() ?: return
        if (before.isEmpty()) return

        var i = before.length
        while (i > 0 && before[i - 1].isWhitespace()) i--
        while (i > 0 && !before[i - 1].isWhitespace()) i--
        val count = before.length - i
        if (count > 0) {
            val removed = before.substring(i)
            ic.deleteSurroundingText(count, 0)
            lastUndoEntry = UndoEntry.Deleted(removed)
            lastCommittedWord = null
            buzz(18L)
            showTransientStatus("Deleted word")
            syncShiftVisuals()
            updateGlideGuide()
        }
    }

    private fun performUndo() {
        val ic = currentInputConnection ?: return
        val entry = lastUndoEntry ?: return
        when (entry) {
            is UndoEntry.Inserted -> ic.deleteSurroundingText(entry.charCount, 0)
            is UndoEntry.Deleted -> ic.commitText(entry.text, 1)
        }
        lastUndoEntry = null
        lastCommittedWord = null
        buzz(9L)
        showTransientStatus("Undone")
        syncShiftVisuals()
        updateGlideGuide()
    }

    private fun handleEnterKey() {
        val ic = currentInputConnection ?: return
        fixTypedPronounIBeforeBoundary()
        val info = currentInputEditorInfo
        val actionId = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val isMultiLine = ((info?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

        if (!isMultiLine && actionId != EditorInfo.IME_ACTION_NONE && actionId != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(actionId)
        } else {
            ic.commitText("\n", 1)
        }
        lastCommittedWord = null
        renderNextWordSuggestions()
        syncShiftVisuals()
        updateGlideGuide()
    }

    private fun updateEnterLabel(info: EditorInfo?) {
        val actionId = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val isMultiLine = ((info?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        btnEnter.text = if (isMultiLine) "↵" else when (actionId) {
            EditorInfo.IME_ACTION_SEARCH -> "🔍"
            EditorInfo.IME_ACTION_SEND -> "➤"
            EditorInfo.IME_ACTION_GO -> "→"
            EditorInfo.IME_ACTION_DONE -> "✓"
            EditorInfo.IME_ACTION_NEXT -> "⇥"
            else -> "↵"
        }
    }

    // =========================================================================
    // SHIFT & AUTO-CAPITALIZATION
    // =========================================================================
    private fun shouldCapitalizeNow(): Boolean {
        return when (shiftState) {
            ShiftState.ONCE, ShiftState.LOCK -> true
            ShiftState.OFF -> false
            ShiftState.AUTO -> {
                if (isPasswordField || isUrlOrEmailField) return false
                val before = currentInputConnection?.getTextBeforeCursor(8, 0)?.toString() ?: ""
                if (before.trim().isEmpty()) true
                else before.endsWith("\n") || Regex("[.!?]\\s*$").containsMatchIn(before)
            }
        }
    }

    private fun applyCasing(rawWord: String): String {
        if (rawWord.isEmpty()) return rawWord
        return when {
            shiftState == ShiftState.LOCK -> rawWord.uppercase()
            prefs.autoCapI -> phraseEngine.fixAutoCapitalization(rawWord, shouldCapitalizeNow())
            shouldCapitalizeNow() -> rawWord.replaceFirstChar { it.uppercaseChar() }
            else -> rawWord
        }
    }

    private fun cycleShift() {
        shiftState = when (shiftState) {
            ShiftState.AUTO -> if (shouldCapitalizeNow()) ShiftState.OFF else ShiftState.ONCE
            ShiftState.OFF -> ShiftState.ONCE
            ShiftState.ONCE -> ShiftState.LOCK
            ShiftState.LOCK -> ShiftState.OFF
        }
        buzz(7L)
        syncShiftVisuals()
    }

    private fun syncShiftVisuals() {
        val t = currentTheme()
        val cap = shouldCapitalizeNow()
        hexView.setUppercase(cap)
        val lock = shiftState == ShiftState.LOCK
        val bg = when {
            lock -> roundedBg(t.chipAccentBg, t.strokeTier0, 12, 2)
            cap -> roundedBg(t.chipAccentBg, t.activeStroke, 12, 2)
            else -> roundedBg(t.utilKeyBg, t.strokeUniform, 12, 2)
        }
        val tc = when {
            lock -> t.altSymbol
            cap -> t.activeStroke
            else -> t.utilKeyText
        }
        btnShiftGutter.text = if (lock) "⇪\nLOCK" else "⇧\nCaps"
        btnShiftGutter.background = bg
        btnShiftGutter.setTextColor(tc)
        btnShiftFull.text = if (lock) "⇪" else "⇧"
        btnShiftFull.background = bg.constantState?.newDrawable()?.mutate() ?: bg
        btnShiftFull.setTextColor(tc)
    }

    // =========================================================================
    // CONTEXT, SUGGESTIONS, QUICK PHRASES & GLIDE GUIDE
    // =========================================================================
    private fun getCurrentTypedWord(): String? {
        val before = currentInputConnection?.getTextBeforeCursor(32, 0)?.toString() ?: return null
        val m = Regex("([A-Za-z0-9']+$)").find(before) ?: return null
        return m.value
    }

    private fun getPreviousWords(excludeCurrent: Boolean): List<String> {
        var before = currentInputConnection?.getTextBeforeCursor(90, 0)?.toString() ?: return emptyList()
        if (excludeCurrent) {
            before = before.replace(Regex("[A-Za-z0-9']+$"), "")
        }
        val currentSentence = before
            .substringAfterLast('\n')
            .substringAfterLast('.')
            .substringAfterLast('!')
            .substringAfterLast('?')
        val words = Regex("[A-Za-z0-9']+").findAll(currentSentence).map { it.value }.toList()
        return if (words.size > 2) words.takeLast(2) else words
    }

    private fun updateGlideGuide() {
        if (!prefs.glideGuide || isPasswordField || inSymbolsMode || inEmojiMode) {
            hexView.setGuideWeights(emptyMap())
            return
        }
        val typed = getCurrentTypedWord() ?: ""
        val prevWords = getPreviousWords(excludeCurrent = typed.isNotEmpty())
        val weights = phraseEngine.predictNextLettersForGlideGuide(
            currentPrefix = typed,
            lastWord = prevWords.lastOrNull(),
            maxGlowingKeys = 4
        )
        hexView.setGuideWeights(weights)
    }

    private fun updateTapSuggestions() {
        if (isPasswordField) {
            renderIdlePlaceholder()
            return
        }
        val typed = getCurrentTypedWord()
        if (typed.isNullOrEmpty()) {
            renderNextWordSuggestions()
            return
        }

        val prevWords = getPreviousWords(excludeCurrent = true)
        val phraseMatches = phraseEngine.predictNextWords(prevWords, currentPrefix = typed, maxResults = 3)
        val dictMatches = decoder.prefixSuggestions(typed, maxResults = 3)

        val combined = LinkedHashSet<String>()
        phraseMatches.forEach { combined.add(it) }
        dictMatches.forEach { if (combined.size < 3) combined.add(it) }

        val canSave = typed.length >= 2 && typed.all { it.isLetter() || it == '\'' } && !decoder.isKnown(typed)

        suggestBar.removeAllViews()
        if (canSave) {
            addSuggestChip("+ Save \"$typed\"", isAccent = false, isGreen = true) {
                prefs.addUserWord(typed)
                decoder.addCustomWord(typed)
                buzz(14L)
                showTransientStatus("Saved \"$typed\" to GlideHive!")
            }
        }
        combined.take(if (canSave) 2 else 3).forEachIndexed { i, suggestion ->
            addSuggestChip(suggestion, isAccent = (i == 0 && !canSave), isGreen = false) {
                completeTypedPrefix(typed, suggestion)
            }
        }
        if (suggestBar.childCount == 0) renderNextWordSuggestions()
    }

    private fun completeTypedPrefix(typed: String, replacementRaw: String) {
        val ic = currentInputConnection ?: return
        val prevWords = getPreviousWords(excludeCurrent = true)
        val isMultiWord = replacementRaw.contains(' ')
        val wasCap = typed.isNotEmpty() && typed[0].isUpperCase()
        val formatted = when {
            isMultiWord -> replacementRaw
            prefs.autoCapI -> phraseEngine.fixAutoCapitalization(replacementRaw, isSentenceStart = wasCap)
            wasCap && replacementRaw.isNotEmpty() && replacementRaw[0].isLowerCase() ->
                replacementRaw.replaceFirstChar { it.uppercaseChar() }
            else -> replacementRaw
        }
        ic.beginBatchEdit()
        ic.deleteSurroundingText(typed.length, 0)
        ic.commitText("$formatted ", 1)
        ic.endBatchEdit()

        lastCommittedWord = if (isMultiWord) null else formatted
        lastCommittedHadTrailingSpace = true
        lastUndoEntry = UndoEntry.Inserted(formatted.length + 1)

        prefs.incrementWordsTyped()
        if (isMultiWord) prefs.incrementPhraseTaps()
        if (prefs.onDeviceLearning && !isMultiWord) {
            phraseEngine.learnCommittedWord(prevWords, formatted, isPasswordField)
        }
        buzz(8L)
        renderNextWordSuggestions()
        syncShiftVisuals()
        updateGlideGuide()
    }

    private fun commitPredictedNextWord(prediction: String) {
        val ic = currentInputConnection ?: return
        val prevWords = getPreviousWords(excludeCurrent = false)
        val before = ic.getTextBeforeCursor(4, 0)?.toString() ?: ""
        val needsLeadingSpace = before.isNotEmpty() && !before.last().isWhitespace()

        val isMultiWord = prediction.contains(' ')
        val formatted = if (isMultiWord) prediction else applyCasing(prediction)
        val insert = (if (needsLeadingSpace) " " else "") + formatted + " "

        ic.commitText(insert, 1)
        lastCommittedWord = if (isMultiWord) null else formatted
        lastCommittedHadTrailingSpace = true
        lastUndoEntry = UndoEntry.Inserted(insert.length)
        if (shiftState == ShiftState.ONCE) shiftState = ShiftState.AUTO

        prefs.incrementWordsTyped()
        prefs.incrementPhraseTaps()
        if (prefs.onDeviceLearning && !isMultiWord) {
            phraseEngine.learnCommittedWord(prevWords, formatted, isPasswordField)
        }
        buzz(8L)
        syncShiftVisuals()
        renderNextWordSuggestions()
        updateGlideGuide()
    }

    private fun renderLiveGlidePreview(currentChar: Char, preds: List<String>) {
        val t = currentTheme()
        suggestBar.removeAllViews()
        val badge = TextView(this).apply {
            text = currentChar.uppercaseChar().toString()
            setTextColor(t.accentKeyText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(t.accentKeyBg, null, 10, 0)
        }
        suggestBar.addView(badge, LinearLayout.LayoutParams(dp(34), dp(32)).apply { rightMargin = dp(6) })

        if (preds.isEmpty()) {
            addSuggestChip("Gliding…", isAccent = false, isGreen = false, clickable = false) {}
        } else {
            preds.forEachIndexed { idx, w ->
                addSuggestChip(w, isAccent = idx == 0, isGreen = false, clickable = false) {}
            }
        }
    }

    private fun renderGlideSuggestions(preds: List<String>) {
        suggestBar.removeAllViews()
        preds.forEachIndexed { idx, word ->
            addSuggestChip(word, isAccent = idx == 0, isGreen = false) {
                if (idx > 0) replaceLastGlidedWord(word)
            }
        }
    }

    private fun renderNextWordSuggestions() {
        if (isPasswordField) {
            renderIdlePlaceholder()
            return
        }
        val prevWords = getPreviousWords(excludeCurrent = false)
        val nextWords = phraseEngine.predictNextWords(prevWords, currentPrefix = "", maxResults = 3)
        if (nextWords.isEmpty()) {
            renderIdlePlaceholder()
            return
        }
        suggestBar.removeAllViews()
        nextWords.forEachIndexed { idx, word ->
            addSuggestChip(word, isAccent = idx == 0, isGreen = false) {
                commitPredictedNextWord(word)
            }
        }
    }

    private fun renderIdlePlaceholder() {
        val t = currentTheme()
        suggestBar.removeAllViews()
        val hint = TextView(this).apply {
            text = if (isPasswordField) "Password mode (learning paused)" else "GlideHive · Glide or tap hexes"
            setTextColor(t.popupSubText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        suggestBar.addView(hint)
    }

    private fun showTransientStatus(msg: String) {
        val t = currentTheme()
        suggestBar.removeAllViews()
        val tv = TextView(this).apply {
            text = msg
            setTextColor(t.activeStroke)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        suggestBar.addView(tv)
        mainHandler.postDelayed({
            if (suggestBar.childCount == 1 && suggestBar.getChildAt(0) === tv) {
                renderNextWordSuggestions()
            }
        }, 1400L)
    }

    private fun addSuggestChip(
        label: String,
        isAccent: Boolean,
        isGreen: Boolean,
        clickable: Boolean = true,
        onClick: () -> Unit
    ) {
        val t = currentTheme()
        val chip = TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(8), 0)
            when {
                isGreen -> {
                    setTextColor(if (t.isDark) Color.parseColor("#A7F3D0") else Color.parseColor("#065F46"))
                    background = roundedBg(
                        if (t.isDark) Color.parseColor("#0F2E26") else Color.parseColor("#D1FAE5"),
                        Color.parseColor("#10B981"),
                        10,
                        2
                    )
                }
                isAccent -> {
                    setTextColor(t.chipAccentText)
                    background = roundedBg(t.chipAccentBg, t.activeStroke, 10, 2)
                }
                else -> {
                    setTextColor(t.chipText)
                    background = roundedBg(t.chipBg, t.strokeUniform, 10, 2)
                }
            }
            if (clickable) setOnClickListener { onClick() }
        }
        val lp = LinearLayout.LayoutParams(0, dp(34), 1f)
        if (suggestBar.childCount > 0) lp.leftMargin = dp(6)
        suggestBar.addView(chip, lp)
    }

    // =========================================================================
    // HAPTICS
    // =========================================================================
    private fun buzz(ms: Long) {
        if (!prefs.haptics) return
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {
        }
    }

    companion object {
        private val EMOJI_CATEGORIES = listOf(
            "😊 Smileys" to listOf(
                "😀", "😃", "😄", "😁", "😆", "😅", "😂",
                "🤣", "😊", "😇", "🙂", "😉", "😌", "😍",
                "🥰", "😘", "😋", "😎", "🥳", "🤔", "🤗",
                "😴", "😬", "😅", "😢", "😭", "😤", "🤯"
            ),
            "👍 Gestures" to listOf(
                "👍", "👎", "👌", "✌️", "🤞", "🤙", "👏",
                "🙌", "🤝", "🙏", "💪", "👋", "🫶", "☝️",
                "👉", "👈", "👇", "👆", "✋", "🫡", "🎉"
            ),
            "❤️ Hearts" to listOf(
                "❤️", "🧡", "💛", "💚", "💙", "💜", "🤍",
                "🖤", "💖", "✨", "🌟", "🔥", "💯", "⭐",
                "🎯", "🏆", "🥇", "🎈", "🎁", "🎂", "🥂"
            ),
            "☕ Life & Work" to listOf(
                "☕", "🍵", "🍺", "🍕", "🍔", "🥗", "🚚",
                "📦", "📱", "💻", "📧", "📞", "📅", "⏰",
                "✅", "❌", "⚠️", "📍", "🏠", "🚗", "✈️"
            ),
            "🌿 Nature" to listOf(
                "☀️", "🌤️", "⛅", "🌧️", "⛈️", "🌈", "🌊",
                "🌲", "🌿", "🌺", "🌻", "🐕", "🐈", "🦘",
                "🐨", "🦅", "🐝", "⛰️", "🏕️", "🚴", "🛶"
            )
        )
    }
}
