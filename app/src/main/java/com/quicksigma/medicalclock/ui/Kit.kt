package com.quicksigma.medicalclock.ui

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.quicksigma.medicalclock.R

/** Pequeños constructores de vistas para mantener la UI coherente sin inflar layouts enormes. */
object Kit {
    fun label(ctx: Context, text: String, colorRes: Int = R.color.faint): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 10.5f
        includeFontPadding = false
        letterSpacing = 0.08f
        typeface = ResourcesCompat.getFont(ctx, R.font.mono_medium)
        setTextColor(ContextCompat.getColor(ctx, colorRes))
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 12)
        }
    }

    fun sectionLabel(ctx: Context, text: String): TextView = label(ctx, text).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 18)
        }
    }

    fun small(ctx: Context, text: String, colorRes: Int = R.color.faint): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 12f
        setTextColor(ContextCompat.getColor(ctx, colorRes))
        setLineSpacing(0f, 1.2f)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 4)
        }
    }

    fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_card_soft)
        val p = Ui.dp(ctx, 14)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 10)
        }
    }

    fun input(ctx: Context, hint: String, inputType: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, text: String = ""): EditText = EditText(ctx).apply {
        this.hint = hint
        this.inputType = inputType
        setText(text)
        setTextColor(ContextCompat.getColor(ctx, R.color.ice))
        setHintTextColor(ContextCompat.getColor(ctx, R.color.hint))
        textSize = 15f
        setBackgroundResource(R.drawable.bg_input)
        val ph = Ui.dp(ctx, 12); val pv = Ui.dp(ctx, 10)
        setPadding(ph, pv, ph, pv)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, 6)
        }
    }

    fun chip(ctx: Context, text: String, selected: Boolean, onClick: () -> Unit): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 11f
        typeface = ResourcesCompat.getFont(ctx, R.font.mono_medium)
        gravity = Gravity.CENTER
        includeFontPadding = false
        setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 8), Ui.dp(ctx, 10), Ui.dp(ctx, 8))
        setBackgroundResource(if (selected) R.drawable.bg_chip_cyan else R.drawable.bg_card_soft)
        setTextColor(ContextCompat.getColor(ctx, if (selected) R.color.cyan else R.color.mist))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    /** Fila de opciones tipo chips; devuelve un LinearLayout contenedor. */
    fun chipsRow(ctx: Context, options: List<Pair<String, String>>, selected: String?, onSelect: (String) -> Unit): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(ctx, 6)
            }
        }
        for ((value, label) in options) {
            val c = chip(ctx, label, value == selected) { onSelect(value) }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(ctx, 5)
            }
            c.layoutParams = lp
            row.addView(c)
        }
        return row
    }

    fun textButton(ctx: Context, text: String, primary: Boolean = false, onClick: () -> Unit): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 11.5f
        typeface = ResourcesCompat.getFont(ctx, R.font.mono_bold)
        letterSpacing = 0.06f
        gravity = Gravity.CENTER
        includeFontPadding = false
        setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 13), Ui.dp(ctx, 12), Ui.dp(ctx, 13))
        setBackgroundResource(if (primary) R.drawable.bg_btn_primary else R.drawable.bg_btn_ghost)
        setTextColor(ContextCompat.getColor(ctx, if (primary) R.color.ink else R.color.ice))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    fun link(ctx: Context, text: String, colorRes: Int = R.color.cyan, onClick: () -> Unit): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 11f
        typeface = ResourcesCompat.getFont(ctx, R.font.mono_medium)
        letterSpacing = 0.05f
        setTextColor(ContextCompat.getColor(ctx, colorRes))
        setPadding(Ui.dp(ctx, 6), Ui.dp(ctx, 8), Ui.dp(ctx, 6), Ui.dp(ctx, 8))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    fun hRow(ctx: Context, topMarginDp: Int = 0): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(ctx, topMarginDp)
        }
    }

    fun switchRow(ctx: Context, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card_soft)
            val p = Ui.dp(ctx, 12)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(ctx, 8)
            }
        }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(ctx).apply {
            text = title; textSize = 14.5f; setTextColor(ContextCompat.getColor(ctx, R.color.ice))
            typeface = ResourcesCompat.getFont(ctx, R.font.instrument_medium)
        })
        if (subtitle.isNotBlank()) col.addView(TextView(ctx).apply {
            text = subtitle; textSize = 11.5f; setTextColor(ContextCompat.getColor(ctx, R.color.faint))
            setPadding(0, Ui.dp(ctx, 2), 0, 0)
        })
        val sw = SwitchCompat(ctx).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, v -> onChange(v) }
        }
        row.addView(col); row.addView(sw)
        return row
    }

    fun rowInputs(ctx: Context, leftLabel: String, leftView: View, rightLabel: String, rightView: View): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(ctx, 6)
            }
        }
        val l = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        l.addView(TextView(ctx).apply {
            text = leftLabel; textSize = 10.5f; letterSpacing = 0.08f; includeFontPadding = false
            typeface = ResourcesCompat.getFont(ctx, R.font.mono_medium)
            setTextColor(ContextCompat.getColor(ctx, R.color.faint))
        })
        leftView.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(ctx, 6) }
        l.addView(leftView)
        val r = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = Ui.dp(ctx, 12) }
        }
        r.addView(TextView(ctx).apply {
            text = rightLabel; textSize = 10.5f; letterSpacing = 0.08f; includeFontPadding = false
            typeface = ResourcesCompat.getFont(ctx, R.font.mono_medium)
            setTextColor(ContextCompat.getColor(ctx, R.color.faint))
        })
        rightView.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(ctx, 6) }
        r.addView(rightView)
        row.addView(l); row.addView(r)
        return row
    }

    fun timeButton(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 15f
        typeface = ResourcesCompat.getFont(ctx, R.font.mono_medium)
        setTextColor(ContextCompat.getColor(ctx, R.color.cyan))
        gravity = Gravity.CENTER
        setBackgroundResource(R.drawable.bg_input)
        setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 12))
        isClickable = true; isFocusable = true
    }
}