package com.olerast.suflyor.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.os.SystemClock
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.GestureDetector
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.graphics.withSave
import com.olerast.suflyor.script.ScriptModel
import kotlin.math.abs
import kotlin.math.exp

/** Positive wheel values scroll up. A vertical mirror reverses the canvas, just as for drags. */
internal fun wheelDeltaPx(vertical: Float, factor: Float, mirrorY: Boolean): Float =
    if (mirrorY) vertical * factor else -vertical * factor

/** Keep the last line visible even when a wheel or drag moves more than a screen at once. */
internal fun manualScrollPosition(current: Float, delta: Float, lastLineTop: Int): Float =
    if (delta.isFinite()) (current + delta).coerceIn(0f, lastLineTop.toFloat()) else current

/**
 * Teleprompter text. Progress is shown by lines, not words: lines already read are dimmed, the current line stays
 * bright with an accent mark and sits on the reading line (smooth scrolling). Word-level highlighting is optional —
 * with ~0.5 s of recognition latency it tends to look "behind" the voice.
 * Tap a word to jump there. Drag or scroll the mouse wheel to look around until following resumes.
 */
class PrompterView(context: Context) : View(context) {
    private val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
    private val markRect = RectF()
    private var model: ScriptModel = ScriptModel.EMPTY
    private var text = SpannableString("")
    private var layout: StaticLayout? = null

    private val spokenSpan = ForegroundColorSpan(Color.argb(95, 255, 255, 255))
    private val nextSpan = BackgroundColorSpan(Color.argb(120, 255, 176, 32))
    private val noteColor = Color.argb(170, 140, 200, 255)

    /** Lines of already-read text kept visible above the reading line. */
    var linesAbove: Float = 0f
        set(v) {
            if (field == v) return
            field = v
            applyProgress(false)
        }

    /** Line spacing multiplier (1.0 to 1.6), set from the settings. */
    var lineSpacing: Float = 1.12f
        set(v) {
            if (field == v) return
            field = v
            rebuildLayout()
            invalidate()
        }

    var wordHighlight = false
        set(v) {
            if (field == v) return
            field = v
            applyProgress(false)
        }

    var onWordTap: ((tokenIndex: Int) -> Unit)? = null

    /** For teleprompter glass: the reflection reads correctly when the screen shows the text mirrored. */
    var mirrorX = false
        set(v) {
            if (field == v) return
            field = v
            invalidate()
        }
    var mirrorY = false
        set(v) {
            if (field == v) return
            field = v
            invalidate()
        }

    private var nextToken = 0
    private var currentLine = 0
    private var posY = 0f
    private var targetY = 0f
    private var lastFrame = 0L
    private var manualUntil = 0L

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    fun setTextSizeSp(sp: Float) {
        val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
        if (px == paint.textSize && layout != null) return
        paint.textSize = px
        rebuildLayout()
    }

    val lineHeightPx: Int get() = (paint.fontMetricsInt.let { it.descent - it.ascent } * lineSpacing).toInt()

