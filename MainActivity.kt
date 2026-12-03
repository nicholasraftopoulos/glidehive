package com.glidehive.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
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
    private lateinit var wordsListContainer: LinearLayout
    private lateinit var btnHandLeft: Button
    private lateinit var btnHandRight: Button
    private lateinit var btnHandFull: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = GlideHivePrefs(this)
        setContentView(buildUi())
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun cardBg(strokeHex: String = "#243244"): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(16).toFloat()
        setColor(Color.parseColor("#131B26"))
        setStroke(2, Color.parseColor(strokeHex))
    }

    private fun pillBg(fillHex: String, strokeHex: String): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(12).toFloat()
        setColor(Color.parseColor(fillHex))
        setStroke(2, Color.parseColor(strokeHex))
    }

    private fun buildUi(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B1018"))
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(22), dp(16), dp(36))
        }
        scroll.addView(root)

        // Title Header
        root.addView(TextView(this).apply {
            text = "GlideHive Keyboard"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "100% offline hexagonal glide keyboard · 22,000+ words & names"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(4), 0, dp(16))
        })

        // Card 1: Pixel Setup & Live Test Box
        val setupCard = makeCard("1. Activate on Your Pixel")
        val btnEnable = makeActionButton("Open Pixel Keyboard Settings", "#0284C7", "#38BDF8") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        val btnSelect = makeActionButton("Switch Active Keyboard to GlideHive", "#183249", "#38BDF8") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
        setupCard.addView(btnEnable, lpMatch(top = 8))
        setupCard.addView(btnSelect, lpMatch(top = 8))

        val testInput = EditText(this).apply {
            hint = "Tap here to test GlideHive right now…"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            minLines = 2
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = pillBg("#0B1018", "#334155")
        }
        setupCard.addView(testInput, lpMatch(top = 12))
        root.addView(setupCard, lpMatch(top = 4))

        // Card 2: Ergonomics & Tuning
        val tuneCard = makeCard("2. Pixel Thumb Ergonomics")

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

        tuneCard.addView(makeSwitchRow("Heart Glow (E + H R T A I N)", prefs.heartGlow) { prefs.heartGlow = it }, lpMatch(top = 10))
        tuneCard.addView(makeSwitchRow("Haptic Vibration Feedback", prefs.haptics) { prefs.haptics = it }, lpMatch(top = 6))
        tuneCard.addView(makeSwitchRow("Live Mid-Glide Word Preview", prefs.liveMidGlide) { prefs.liveMidGlide = it }, lpMatch(top = 6))
        tuneCard.addView(makeSwitchRow("Auto-Return to ABC after Symbol", prefs.autoReturnSym) { prefs.autoReturnSym = it }, lpMatch(top = 6))

        val btnReset = makeActionButton("Reset to My Pixel Defaults", "#1C2736", "#475569") {
            prefs.resetTuningDefaults()
            recreate()
            Toast.makeText(this, "Pixel defaults restored", Toast.LENGTH_SHORT).show()
        }
        tuneCard.addView(btnReset, lpMatch(top = 12))
        root.addView(tuneCard, lpMatch(top = 14))

        // Card 3: Personal Names & Custom Words
        val dictCard = makeCard("3. Saved Names & Custom Words")
        dictCard.addView(TextView(this).apply {
            text = "Add family names, surnames, suburbs, or business terms here — or tap '+ Save' while typing."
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
            background = pillBg("#0B1018", "#334155")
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

        wordsListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        dictCard.addView(wordsListContainer, lpMatch(top = 10))
        refreshUserWords()
        root.addView(dictCard, lpMatch(top = 14))

        return scroll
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
            background = pillBg(fillHex, strokeHex)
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

    private fun syncHandButtons() {
        val h = prefs.hand
        listOf("left" to btnHandLeft, "right" to btnHandRight, "full" to btnHandFull).forEach { (key, btn) ->
            val active = h == key
            btn.background = if (active) pillBg("#183249", "#38BDF8") else pillBg("#0B1018", "#334155")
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
                background = pillBg("#0B1018", "#243244")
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
