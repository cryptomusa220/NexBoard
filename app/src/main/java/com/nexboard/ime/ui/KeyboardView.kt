package com.nexboard.ime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.nexboard.ime.theme.KeyboardTheme

enum class KeyboardMode {
    LETTERS,
    SYMBOLS_1,
    SYMBOLS_2
}

data class KeySpec(
    val label: String,
    val code: String,
    val weight: Float = 1f,
    val isSpecial: Boolean = false,
    val isAction: Boolean = false
)

/**
 * Custom Gboard-inspired keyboard view with Material 3 rounded keys,
 * floating key-press popup preview, optional number row, long-press backspace repeat,
 * and seamless English / abc->বাংলা indicator on the spacebar.
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface OnKeyActionListener {
        fun onTextKey(text: String)
        fun onBackspace()
        fun onSpace()
        fun onEnter()
        fun onSwitchLanguage()
    }

    var listener: OnKeyActionListener? = null
    var hapticEnabled: Boolean = true
    var showNumberRow: Boolean = true
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }
    var isBanglaPhonetic: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private var theme: KeyboardTheme = KeyboardTheme.ALL.first()
    private var mode: KeyboardMode = KeyboardMode.LETTERS
    private var shiftState: Int = 0 // 0=off, 1=shifted, 2=caps lock

    private data class KeyRect(val spec: KeySpec, val rect: RectF)
    private val keyRects = mutableListOf<KeyRect>()
    private var pressedKey: KeyRect? = null

    private val handler = Handler(Looper.getMainLooper())
    private val backspaceRepeater = object : Runnable {
        override fun run() {
            if (pressedKey?.spec?.code == CODE_BACKSPACE) {
                listener?.onBackspace()
                handler.postDelayed(this, 65L)
            }
        }
    }

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val popupPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val density = resources.displayMetrics.density

    fun applyTheme(newTheme: KeyboardTheme) {
        theme = newTheme
        invalidate()
    }

    fun resetShiftIfSingle() {
        if (shiftState == 1) {
            shiftState = 0
            invalidate()
        }
    }

    private fun currentRows(): List<List<KeySpec>> {
        val rows = mutableListOf<List<KeySpec>>()
        if (showNumberRow && mode == KeyboardMode.LETTERS) {
            rows.add(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map {
                KeySpec(it, it, weight = 1f)
            })
        }

        when (mode) {
            KeyboardMode.LETTERS -> {
                val r1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
                val r2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
                val r3 = listOf("z", "x", "c", "v", "b", "n", "m")
                val upper = shiftState > 0
                rows.add(r1.map { ch ->
                    val lbl = if (upper) ch.uppercase() else ch
                    KeySpec(lbl, lbl)
                })
                rows.add(r2.map { ch ->
                    val lbl = if (upper) ch.uppercase() else ch
                    KeySpec(lbl, lbl)
                })
                rows.add(buildList {
                    val shiftLabel = when (shiftState) {
                        2 -> "⇪"
                        1 -> "⬆"
                        else -> "⇧"
                    }
                    add(KeySpec(shiftLabel, CODE_SHIFT, weight = 1.45f, isSpecial = true))
                    r3.forEach { ch ->
                        val lbl = if (upper) ch.uppercase() else ch
                        add(KeySpec(lbl, lbl))
                    }
                    add(KeySpec("⌫", CODE_BACKSPACE, weight = 1.45f, isSpecial = true))
                })
                val spaceLabel = if (isBanglaPhonetic) "abc → বাংলা" else "English"
                rows.add(listOf(
                    KeySpec("?123", CODE_SYM1, weight = 1.4f, isSpecial = true),
                    KeySpec(",", ",", weight = 0.9f, isSpecial = true),
                    KeySpec("🌐", CODE_LANG, weight = 1.0f, isSpecial = true),
                    KeySpec(spaceLabel, CODE_SPACE, weight = 4.2f),
                    KeySpec(".", ".", weight = 0.9f, isSpecial = true),
                    KeySpec("↵", CODE_ENTER, weight = 1.6f, isAction = true)
                ))
            }

            KeyboardMode.SYMBOLS_1 -> {
                rows.add(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { KeySpec(it, it) })
                rows.add(listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/").map { KeySpec(it, it) })
                rows.add(buildList {
                    add(KeySpec("=<", CODE_SYM2, weight = 1.45f, isSpecial = true))
                    listOf("*", "\"", "'", ":", ";", "!", "?").forEach { add(KeySpec(it, it)) }
                    add(KeySpec("⌫", CODE_BACKSPACE, weight = 1.45f, isSpecial = true))
                })
                rows.add(listOf(
                    KeySpec("ABC", CODE_ABC, weight = 1.5f, isSpecial = true),
                    KeySpec(",", ",", weight = 0.9f, isSpecial = true),
                    KeySpec("।", "।", weight = 1.0f, isSpecial = true),
                    KeySpec("Space", CODE_SPACE, weight = 4.1f),
                    KeySpec(".", ".", weight = 0.9f, isSpecial = true),
                    KeySpec("↵", CODE_ENTER, weight = 1.6f, isAction = true)
                ))
            }

            KeyboardMode.SYMBOLS_2 -> {
                rows.add(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "৳").map { KeySpec(it, it) })
                rows.add(listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}", "\\").map { KeySpec(it, it) })
                rows.add(buildList {
                    add(KeySpec("?123", CODE_SYM1, weight = 1.45f, isSpecial = true))
                    listOf("%", "©", "®", "™", "✓", "[", "]").forEach { add(KeySpec(it, it)) }
                    add(KeySpec("⌫", CODE_BACKSPACE, weight = 1.45f, isSpecial = true))
                })
                rows.add(listOf(
                    KeySpec("ABC", CODE_ABC, weight = 1.5f, isSpecial = true),
                    KeySpec("<", "<", weight = 0.9f, isSpecial = true),
                    KeySpec(">", ">", weight = 1.0f, isSpecial = true),
                    KeySpec("Space", CODE_SPACE, weight = 4.1f),
                    KeySpec(".", ".", weight = 0.9f, isSpecial = true),
                    KeySpec("↵", CODE_ENTER, weight = 1.6f, isAction = true)
                ))
            }
        }
        return rows
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val rowCount = if (showNumberRow && mode == KeyboardMode.LETTERS) 5 else 4
        val rowHeightPx = (if (rowCount == 5) 47f else 54f) * density
        val totalHeight = (rowCount * rowHeightPx + 12f * density).toInt()
        setMeasuredDimension(width, totalHeight)
    }

    private fun layoutKeys() {
        keyRects.clear()
        val rows = currentRows()
        val totalW = width.toFloat()
        val totalH = height.toFloat()
        if (totalW <= 0f || totalH <= 0f || rows.isEmpty()) return

        val sidePad = 4f * density
        val keyGapX = 4.5f * density
        val keyGapY = 6.5f * density
        val topPad = 4f * density
        val bottomPad = 4f * density
        val rowH = (totalH - topPad - bottomPad - keyGapY * (rows.size - 1)) / rows.size

        rows.forEachIndexed { rIdx, row ->
            val sumWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            val isStaggeredRow = (mode == KeyboardMode.LETTERS && row.size == 9)
            val rowPad = if (isStaggeredRow) sidePad + totalW * 0.045f else sidePad
            val usableW = totalW - rowPad * 2 - keyGapX * (row.size - 1)
            val top = topPad + rIdx * (rowH + keyGapY)
            var x = rowPad

            row.forEach { spec ->
                val kw = usableW * (spec.weight / sumWeight)
                keyRects.add(KeyRect(spec, RectF(x, top, x + kw, top + rowH)))
                x += kw + keyGapX
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        layoutKeys()
        canvas.drawColor(theme.keyboardBg)

        val cornerR = 7.5f * density
        val shadowOffset = 1.4f * density

        for (kr in keyRects) {
            val isPressed = (pressedKey?.spec == kr.spec && pressedKey?.rect == kr.rect)
            val bg = when {
                kr.spec.isAction -> theme.actionKeyBg
                isPressed -> theme.keyPressedBg
                kr.spec.isSpecial -> theme.specialKeyBg
                else -> theme.keyBg
            }

            // Subtle Gboard bottom key shadow
            shadowPaint.color = theme.keyShadow
            canvas.drawRoundRect(
                kr.rect.left,
                kr.rect.top + shadowOffset,
                kr.rect.right,
                kr.rect.bottom + shadowOffset,
                cornerR,
                cornerR,
                shadowPaint
            )

            keyPaint.color = bg
            canvas.drawRoundRect(kr.rect, cornerR, cornerR, keyPaint)

            textPaint.color = when {
                kr.spec.isAction -> theme.actionKeyText
                kr.spec.isSpecial -> theme.specialKeyText
                else -> theme.keyText
            }
            textPaint.textSize = when {
                kr.spec.code == CODE_SPACE -> 13f * density
                kr.spec.label.length >= 3 -> 13.5f * density
                else -> 19f * density
            }
            textPaint.isFakeBoldText = kr.spec.isAction || kr.spec.code == CODE_SPACE

            val fm = textPaint.fontMetrics
            val textY = kr.rect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(kr.spec.label, kr.rect.centerX(), textY, textPaint)
        }

        // Floating key preview bubble for normal letter/symbol keys
        pressedKey?.let { pk ->
            if (!pk.spec.isSpecial && !pk.spec.isAction && pk.spec.code != CODE_SPACE) {
                val pw = pk.rect.width() * 1.25f
                val ph = pk.rect.height() * 1.15f
                val left = (pk.rect.centerX() - pw / 2f).coerceIn(4f, width - pw - 4f)
                val top = (pk.rect.top - ph - 6f * density).coerceAtLeast(2f)
                val popupRect = RectF(left, top, left + pw, top + ph)

                popupPaint.color = theme.keyPressedBg
                canvas.drawRoundRect(popupRect, 10f * density, 10f * density, popupPaint)

                popupTextPaint.color = theme.keyText
                popupTextPaint.textSize = 24f * density
                val fm = popupTextPaint.fontMetrics
                val ty = popupRect.centerY() - (fm.ascent + fm.descent) / 2f
                canvas.drawText(pk.spec.label, popupRect.centerX(), ty, popupTextPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = findKeyAt(event.x, event.y)
                pressedKey = hit
                if (hit != null) {
                    if (hapticEnabled) {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                    if (hit.spec.code == CODE_BACKSPACE) {
                        handler.removeCallbacks(backspaceRepeater)
                        handler.postDelayed(backspaceRepeater, 380L)
                    }
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val hit = findKeyAt(event.x, event.y)
                if (hit?.spec != pressedKey?.spec) {
                    handler.removeCallbacks(backspaceRepeater)
                    pressedKey = hit
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(backspaceRepeater)
                val hit = pressedKey
                pressedKey = null
                invalidate()
                if (hit != null) handleKeyCommit(hit.spec)
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(backspaceRepeater)
                pressedKey = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun findKeyAt(x: Float, y: Float): KeyRect? {
        return keyRects.firstOrNull { it.rect.contains(x, y) }
    }

    private fun handleKeyCommit(spec: KeySpec) {
        when (spec.code) {
            CODE_SHIFT -> {
                shiftState = (shiftState + 1) % 3
                invalidate()
            }
            CODE_BACKSPACE -> listener?.onBackspace()
            CODE_SPACE -> listener?.onSpace()
            CODE_ENTER -> listener?.onEnter()
            CODE_LANG -> listener?.onSwitchLanguage()
            CODE_SYM1 -> {
                mode = KeyboardMode.SYMBOLS_1
                requestLayout()
                invalidate()
            }
            CODE_SYM2 -> {
                mode = KeyboardMode.SYMBOLS_2
                requestLayout()
                invalidate()
            }
            CODE_ABC -> {
                mode = KeyboardMode.LETTERS
                requestLayout()
                invalidate()
            }
            else -> {
                listener?.onTextKey(spec.code)
                resetShiftIfSingle()
            }
        }
    }

    companion object {
        private const val CODE_SHIFT = "__SHIFT__"
        private const val CODE_BACKSPACE = "__BACKSPACE__"
        private const val CODE_SPACE = "__SPACE__"
        private const val CODE_ENTER = "__ENTER__"
        private const val CODE_LANG = "__LANG__"
        private const val CODE_SYM1 = "__SYM1__"
        private const val CODE_SYM2 = "__SYM2__"
        private const val CODE_ABC = "__ABC__"
    }
}
