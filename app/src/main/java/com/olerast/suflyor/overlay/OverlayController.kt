package com.olerast.suflyor.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.Surface
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.StringRes
import java.util.Locale
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.diag.DiagLog
import com.olerast.suflyor.script.ScriptSection
import com.olerast.suflyor.session.SessionEngine
import com.olerast.suflyor.ui.label
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The floating prompter. In portrait it hangs from the top edge: text right under the front camera, controls below.
 * Held sideways, it moves next to the lens and turns its text (camera apps keep their screen in portrait).
 * "Lock" lets touches pass through to the camera app; a small button next to the window unlocks it.
 * Hosted by the accessibility service (TYPE_ACCESSIBILITY_OVERLAY) or by the app (TYPE_APPLICATION_OVERLAY).
 */
class OverlayController(private val context: Context, private val windowType: Int) {
    /** Where the lens is and how the content must be turned. */
    private enum class Placement {
        PORTRAIT,

        /** Screen stays portrait, phone turned counter-clockwise: lens on the left, content turned +90°. */
        TURNED_LEFT,

        /** Screen stays portrait, phone turned clockwise: lens on the right, content turned −90°. */
        TURNED_RIGHT,

        /** The screen itself rotated to landscape, lens on the left / right edge. */
        SIDE_LEFT,
        SIDE_RIGHT,
    }