    /** Padding changes the width available for text: re-wrap, not just shift the canvas. */
    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        if (left == paddingLeft && top == paddingTop && right == paddingRight && bottom == paddingBottom) return
        super.setPadding(left, top, right, bottom)
        rebuildLayout()
    }

    fun setScript(m: ScriptModel) {
        model = m
        text = SpannableString(m.displayText)
        for (r in m.emphasis) {
            if (r.first < 0 || r.last >= text.length) continue
            text.setSpan(StyleSpan(Typeface.BOLD), r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        for (r in m.notes) {
            if (r.first < 0 || r.last >= text.length) continue
            text.setSpan(ForegroundColorSpan(noteColor), r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(StyleSpan(Typeface.ITALIC), r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        nextToken = 0
        manualUntil = 0L
        rebuildLayout()
        posY = targetY
    }

    fun setProgress(nextTokenIndex: Int, animate: Boolean = true) {
        if (nextTokenIndex == nextToken && layout != null) return
        nextToken = nextTokenIndex
        applyProgress(animate)
    }

    private fun applyProgress(animate: Boolean) {
        val l = layout ?: return
        val tokens = model.tokens
        text.removeSpan(spokenSpan)
        text.removeSpan(nextSpan)
        val atEnd = nextToken >= tokens.size
        currentLine = if (atEnd) l.lineCount - 1 else l.getLineForOffset(tokens[nextToken].start)
        val dimEnd = if (atEnd) text.length else l.getLineStart(currentLine)
        if (dimEnd > 0) text.setSpan(spokenSpan, 0, dimEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (wordHighlight && !atEnd) {
            val t = tokens[nextToken]
            text.setSpan(nextSpan, t.start, t.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        targetY = (l.getLineTop(currentLine.coerceAtLeast(0)) - linesAbove * lineHeightPx).coerceAtLeast(0f)
        if (!animate) posY = targetY
        invalidate()
    }

    /** Left edge of the text: the left padding, shrunk together with the right one when they leave too little room. */
    private var textLeft = 0

    private fun rebuildLayout() {
        // Margins are the user's choice (up to 200 dp each); together they may take at most two thirds of the width,
        // or the text would vanish in a narrow window.
        val sides = paddingLeft + paddingRight
        val maxSides = width - width / 3
        val scale = if (sides > maxSides && sides > 0) maxSides.toFloat() / sides else 1f
        textLeft = (paddingLeft * scale).toInt()
        val w = width - textLeft - (paddingRight * scale).toInt()
        if (w <= 0) {
            layout = null
            return
        }
        layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, w)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, lineSpacing)
            .setIncludePad(false)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
            .build()
        applyProgress(false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildLayout()
    }

    override fun onDraw(canvas: Canvas) {
        val l = layout ?: return
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 16L else (now - lastFrame).coerceIn(1L, 100L)
        lastFrame = now
        if (now >= manualUntil) {
            val k = 1f - exp(-dt / SMOOTH_MS)
            posY += (targetY - posY) * k
            if (abs(targetY - posY) < 0.5f) posY = targetY
        }
        // The view's size, read out here: inside withSave, width and height would be the Canvas's.
        val w = width
        val h = height
        canvas.withSave {
            if (mirrorX || mirrorY) canvas.scale(if (mirrorX) -1f else 1f, if (mirrorY) -1f else 1f, w / 2f, h / 2f)
            canvas.clipRect(0, 0, w, h)
            canvas.translate(textLeft.toFloat(), paddingTop - posY)
            if (model.tokens.isNotEmpty() && nextToken < model.tokens.size) {
                val top = l.getLineTop(currentLine).toFloat()
                // Not getLineBottom: it includes the line spacing on every line but the last.
                val bottom = top + paint.fontMetricsInt.let { it.descent - it.ascent }
                // The bar stands where the line starts: on the right for Hebrew and other right-to-left text.
                val rtl = l.getParagraphDirection(currentLine) == android.text.Layout.DIR_RIGHT_TO_LEFT
                val x = if (rtl) l.width + dp(9f) - dp(3.5f) else -dp(9f)
                markRect.set(x, top + dp(3f), x + dp(3.5f), bottom - dp(1f))
                canvas.drawRoundRect(markRect, dp(2f), dp(2f), markPaint)
            }
            l.draw(canvas)
        }
        if (posY != targetY || now < manualUntil) postInvalidateOnAnimation() else lastFrame = 0L
    }

    private fun scrollManually(dy: Float): Boolean {
        val l = layout ?: return false
        val next = manualScrollPosition(posY, dy, l.getLineTop(l.lineCount - 1))
        if (next == posY) return false
        posY = next
        manualUntil = SystemClock.uptimeMillis() + MANUAL_HOLD_MS
        invalidate()
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL && event.isFromSource(InputDevice.SOURCE_CLASS_POINTER)) {
            val axis = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            val factor = ViewConfiguration.get(context).scaledVerticalScrollFactor
            if (scrollManually(wheelDeltaPx(axis, factor, mirrorY))) return true
        }
        return super.onGenericMotionEvent(event)
    }

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float) = scrollManually(dy)

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val l = layout ?: return false
            val y = (e.y - paddingTop + posY).toInt()
            val line = l.getLineForVertical(y)
            val offset = l.getOffsetForHorizontal(line, e.x - textLeft)
            // The word under the finger, staying on the tapped line: the end of a word or the empty space to the
            // right of a line must not select the next word or line.
            val ls = l.getLineStart(line)
            val le = l.getLineEnd(line)
            val tokens = model.tokens
            val onLine = tokens.indices.filter { tokens[it].start in ls until le }
            val idx = onLine.lastOrNull { tokens[it].start <= offset } ?: onLine.firstOrNull()
                ?: tokens.indexOfFirst { it.end > offset }
            if (idx >= 0) {
                manualUntil = 0L
                onWordTap?.invoke(idx)
            }
            return true
        }
    })

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!mirrorX && !mirrorY) return gestures.onTouchEvent(event) || super.onTouchEvent(event)
        // Taps and drags land on the mirrored picture: map them back onto the text as it is laid out.
        val e = MotionEvent.obtain(event)
        e.setLocation(if (mirrorX) width - event.x else event.x, if (mirrorY) height - event.y else event.y)
        val handled = gestures.onTouchEvent(e)
        e.recycle()
        return handled || super.onTouchEvent(event)
    }

    companion object {
        const val SMOOTH_MS = 150f
        const val MANUAL_HOLD_MS = 3000L
        val ACCENT: Int = Color.rgb(255, 176, 32)
    }
}
