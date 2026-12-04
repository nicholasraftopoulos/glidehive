package com.glidehive.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var prefs: GlideHivePrefs
    private lateinit var phraseEngine: PhraseEngine
    private lateinit var wordsListContainer: LinearLayout
    private lateinit var quickPhrasesContainer: LinearLayout
    private lateinit var statsSummaryText: TextView
    private lateinit var btnHandLeft: Button
    private lateinit var btnHandRight: Button
    private lateinit var btnHandFull: Button
    private val themeButtons = mutableMapOf<String, Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = GlideHivePrefs(this)
        phraseEngine = PhraseEngine(applicationContext)
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        phraseEngine = PhraseEngine(applicationContext)
        if (::statsSummaryText.isInitialized) refreshStatsSummary()
        if (::quickPhrasesContainer.isInitialized) refreshQuickPhrases()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun cardBg(strokeHex: String = "#243244"): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(16).toFloat()
        setColor(Color.parseColor("#131B26"))
        setStroke(2, Color.parseColor(strokeHex))
    }

    private fun pillBg(fillColor: Int, strokeColor: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(12).toFloat()
        setColor(fillColor)
        setStroke(2, strokeColor)
    }

    private fun pillBgHex(fillHex: String, strokeHex: String): GradientDrawable =
        pillBg(Color.parseColor(fillHex), Color.parseColor(strokeHex))

    private fun buildUi(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B1018"))
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(22), dp(16), dp(36))
        }
        // Android 15/16 edge-to-edge safe inset handling
        root.setOnApplyWindowInsetsListener { v, insets ->
            val topInset: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sys = insets.getInsets(WindowInsets.Type.systemBars())
                topInset = sys.top
                bottomInset = sys.bottom
            } else {
                @Suppress("DEPRECATION")
                topInset = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = insets.systemWindowInsetBottom
            }
            v.setPadding(dp(16), topInset + dp(16), dp(16), bottomInset + dp(32))
            insets
        }
        scroll.addView(root)

        // Header
        root.addView(TextView(this).apply {
            text = "GlideHive Keyboard v2.0"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "100% offline · No data collected · Hand-aware honeycomb"
            setTextColor(Color.parseColor("#FCD34D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(4), 0, dp(14))
        })

        // Card 1: Setup & Live Test Box
        val setupCard = makeCard("1. Activate & Test Live")
        setupCard.addView(makeActionButton("Open Pixel Keyboard Settings", "#0284C7", "#38BDF8") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }, lpMatch(top = 8))
        setupCard.addView(makeActionButton("Switch Active Keyboard to GlideHive", "#183249", "#38BDF8") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }, lpMatch(top = 8))

        val testInput = EditText(this).apply {
            hint = "Test here: try typing 'today i am testing glidehive.com'…"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            minLines = 2
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = pillBgHex("#0B1018", "#334155")
        }
        setupCard.addView(testInput, lpMatch(top = 12))
        root.addView(setupCard, lpMatch(top = 4))

        // Card 2: Themes (3 Dark + 3 Light)
        val themeCard = makeCard("2. Keyboard Theme (Dark & Light)")
        themeCard.addView(TextView(this).apply {
            text = "Tap any theme, then tap the test box above to preview it live."
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        }, lpMatch(top = 4))

        themeButtons.clear()
        val rows = GlideHiveThemes.all.chunked(2)
        rows.forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { idx, theme ->
                val b = Button(this).apply {
                    text = (if (theme.isDark) "🌙 " else "☀️ ") + theme.label
                    isAllCaps = false
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setOnClickListener {
                        prefs.themeId = theme.id
                        syncThemeButtons()
                        Toast.makeText(this@MainActivity, "Theme: ${theme.label}", Toast.LENGTH_SHORT).show()
                    }
                }
                themeButtons[theme.id] = b
                val lp = LinearLayout.LayoutParams(0, dp(42), 1f)
                if (idx > 0) lp.leftMargin = dp(8)
                row.addView(b, lp)
            }
            themeCard.addView(row, lpMatch(top = 8))
        }
        syncThemeButtons()

        themeCard.addView(makeSwitchRow("Show Midline Number/Symbol Labels", prefs.showSubLabels) { prefs.showSubLabels = it }, lpMatch(top = 10))
        themeCard.addView(makeSwitchRow("Heart Glow (E + H R T A I N)", prefs.heartGlow) { prefs.heartGlow = it }, lpMatch(top = 6))
        root.addView(themeCard, lpMatch(top = 14))

        // Card 3: Smart Typing & Glide Guide
        val smartCard = makeCard("3. Smart Typing & Glide Guide")
        smartCard.addView(makeSwitchRow("Glide Guide (Glow Likely Next Letters)", prefs.glideGuide) { prefs.glideGuide = it }, lpMatch(top = 8))
        smartCard.addView(makeSwitchRow("Auto-Capitalise Standalone \"I\" & \"I'm\"", prefs.autoCapI) { prefs.autoCapI = it }, lpMatch(top = 6))
        smartCard.addView(makeSwitchRow("Smart Full-Stop Spacing (URLs Stay Tight)", prefs.smartPeriod) { prefs.smartPeriod = it }, lpMatch(top = 6))
        smartCard.addView(makeSwitchRow("On-Device Next-Word Learning (Offline)", prefs.onDeviceLearning) { prefs.onDeviceLearning = it }, lpMatch(top = 6))
        smartCard.addView(makeSwitchRow("Live Mid-Glide Word Preview", prefs.liveMidGlide) { prefs.liveMidGlide = it }, lpMatch(top = 6))
        smartCard.addView(makeSwitchRow("Auto-Return to ABC after Symbol", prefs.autoReturnSym) { prefs.autoReturnSym = it }, lpMatch(top = 6))
        smartCard.addView(makeSwitchRow("Haptic Vibration Feedback", prefs.haptics) { prefs.haptics = it }, lpMatch(top = 6))
        root.addView(smartCard, lpMatch(top = 14))

        // Card 4: Ergonomics & Tuning
        val tuneCard = makeCard("4. Pixel Thumb Ergonomics")
        val handRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        btnHandLeft = makeSmallToggle("Left Thumb") { prefs.hand = "left"; syncHandButtons() }
        btnHandRight = makeSmallToggle("Right Thumb") { prefs.hand = "right"; syncHandButtons() }
        btnHandFull = makeSmallToggle("Full Width") { prefs.hand = "full"; syncHandButtons() }
        listOf(btnHandLeft, btnHandRight, btnHandFull).forEachIndexed { idx, b ->
            val lp = LinearLayout.LayoutParams(0, dp(40), 1f)
            if (idx > 0) lp.leftMargin = dp(6)
            handRow.addView(b, lp)
        }
        tuneCard.addView(handRow, lpMatch(top = 8))
        syncHandButtons()

        tuneCard.addView(makeSlider("Hex Height", 85, 130, prefs.heightScale, "%") { prefs.heightScale = it }, lpMatch(top = 12))
        tuneCard.addView(makeSlider("One-Hand Width", 76, 95, prefs.oneHandWidth, "%") { prefs.oneHandWidth = it }, lpMatch(top = 8))
        tuneCard.addView(makeSlider("Bottom Lift (Gesture Bar)", 0, 48, prefs.bottomLiftDp, "dp") { prefs.bottomLiftDp = it }, lpMatch(top = 8))
        tuneCard.addView(makeSlider("Hold-for-Symbol Delay", 150, 380, prefs.holdMs, "ms") { prefs.holdMs = it }, lpMatch(top = 8))

        tuneCard.addView(makeActionButton("Reset to My Pixel Defaults", "#1C2736", "#475569") {
            prefs.resetTuningDefaults()
            recreate()
            Toast.makeText(this, "Pixel defaults restored", Toast.LENGTH_SHORT).show()
        }, lpMatch(top = 12))
        root.addView(tuneCard, lpMatch(top = 14))

        // Card 5: Quick Phrases (Addresses, Emails, Sign-Offs)
        val qpCard = makeCard("5. Quick Phrases (Addresses & Sign-Offs)")
        qpCard.addView(TextView(this).apply {
            text = "Save a short shortcut (like 'myaddr' or 'myemail') and GlideHive suggests the full text in one tap. Stored strictly on this phone."
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        }, lpMatch(top = 4))

        val triggerInput = EditText(this).apply {
            hint = "Shortcut (e.g. myaddr, sig, omw)"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = pillBgHex("#0B1018", "#334155")
        }
        val expansionInput = EditText(this).apply {
            hint = "Full phrase, address, or email…"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = pillBgHex("#0B1018", "#334155")
        }
        val btnAddQp = makeActionButton("+ Save Quick Phrase", "#0F2E26", "#34D399") {
            val trig = triggerInput.text.toString().trim()
            val exp = expansionInput.text.toString().trim()
            if (trig.length < 2 || exp.isEmpty()) {
                Toast.makeText(this, "Enter at least a 2-letter shortcut and full phrase", Toast.LENGTH_SHORT).show()
            } else {
                phraseEngine.addOrUpdateQuickPhrase(trig, exp)
                triggerInput.setText("")
                expansionInput.setText("")
                refreshQuickPhrases()
                Toast.makeText(this, "Saved shortcut \"$trig\"", Toast.LENGTH_SHORT).show()
            }
        }
        qpCard.addView(triggerInput, lpMatch(top = 10))
        qpCard.addView(expansionInput, lpMatch(top = 8))
        qpCard.addView(btnAddQp, lpMatch(top = 8))

        quickPhrasesContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        qpCard.addView(quickPhrasesContainer, lpMatch(top = 10))
        refreshQuickPhrases()
        root.addView(qpCard, lpMatch(top = 14))

        // Card 6: Personal Names & Custom Words
        val dictCard = makeCard("6. Saved Names & Custom Words")
        dictCard.addView(TextView(this).apply {
            text = "Add family names, suburbs, or business terms here — or tap '+ Save' while typing."
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        }, lpMatch(top = 4))

        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val wordInput = EditText(this).apply {
            hint = "e.g. a name, suburb, or nickname…"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = pillBgHex("#0B1018", "#334155")
        }
        val btnAddWord = makeActionButton("+ Add", "#0F2E26", "#34D399") {
            val w = wordInput.text.toString().trim()
            if (prefs.addUserWord(w)) {
                wordInput.setText("")
                refreshUserWords()
                Toast.makeText(this, "Saved \"$w\"", Toast.LENGTH_SHORT).show()
            }
        }
        addRow.addView(wordInput, LinearLayout.LayoutParams(0, dp(44), 1f))
        addRow.addView(btnAddWord, LinearLayout.LayoutParams(dp(84), dp(44)).apply { leftMargin = dp(8) })
        dictCard.addView(addRow, lpMatch(top = 10))

        wordsListContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        dictCard.addView(wordsListContainer, lpMatch(top = 10))
        refreshUserWords()
        root.addView(dictCard, lpMatch(top = 14))

        // Card 7: Privacy, Local Stats & Voluntary Feedback
        val privacyCard = makeCard("7. Privacy, Local Stats & Feedback")
        statsSummaryText = TextView(this).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        privacyCard.addView(statsSummaryText, lpMatch(top = 6))
        refreshStatsSummary()

        privacyCard.addView(makeActionButton("Clear Learned Phrases & Local Stats", "#3B1624", "#F43F5E") {
            phraseEngine.clearLearnedPhrases()
            prefs.resetStats()
            refreshStatsSummary()
            Toast.makeText(this, "All learned phrases & stats cleared", Toast.LENGTH_SHORT).show()
        }, lpMatch(top = 10))

        privacyCard.addView(makeActionButton("Send Voluntary Feedback Email", "#183249", "#38BDF8") {
            sendVoluntaryFeedbackEmail()
        }, lpMatch(top = 8))

        privacyCard.addView(TextView(this).apply {
            text = "GlideHive has zero internet permissions. Feedback emails only open in your own email app and never include typed words or saved phrases."
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        }, lpMatch(top = 8))
        root.addView(privacyCard, lpMatch(top = 14))

        return scroll
    }

    private fun refreshStatsSummary() {
        val learnedCount = phraseEngine.getLearnedPhraseCount()
        statsSummaryText.text =
            "Words typed: ${prefs.wordsTypedCount}  ·  Glides: ${prefs.glidesCompletedCount}\n" +
            "Prediction/Phrase taps: ${prefs.phraseTapsCount}  ·  Local learned links: $learnedCount"
    }

    private fun sendVoluntaryFeedbackEmail() {
        val body = buildString {
            appendLine("Hi Nicholas,")
            appendLine()
            appendLine("Here is my feedback on GlideHive v2.0:")
            appendLine("- What I love:")
            appendLine("- Missing words or Aussie/everyday phrases to add:")
            appendLine("- Anything to improve:")
            appendLine()
            appendLine("--- Optional Non-Personal Settings Summary ---")
            appendLine("Hand mode: ${prefs.hand} | Theme: ${prefs.themeId} | Glide Guide: ${prefs.glideGuide}")
            appendLine("Words: ${prefs.wordsTypedCount} | Glides: ${prefs.glidesCompletedCount} | Prediction taps: ${prefs.phraseTapsCount}")
        }
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:nicholasraftopoulos@gmail.com")
            putExtra(Intent.EXTRA_SUBJECT, "GlideHive v2.0 Feedback")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "No email app found on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun makeCard(title: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(14), dp(14), dp(14), dp(14))
            addView(TextView(context).apply {
                text = title
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = Typeface.DEFAULT_BOLD
            })
        }
    }

    private fun makeActionButton(label: String, fillHex: String, strokeHex: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            background = pillBgHex(fillHex, strokeHex)
            setOnClickListener { onClick() }
        }
    }

    private fun makeSmallToggle(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener { onClick() }
        }
    }

    private fun syncThemeButtons() {
        val selectedId = prefs.themeId
        GlideHiveThemes.all.forEach { theme ->
            val btn = themeButtons[theme.id] ?: return@forEach
            val active = theme.id == selectedId
            val stroke = if (active) Color.parseColor("#FCD34D") else theme.strokeUniform
            btn.background = pillBg(theme.keyFillTier1, stroke)
            btn.setTextColor(theme.mainText)
        }
    }

    private fun syncHandButtons() {
        val h = prefs.hand
        listOf("left" to btnHandLeft, "right" to btnHandRight, "full" to btnHandFull).forEach { (key, btn) ->
            val active = h == key
            btn.background = if (active) pillBgHex("#183249", "#38BDF8") else pillBgHex("#0B1018", "#334155")
            btn.setTextColor(if (active) Color.parseColor("#E0F2FE") else Color.parseColor("#94A3B8"))
        }
    }

    private fun makeSlider(
        label: String,
        minVal: Int,
        maxVal: Int,
        current: Int,
        suffix: String,
        onChange: (Int) -> Unit
    ): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val lbl = TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valView = TextView(this).apply {
            text = "$current$suffix"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
        }
        row.addView(lbl)
        row.addView(valView)

        val seek = SeekBar(this).apply {
            max = maxVal - minVal
            progress = (current - minVal).coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = minVal + p
                    valView.text = "$v$suffix"
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        box.addView(row)
        box.addView(seek, lpMatch(top = 2))
        return box
    }

    private fun makeSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        })
        return row
    }

    private fun refreshQuickPhrases() {
        quickPhrasesContainer.removeAllViews()
        val list = phraseEngine.getQuickPhrases()
        if (list.isEmpty()) {
            quickPhrasesContainer.addView(TextView(this).apply {
                text = "No Quick Phrases saved yet."
                setTextColor(Color.parseColor("#64748B"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            })
            return
        }
        for (qp in list) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = pillBgHex("#0B1018", "#243244")
                setPadding(dp(12), dp(8), dp(8), dp(8))
            }
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = qp.trigger
                setTextColor(Color.parseColor("#FCD34D"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
            })
            textCol.addView(TextView(this).apply {
                text = qp.expansion
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            })
            row.addView(textCol)
            row.addView(TextView(this).apply {
                text = "✕"
                setTextColor(Color.parseColor("#FDA4AF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener {
                    phraseEngine.removeQuickPhrase(qp.trigger)
                    refreshQuickPhrases()
                }
            })
            quickPhrasesContainer.addView(row, lpMatch(top = 6))
        }
    }

    private fun refreshUserWords() {
        wordsListContainer.removeAllViews()
        val words = prefs.getUserWords()
        if (words.isEmpty()) {
            wordsListContainer.addView(TextView(this).apply {
                text = "No custom words saved yet."
                setTextColor(Color.parseColor("#64748B"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            })
            return
        }
        for (w in words) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = pillBgHex("#0B1018", "#243244")
                setPadding(dp(12), dp(8), dp(8), dp(8))
            }
            row.addView(TextView(this).apply {
                text = w
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = "✕ Remove"
                setTextColor(Color.parseColor("#FDA4AF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(10), dp(4), dp(10), dp(4))
                setOnClickListener {
                    prefs.removeUserWord(w)
                    refreshUserWords()
                }
            })
            wordsListContainer.addView(row, lpMatch(top = 6))
        }
    }

    private fun lpMatch(top: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(top)
        }
}