    private val app = App.instance
    private val wm = context.getSystemService(WindowManager::class.java)
    private val displays = context.getSystemService(DisplayManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var frame: RotatedFrame? = null
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var panel: LinearLayout
    private lateinit var topSpacer: View
    private lateinit var prompter: PrompterView
    private lateinit var countdown: TextView
    private lateinit var controls: LinearLayout
    private lateinit var statusDot: View
    private lateinit var statusText: TextView
    private lateinit var level: LevelBar
    private lateinit var diag: TextView
    private lateinit var grabber: FrameLayout
    private lateinit var pauseBtn: ImageView
    private lateinit var modeBtn: ImageView

    /** "Aa" opens the window's view options beneath the buttons. */
    private lateinit var tuneRow: View
    private val tuneValues = ArrayList<() -> Unit>()
    private lateinit var mirrorButton: TextView
    private var mirrorJob: Job? = null

    /** "Lines" means nothing sideways, where the text fills the window's height: there the same place holds "Width". */
    private var linesGroup: View? = null
    private var widthGroup: View? = null
    /** "2/5 Title" with its filmed mark, only for a script with sections; a tap on the title opens their list. */
    private lateinit var sectionBar: LinearLayout
    private lateinit var sectionTitle: TextView
    private lateinit var sectionMark: ImageView
    private lateinit var sectionList: ScrollView
    private lateinit var background: GradientDrawable

    private var bubble: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var locked = false

    private var placement = Placement.PORTRAIT
    private var physical = 0
    private var pendingPhysical = 0
    private var pendingSince = 0L
    private var orientationListener: OrientationEventListener? = null
    private var fontSp = app.settings.fontSp
    private var portraitY = app.settings.overlayY.coerceAtLeast(0)
    private var safeTop = 0
    private var lastScript: Any? = null

    val isShowing: Boolean get() = frame != null

    private val listener: (SessionEngine.State) -> Unit = { render(it) }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) relayoutIfNeeded()
        }
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (frame != null) return
        safeTop = dp(28)

        topSpacer = View(context)
        prompter = PrompterView(context).apply {
            setTextSizeSp(fontSp.toFloat())
            linesAbove = 0f
            wordHighlight = app.settings.wordHighlight
            lineSpacing = app.settings.lineSpacingPct / 100f
            onWordTap = { app.engine.jumpToToken(it) }
        }
        countdown = TextView(context).apply {
            setTextColor(PrompterView.ACCENT)
            textSize = 64f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            visibility = View.GONE
            // The window takes no focus over the camera app: without this TalkBack never says the numbers.
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val textBox = FrameLayout(context).apply {
            addView(prompter, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(countdown, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }

        statusDot = View(context).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL } }
        statusText = TextView(context).apply {
            setTextColor(Color.argb(200, 255, 255, 255))
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(6), 0, dp(4), 0)
            // A change such as "mic busy" must reach TalkBack users while focus stays in the camera app.
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        level = LevelBar(context)
        pauseBtn = icon(R.drawable.ic_pause, R.string.common_cd_pause) { app.engine.togglePause() }
        modeBtn = icon(R.drawable.ic_mic, R.string.common_cd_scroll_mode) {
            app.engine.setScroll(app.engine.state.scroll.next())
        }
        val status = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(statusDot, LinearLayout.LayoutParams(dp(8), dp(8)))
                addView(statusText)
            })
            addView(level, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(3)).apply { topMargin = dp(4) })
        }
        val playback = listOf(
            icon(R.drawable.ic_up, R.string.common_cd_line_back) { app.engine.stepLine(-1) },
            pauseBtn,
            icon(R.drawable.ic_down, R.string.common_cd_line_forward) { app.engine.stepLine(1) },
        )
        val options = listOf(
            modeBtn,
            textButton("Aa", R.string.overlay_cd_tune) { setTuneOpen(tuneRow.visibility != View.VISIBLE) },
            icon(R.drawable.ic_lock, R.string.overlay_cd_lock) { setLocked(true) },
        )
        val buttons = LinearLayout(context).apply {
            (playback + options).forEach { addView(it) }
        }
        val strip = HorizontalScrollView(context).apply {
            addView(buttons)
            isScrollbarFadingEnabled = false
        }
        var showingOptions = false
        lateinit var more: ImageView
        fun showPage(compact: Boolean, expanded: Boolean) {
            showingOptions = compact && expanded
            playback.forEach { it.isVisible = !showingOptions }
            options.forEach { it.isVisible = !compact || showingOptions }
            more.isVisible = compact
            more.setImageResource(if (showingOptions) R.drawable.ic_back else R.drawable.ic_more)
            more.contentDescription = context.getString(if (showingOptions) R.string.common_cd_back else R.string.settings_title)
            strip.scrollTo(0, 0)
        }
        more = icon(R.drawable.ic_more, R.string.settings_title) { showPage(true, !showingOptions) }
        controls = object : LinearLayout(context) {
            private var compact: Boolean? = null

            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val available = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
                val layout = overlayButtons(available, dp(48), dp(64))
                if (compact != layout.compact) {
                    compact = layout.compact
                    showPage(layout.compact, false)
                }
                strip.layoutParams.width = layout.stripWidth
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            }
        }.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(2), 0)
            addView(status, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(strip, LinearLayout.LayoutParams(0, dp(48)))
            addView(more)
            addView(icon(R.drawable.ic_close, R.string.overlay_cd_close) { OverlayHost.stopSession(context) })
        }
        buildSections()
        tuneRow = buildTuneRow()
        diag = TextView(context).apply {
            setTextColor(Color.argb(190, 170, 240, 190))
            textSize = 10f
            maxLines = 3
            setPadding(dp(16), 0, dp(12), dp(2))
            visibility = if (app.settings.showDiagnostics) View.VISIBLE else View.GONE
        }
        grabber = FrameLayout(context).apply {
            addView(View(context).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(2).toFloat()
                    setColor(Color.argb(110, 255, 255, 255))
                }
            }, FrameLayout.LayoutParams(dp(40), dp(4), Gravity.CENTER))
        }

        background = GradientDrawable().apply { setColor(Color.argb(app.settings.overlayAlpha * 255 / 100, 8, 8, 10)) }
        panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            this.background = this@OverlayController.background
            addView(topSpacer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0))
            addView(textBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, prompterHeight()))
            addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))
            addView(sectionBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40)))
            addView(sectionList, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(tuneRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(diag, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(grabber, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(14)))
        }
        val root = RotatedFrame(context).apply {
            addView(panel, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = cutoutMode()
        }
        frame = root
        // Android 10 has no currentWindowMetrics. The overlay gets its own insets on attachment.
        if (Build.VERSION.SDK_INT >= 30) {
            val insets = wm.currentWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout() or WindowInsets.Type.statusBars())
            updateSafeTop(insets.top, insets.left, insets.right)
        } else {
            ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
                val bars = insets.getInsetsIgnoringVisibility(
                    WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.statusBars(),
                )
                if (updateSafeTop(bars.top, bars.left, bars.right)) applyPlacement()
                insets
            }
        }
        placement = computePlacement()
        applyPlacement()

        var downY = 0f
        var startY = 0
        grabber.setOnTouchListener { _, e ->
            if (placement != Placement.PORTRAIT) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = e.rawY
                    startY = portraitY
                }
                MotionEvent.ACTION_MOVE -> {
                    portraitY = (startY + (e.rawY - downY)).toInt().coerceIn(0, context.resources.displayMetrics.heightPixels / 2)
                    applyPlacement()
                    frame?.let { wm.updateViewLayout(it, params) }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> app.settings.overlayY = portraitY
            }
            true
        }

        wm.addView(root, params)
        mirrorJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            app.settings.mirrorMode.collect { mode ->
                prompter.mirrorX = mode.x
                prompter.mirrorY = mode.y
                val label = context.getString(mode.label)
                mirrorButton.text = label
                mirrorButton.setTextColor(if (mode == MirrorMode.OFF) Color.WHITE else PrompterView.ACCENT)
                ViewCompat.setStateDescription(mirrorButton, label)
            }
        }
        prompter.setScript(app.scripts.model)
        lastScript = app.scripts.model
        app.engine.addListener(listener)
        displays.registerDisplayListener(displayListener, handler)
        if (app.settings.autoRotate) startOrientationTracking()
    }

    fun hide() {
        app.engine.removeListener(listener)
        mirrorJob?.cancel()
        mirrorJob = null
        orientationListener?.disable()
        orientationListener = null
        runCatching { displays.unregisterDisplayListener(displayListener) }
        hideBubble()
        frame?.let { runCatching { wm.removeView(it) } }
        frame = null
    }

    // ---- placement ----------------------------------------------------------------------------------------------

    private fun startOrientationTracking() {
        orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(deg: Int) {
                if (deg == ORIENTATION_UNKNOWN) return
                val snapped = when {
                    deg >= 330 || deg <= 30 -> 0
                    deg in 60..120 -> 90
                    deg in 240..300 -> 270
                    deg in 150..210 -> 180
                    else -> return
                }
                val now = SystemClock.uptimeMillis()
                if (snapped != pendingPhysical) {
                    pendingPhysical = snapped
                    pendingSince = now
                }
                if (snapped != physical && now - pendingSince >= 700) {
                    physical = snapped
                    relayoutIfNeeded()
                }
            }
        }.also { if (it.canDetectOrientation()) it.enable() }
    }

    private fun computePlacement(): Placement {
        val rotation = displays.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        return when {
            rotation == Surface.ROTATION_90 -> Placement.SIDE_LEFT
            rotation == Surface.ROTATION_270 -> Placement.SIDE_RIGHT
            physical == 270 -> Placement.TURNED_LEFT
            physical == 90 -> Placement.TURNED_RIGHT
            else -> Placement.PORTRAIT
        }
    }

    private fun relayoutIfNeeded() {
        val root = frame ?: return
        val next = computePlacement()
        if (next == placement) return
        placement = next
        DiagLog.i("Window: ${describe(next)}")
        applyPlacement()
        wm.updateViewLayout(root, params)
        if (locked) positionBubble()
    }

    private fun describe(p: Placement) = when (p) {
        Placement.PORTRAIT -> "portrait, text under the camera"
        Placement.TURNED_LEFT, Placement.TURNED_RIGHT -> "phone sideways, camera screen portrait — text turned toward the lens"
        Placement.SIDE_LEFT, Placement.SIDE_RIGHT -> "landscape screen — window next to the lens"
    }

    /** Window size and position, content rotation, paddings that keep text clear of the camera cut-out. */
    private fun applyPlacement() {
        val root = frame ?: return
        val bounds = if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds else null
        val screenW = bounds?.width() ?: context.resources.displayMetrics.widthPixels
        val screenH = bounds?.height() ?: context.resources.displayMetrics.heightPixels
        val r = dp(22).toFloat()
        val textBox = prompter.parent as View
        val portrait = placement == Placement.PORTRAIT
        val basePadStart = dp(app.settings.overlayPadStartDp)
        val basePadEnd = dp(app.settings.overlayPadEndDp)

        root.angle = when (placement) {
            Placement.TURNED_LEFT -> 90
            Placement.TURNED_RIGHT -> -90
            else -> 0
        }
        panel.layoutParams = panel.layoutParams.apply {
            width = android.view.ViewGroup.LayoutParams.MATCH_PARENT
            height = if (portrait) android.view.ViewGroup.LayoutParams.WRAP_CONTENT else android.view.ViewGroup.LayoutParams.MATCH_PARENT
        }
        textBox.layoutParams = (textBox.layoutParams as LinearLayout.LayoutParams).apply {
            if (portrait) {
                height = prompterHeight()
                weight = 0f
            } else {
                height = 0
                weight = 1f
            }
        }
        grabber.visibility = if (portrait && !locked) View.VISIBLE else View.GONE
        linesGroup?.visibility = if (portrait) View.VISIBLE else View.GONE
        widthGroup?.visibility = if (portrait) View.GONE else View.VISIBLE
        val sideFraction = app.settings.overlaySideWidthPct.coerceIn(MIN_SIDE_WIDTH_PCT, MAX_SIDE_WIDTH_PCT) / 100f
        panel.setPadding(0, 0, 0, 0)
        prompter.setPadding(basePadStart, dp(4), basePadEnd, dp(2))
        topSpacer.layoutParams = topSpacer.layoutParams.apply { height = 0 }

        when (placement) {
            Placement.PORTRAIT -> {
                params.width = WindowManager.LayoutParams.MATCH_PARENT
                params.height = WindowManager.LayoutParams.WRAP_CONTENT
                params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                params.x = 0
                params.y = portraitY
                topSpacer.layoutParams = topSpacer.layoutParams.apply { height = (safeTop - params.y).coerceAtLeast(0) }
                val top = if (params.y == 0) 0f else r
                background.cornerRadii = floatArrayOf(top, top, top, top, r, r, r, r)
            }
            Placement.TURNED_LEFT, Placement.TURNED_RIGHT -> {
                params.width = WindowManager.LayoutParams.MATCH_PARENT
                // The content is turned: the window's height is the length of a text line.
                params.height = (screenH * sideFraction).toInt()
                params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                params.x = 0
                params.y = 0
                // The lens is at the screen's top edge = the start (left) or the end (right) of every text line.
                if (placement == Placement.TURNED_LEFT) {
                    prompter.setPadding(basePadStart + safeTop, dp(6), basePadEnd, dp(4))
                    background.cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
                } else {
                    prompter.setPadding(basePadStart, dp(6), basePadEnd + safeTop, dp(4))
                    background.cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
                }
            }
            Placement.SIDE_LEFT, Placement.SIDE_RIGHT -> {
                params.width = (screenW * sideFraction).toInt()
                params.height = WindowManager.LayoutParams.MATCH_PARENT
                params.x = 0
                params.y = 0
                val cut = sideCutout()
                if (placement == Placement.SIDE_LEFT) {
                    params.gravity = Gravity.TOP or Gravity.LEFT
                    panel.setPadding(cut, 0, 0, 0)
                    background.cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
                } else {
                    params.gravity = Gravity.TOP or Gravity.RIGHT
                    panel.setPadding(0, 0, cut, 0)
                    background.cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
                }
            }
        }
        panel.requestLayout()
    }

    private fun updateSafeTop(top: Int, left: Int, right: Int): Boolean {
        val inset = maxOf(top, left, right)
        if (inset <= 0 || inset == safeTop) return false
        safeTop = inset
        return true
    }

    private fun sideCutout(): Int {
        if (Build.VERSION.SDK_INT >= 30) {
            val insets = wm.currentWindowMetrics.windowInsets.getInsets(WindowInsets.Type.displayCutout())
            return maxOf(insets.left, insets.right)
        }
        return 0
    }

    // ---- lock ---------------------------------------------------------------------------------------------------

    private fun setLocked(value: Boolean) {
        val root = frame ?: return
        locked = value
        controls.visibility = if (value) View.GONE else View.VISIBLE
        if (value) tuneRow.visibility = View.GONE
        sectionList.visibility = View.GONE
        renderSection(app.engine.state)
        grabber.visibility = if (!value && placement == Placement.PORTRAIT) View.VISIBLE else View.GONE
        params.flags = if (value) {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        // Plain overlays let touches through only when at most 80% opaque (Android 12+); accessibility ones always.
        if (windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) params.alpha = if (value) 0.8f else 1f
        wm.updateViewLayout(root, params)
        if (value) showBubble() else hideBubble()
        DiagLog.i(if (value) "Window locked: touches pass to the camera app" else "Window accepts touches again")
    }

    private fun showBubble() {
        if (bubble != null) return
        val size = dp(44)
        val view = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(200, 8, 8, 10))
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_lock_open)
                imageTintList = ColorStateList.valueOf(PrompterView.ACCENT)
                contentDescription = context.getString(R.string.overlay_cd_unlock)
            }, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            setOnClickListener { setLocked(false) }
        }
        val p = WindowManager.LayoutParams(
            size, size, windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            layoutInDisplayCutoutMode = cutoutMode()
        }
        bubble = view
        bubbleParams = p
        runCatching { wm.addView(view, p) }
        positionBubble()
    }

    private fun positionBubble() {
        val root = frame ?: return
        root.post {
            val view = bubble ?: return@post
            val p = bubbleParams ?: return@post
            val loc = IntArray(2)
            root.getLocationOnScreen(loc)
            val size = p.width
            when (placement) {
                Placement.SIDE_LEFT -> {
                    p.x = loc[0] + root.width + dp(6)
                    p.y = loc[1] + root.height - size - dp(24)
                }
                Placement.SIDE_RIGHT -> {
                    p.x = loc[0] - size - dp(6)
                    p.y = loc[1] + root.height - size - dp(24)
                }
                else -> {
                    p.x = loc[0] + root.width - size - dp(12)
                    p.y = loc[1] + root.height + dp(6)
                }
            }
            runCatching { wm.updateViewLayout(view, p) }
        }
    }

    private fun hideBubble() {
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null
        bubbleParams = null
    }

    // ---- state --------------------------------------------------------------------------------------------------

    private fun render(s: SessionEngine.State) {
        if (frame == null) return
        if (lastScript !== app.scripts.model) {
            lastScript = app.scripts.model
            prompter.setScript(app.scripts.model)
            sectionList.visibility = View.GONE
        }
        prompter.setProgress(s.nextToken)
        renderSection(s)
        if (s.countdown > 0) {
            countdown.text = String.format(Locale.getDefault(), "%d", s.countdown)
            countdown.visibility = View.VISIBLE
        } else {
            countdown.visibility = View.GONE
        }
        val muted = s.silencedBySystem == true || s.digitalSilence
        level.setLevel(s.levelDb, muted)
        pauseBtn.setImageResource(if (s.paused) R.drawable.ic_play else R.drawable.ic_pause)
        pauseBtn.contentDescription = context.getString(if (s.paused) R.string.common_cd_resume else R.string.common_cd_pause)
        modeBtn.setImageResource(s.scroll.icon)
        val red = Color.rgb(255, 80, 80)
        val (color, label) = when {
            s.starting || s.loadingModel -> Color.GRAY to R.string.overlay_status_starting
            !s.listening -> Color.GRAY to R.string.overlay_status_stopped
            // A failed model or microphone must not look like "listening" while the text stands still.
            s.error != null -> red to R.string.overlay_status_error
            s.paused -> PrompterView.ACCENT to R.string.overlay_status_paused
            s.scroll == SessionEngine.Scroll.AUTO -> PrompterView.ACCENT to R.string.overlay_status_auto
            // Sound mode depends on hearing too: a silenced microphone must show before "by sound".
            s.silencedBySystem == true -> red to R.string.overlay_status_mic_busy
            s.autoFallback -> red to R.string.overlay_status_cant_hear
            s.scroll == SessionEngine.Scroll.SOUND -> PrompterView.ACCENT to R.string.overlay_status_sound
            else -> Color.rgb(70, 215, 120) to R.string.overlay_status_listening
        }
        (statusDot.background as GradientDrawable).setColor(color)
        statusText.text = context.getString(label)
        // The error text shows even with diagnostics off: the status row has room for one word only.
        val showDiag = app.settings.showDiagnostics || s.error != null
        if (showDiag != diag.isVisible) {
            diag.isVisible = showDiag
            // The window's height changes: the unlock button sits right under it.
            if (locked) positionBubble()
        }
        if (!app.settings.showDiagnostics && s.error != null) {
            diag.text = s.error.message(context)
        } else if (showDiag) {
            val others = s.recordings.filter { !it.ours }
            diag.text = buildString {
                append(s.partial.ifEmpty { s.lastFinal }.takeLast(70))
                if (others.isNotEmpty()) append("\n").append(others.joinToString("; ") { it.describe() })
                s.error?.let { append("\n").append(it.message(context)) }
            }
        }
    }

    // ---- sections -----------------------------------------------------------------------------------------------

    private fun buildSections() {
        sectionTitle = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(16), 0, dp(8), 0)
            background = ripple()
            setOnClickListener { setSectionListOpen(!sectionList.isVisible) }
        }
        sectionMark = filmedMark { currentSection() }
        sectionBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(sectionTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            addView(sectionMark, LinearLayout.LayoutParams(dp(50), LinearLayout.LayoutParams.MATCH_PARENT))
            visibility = View.GONE
        }
        // As tall as its rows, but the camera preview stays visible under a long list.
        sectionList = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val rows = if (placement == Placement.PORTRAIT) 5 else 3
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(44) * rows + dp(22), MeasureSpec.AT_MOST))
            }
        }.apply { visibility = View.GONE }
    }

    private fun currentSection(): ScriptSection? =
        app.scripts.model.let { it.sections.getOrNull(it.sectionAt(app.engine.state.nextToken)) }

    private fun filmedMark(section: () -> ScriptSection?) = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(13), dp(9), dp(13), dp(9))
        contentDescription = context.getString(R.string.section_filmed)
        background = ripple()
        setOnClickListener {
            val key = section()?.key
            if (key != null) app.scripts.setFilmed(key, key !in app.scripts.filmed)
            else if (app.scripts.model.sections.isEmpty()) {
                val id = app.scripts.activeQueueId ?: return@setOnClickListener
                app.scripts.setScriptFilmed(id, id !in app.scripts.filmedScripts)
            }
            OverlayHost.advanceIfFilmed()
            renderSection(app.engine.state)
            if (sectionList.isVisible) fillSectionList()
        }
    }

    private fun showMark(view: ImageView, section: ScriptSection) {
        val filmed = section.key in app.scripts.filmed
        showMark(view, filmed)
    }

    private fun showMark(view: ImageView, filmed: Boolean) {
        view.setImageResource(if (filmed) R.drawable.ic_check_circle else R.drawable.ic_circle)
        view.imageTintList = ColorStateList.valueOf(if (filmed) PrompterView.ACCENT else Color.argb(150, 255, 255, 255))
        view.isSelected = filmed
    }

    private var shownSection: ScriptSection? = null
    private val clock = com.olerast.suflyor.session.SectionClock()
    private var shownSeconds: Int? = null
    private var timedModel: com.olerast.suflyor.script.ScriptModel? = null
    private var ends = emptyList<Int>()
    private var shownFilmed: Set<String>? = null

    private fun renderSection(s: SessionEngine.State) {
        val model = app.scripts.model
        val index = model.sectionAt(s.nextToken)
        val section = model.sections.getOrNull(index)
        val queued = app.scripts.activeQueueId
        val show = (section != null || queued != null) && !locked
        if (section == null && queued != null) {
            if (sectionTitle.text != model.title) sectionTitle.text = model.title
            val filmed = queued in app.scripts.filmedScripts
            if (shownSection != null || sectionMark.isSelected != filmed || sectionMark.drawable == null) showMark(sectionMark, filmed)
            shownSection = null
            sectionList.isVisible = false
        }
        if (sectionBar.isVisible != show) {
            sectionBar.isVisible = show
            frame?.let { runCatching { wm.updateViewLayout(it, params) } }
        }
        // Called ten times a second: touch the views only when something changed.
        if (timedModel !== model) {
            timedModel = model
            clock.estimate(0, 0, 0, false)
            var total = 0
            ends = model.sections.map { total += it.spokenTokens; total }
        }
        val seconds = clock.estimate(android.os.SystemClock.elapsedRealtime(), s.position,
            ends.getOrNull(index) ?: 0, app.settings.sectionTime && s.listening && !s.paused &&
                !s.autoFallback && !s.manualMove && s.scroll == SessionEngine.Scroll.VOICE)
        if (section == null || (section == shownSection && app.scripts.filmed === shownFilmed && seconds == shownSeconds)) return
        shownSeconds = seconds
        shownSection = section
        shownFilmed = app.scripts.filmed
        val label = context.getString(R.string.overlay_section, index + 1, model.sections.size, section.label())
        sectionTitle.text = if (seconds == null) label else context.getString(
            R.string.timed_section, android.text.format.DateUtils.formatElapsedTime(seconds.toLong()), label,
        )
        showMark(sectionMark, section)
        if (sectionList.isVisible) fillSectionList()
    }

    private fun setSectionListOpen(open: Boolean) {
        if (open) {
            tuneRow.visibility = View.GONE
            fillSectionList()
        }
        sectionList.isVisible = open
        frame?.let { wm.updateViewLayout(it, params) }
        if (open) sectionList.post {
            val model = app.scripts.model
            sectionList.scrollTo(0, dp(44) * (model.sectionAt(app.engine.state.nextToken) - 1).coerceAtLeast(0))
        }
    }

    private fun fillSectionList() {
        val model = app.scripts.model
        val current = model.sectionAt(app.engine.state.nextToken)
        val y = sectionList.scrollY
        sectionList.removeAllViews()
        sectionList.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            model.sections.forEachIndexed { i, section ->
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(TextView(context).apply {
                        text = section.label()
                        setTextColor(if (i == current) PrompterView.ACCENT else Color.WHITE)
                        textSize = 14f
                        gravity = Gravity.CENTER_VERTICAL
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(dp(16), 0, dp(8), 0)
                        background = ripple()
                        setOnClickListener {
                            app.engine.jumpToSection(section.first)
                            setSectionListOpen(false)
                        }
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
                    addView(filmedMark { section }.also { showMark(it, section) }, LinearLayout.LayoutParams(dp(50), LinearLayout.LayoutParams.MATCH_PARENT))
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)))
            }
        })
        sectionList.post { sectionList.scrollTo(0, y) }
    }

    private fun buildTuneRow(): View {
        val s = app.settings
        // On a narrow side panel, allow each pair to scroll instead of clipping the second stepper.
        fun row(vararg groups: View) = HorizontalScrollView(context).apply {
            isFillViewport = true
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                groups.forEach { addView(it, LinearLayout.LayoutParams(dp(168), LinearLayout.LayoutParams.WRAP_CONTENT, 1f)) }
            })
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(10), dp(4))
            visibility = View.GONE
            addView(
                row(
                    tuneGroup(R.string.overlay_tune_font, { "$fontSp" }, { changeFont(-2) }, { changeFont(2) }),
                    FrameLayout(context).apply {
                        addView(
                            tuneGroup(R.string.overlay_tune_lines, { "${s.overlayLines}" }, { changeLines(-1) }, { changeLines(1) })
                                .also { linesGroup = it },
                        )
                        addView(
                            tuneGroup(R.string.overlay_tune_width, { "${s.overlaySideWidthPct}%" }, { changeSideWidth(-1) }, { changeSideWidth(1) })
                                .also { widthGroup = it; it.visibility = View.GONE },
                        )
                    },
                ),
            )
            addView(
                row(
                    tuneGroup(R.string.overlay_tune_background, { "${s.overlayAlpha}%" }, { changeAlpha(-8) }, { changeAlpha(8) }),
                    tuneGroup(R.string.overlay_tune_speed, { "${s.autoScrollWpm}" }, { changeSpeed(-10) }, { changeSpeed(10) }),
                ),
            )
            addView(
                row(
                    tuneGroup(R.string.overlay_tune_margin_start, { "${s.overlayPadStartDp}" }, { changeMarginStart(-4) }, { changeMarginStart(4) }),
                    tuneGroup(R.string.overlay_tune_margin_end, { "${s.overlayPadEndDp}" }, { changeMarginEnd(-4) }, { changeMarginEnd(4) }),
                ),
            )
            addView(buildMirrorControl())
        }
    }

    private fun buildMirrorControl(): View {
        val title = context.getString(R.string.settings_mirror_title)
        mirrorButton = TextView(context).apply {
            contentDescription = title
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 2
            minHeight = dp(48)
            background = RippleDrawable(
                ColorStateList.valueOf(Color.argb(64, 255, 255, 255)),
                GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.argb(32, 255, 255, 255))
                },
                null,
            )
            setOnClickListener {
                val settings = app.settings
                settings.setMirrorMode(settings.mirrorMode.value.next())
            }
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(0, dp(4), dp(4), 0)
            addView(TextView(context).apply {
                text = title
                setTextColor(Color.argb(170, 255, 255, 255))
                textSize = 11f
                setPadding(dp(4), 0, dp(2), 0)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(mirrorButton, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    /** Caption, −, the current value, +. */
    private fun tuneGroup(@StringRes caption: Int, value: () -> String, onMinus: () -> Unit, onPlus: () -> Unit): View {
        val name = context.getString(caption)
        val valueView = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(34)
        }
        tuneValues += { valueView.text = value() }
        valueView.text = value()
        fun step(label: String, cd: String, action: () -> Unit) = TextView(context).apply {
            text = label
            contentDescription = cd
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            background = ripple()
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setOnClickListener {
                action()
                tuneValues.forEach { it() }
            }
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = name
                setTextColor(Color.argb(170, 255, 255, 255))
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(4), 0, dp(2), 0)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(step("−", context.getString(R.string.stepper_cd_decrease, name), onMinus))
            addView(valueView)
            addView(step("+", context.getString(R.string.stepper_cd_increase, name), onPlus))
        }
    }

    private fun setTuneOpen(open: Boolean) {
        tuneRow.visibility = if (open) View.VISIBLE else View.GONE
        if (open) sectionList.visibility = View.GONE
        tuneValues.forEach { it() }
        frame?.let { wm.updateViewLayout(it, params) }
        if (locked) positionBubble()
    }

    private fun changeLines(delta: Int) {
        app.settings.overlayLines = (app.settings.overlayLines + delta).coerceIn(1, 8)
        applyPlacement()
        frame?.let { wm.updateViewLayout(it, params) }
    }

    private fun changeSideWidth(direction: Int) {
        app.settings.overlaySideWidthPct = (app.settings.overlaySideWidthPct + direction * SIDE_WIDTH_STEP)
            .coerceIn(MIN_SIDE_WIDTH_PCT, MAX_SIDE_WIDTH_PCT)
        applyPlacement()
        frame?.let { wm.updateViewLayout(it, params) }
        if (locked) positionBubble()
    }

    private fun changeAlpha(delta: Int) {
        app.settings.overlayAlpha = (app.settings.overlayAlpha + delta).coerceIn(24, 96)
        background.setColor(Color.argb(app.settings.overlayAlpha * 255 / 100, 8, 8, 10))
    }

    private fun changeSpeed(delta: Int) {
        app.settings.autoScrollWpm = (app.settings.autoScrollWpm + delta).coerceIn(60, 260)
    }

    private fun changeFont(delta: Int) {
        fontSp = (fontSp + delta).coerceIn(MIN_FONT_SP, MAX_FONT_SP)
        app.settings.fontSp = fontSp
        prompter.setTextSizeSp(fontSp.toFloat())
        applyPlacement()
        frame?.let { wm.updateViewLayout(it, params) }
    }

    private fun changeMarginStart(delta: Int) {
        app.settings.overlayPadStartDp = (app.settings.overlayPadStartDp + delta).coerceIn(0, MAX_MARGIN_DP)
        applyPlacement()
        frame?.let { wm.updateViewLayout(it, params) }
    }

    private fun changeMarginEnd(delta: Int) {
        app.settings.overlayPadEndDp = (app.settings.overlayPadEndDp + delta).coerceIn(0, MAX_MARGIN_DP)
        applyPlacement()
        frame?.let { wm.updateViewLayout(it, params) }
    }

    /** ALWAYS exists from Android 11; on 10 SHORT_EDGES also lets the window reach under the camera cut-out at the top. */
    private fun cutoutMode(): Int = if (Build.VERSION.SDK_INT >= 30) {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    } else {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    companion object {
        /** The window sits over the camera preview: bigger text would cover the face. The full screen goes to 80. */
        const val MIN_FONT_SP = 14
        const val MAX_FONT_SP = 48
        /** Half a phone screen is ~180-210 dp: margins may push the text that far. Shared with the rehearsal sheet. */
        const val MAX_MARGIN_DP = 200

        /** Window width sideways, % of the screen: from 46 (the old fixed size) the steps reach 28 and 100 exactly. */
        const val MIN_SIDE_WIDTH_PCT = 28
        const val MAX_SIDE_WIDTH_PCT = 100
        const val SIDE_WIDTH_STEP = 6
    }

    private fun prompterHeight(): Int {
        val probe = PrompterView(context).apply { setTextSizeSp(fontSp.toFloat()); lineSpacing = app.settings.lineSpacingPct / 100f }
        return probe.lineHeightPx * app.settings.overlayLines + dp(8)
    }

    private fun ripple() = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless)).let {
        val d = it.getDrawable(0)
        it.recycle()
        d
    }

    private fun icon(res: Int, @StringRes description: Int, onClick: () -> Unit) = ImageView(context).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(Color.WHITE)
        contentDescription = context.getString(description)
        scaleType = ImageView.ScaleType.CENTER
        background = ripple()
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        setOnClickListener { onClick() }
    }

    private fun textButton(label: String, @StringRes description: Int, onClick: () -> Unit) = TextView(context).apply {
        text = label
        contentDescription = context.getString(description)
        setTextColor(Color.WHITE)
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = ripple()
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        setOnClickListener { onClick() }
    }
}

/** Thin level meter; red when Android is feeding us silence. */
class LevelBar(context: Context) : View(context) {
    private val bg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255) }
    private val fg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var fraction = 0f
    private var muted = false

    fun setLevel(db: Float, muted: Boolean) {
        fraction = ((db + 60f) / 60f).coerceIn(0f, 1f)
        this.muted = muted
        invalidate()
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        val r = height / 2f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, bg)
        fg.color = if (muted) Color.rgb(255, 80, 80) else Color.rgb(70, 215, 120)
        val w = if (muted) width.toFloat() else width * fraction
        if (w > 0f) canvas.drawRoundRect(0f, 0f, w, height.toFloat(), r, r, fg)
    }
}
