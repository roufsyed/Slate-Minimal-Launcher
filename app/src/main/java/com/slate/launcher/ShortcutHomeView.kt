package com.slate.launcher

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.BatteryManager
import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.Insets
import com.slate.launcher.MainActivity.Companion.parseColorSafe
import kotlin.math.roundToInt

internal class ShortcutHomeView(context: Context) : FrameLayout(context) {
    private val page = LayoutInflater.from(context).inflate(R.layout.view_shortcut_home, this)
    private val clock = page.findViewById<TextClock>(R.id.shortcutClock)
    private val date = page.findViewById<TextClock>(R.id.shortcutDate)
    private val battery = page.findViewById<ShortcutBatteryRing>(R.id.shortcutBattery)
    private val shortcuts = page.findViewById<LinearLayout>(R.id.shortcutItems)
    private val empty = page.findViewById<TextView>(R.id.shortcutEmpty)
    private val scroll = page.findViewById<ScrollView>(R.id.shortcutScroll)
    private val dialer = page.findViewById<ImageButton>(R.id.shortcutDialer)
    private val library = page.findViewById<TextView>(R.id.shortcutLibrary)
    private val camera = page.findViewById<ImageButton>(R.id.shortcutCamera)
    private var watchingBattery = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0)
            val percent = if (level in 0..scale && scale > 0) {
                (100f * level / scale).roundToInt()
            } else null
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            battery.update(percent, status == BatteryManager.BATTERY_STATUS_CHARGING)
        }
    }

    init {
        val format = android.text.format.DateFormat.getBestDateTimePattern(
            resources.configuration.locales[0], "EEE MMM d"
        )
        date.format12Hour = format
        date.format24Hour = format
    }

    fun bindActions(
        touch: (Boolean, MotionEvent) -> Unit,
        showLibrary: () -> Unit,
        openDialer: () -> Unit,
        openCamera: () -> Unit
    ) {
        fun bind(view: View, action: () -> Unit) {
            view.setOnClickListener { action() }
            view.setOnTouchListener { _, event -> touch(true, event); false }
        }
        bind(library, showLibrary)
        bind(empty, showLibrary)
        bind(dialer, openDialer)
        bind(camera, openCamera)
        scroll.setOnTouchListener { _, event -> touch(false, event); false }
    }

    val contentScrollY: Int get() = scroll.scrollY

    fun setInsets(insets: Insets) {
        setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    fun render(
        apps: List<AppInfo>,
        prefs: PreferencesManager,
        typeface: Typeface,
        touch: (Boolean, MotionEvent) -> Unit,
        openApp: (AppInfo) -> Unit,
        openMenu: (AppInfo) -> Unit
    ) {
        val foreground = parseColorSafe(prefs.appTextColor, Color.WHITE)
        listOf(clock, date, empty, library).forEach {
            it.setTextColor(foreground)
            it.typeface = typeface
        }
        dialer.imageTintList = ColorStateList.valueOf(foreground)
        camera.imageTintList = ColorStateList.valueOf(foreground)
        battery.setRingColor(foreground)
        empty.visibility = if (apps.isEmpty()) VISIBLE else GONE
        shortcuts.removeAllViews()
        apps.forEach { app ->
            val customColor = prefs.getAppTextColor(app.key)?.let { parseColorSafe(it, foreground) }
            shortcuts.addView(TextView(context).apply {
                text = app.displayLabel(prefs.workMarkerStyle)
                textSize = prefs.minFontSize.toFloat()
                setTextColor(customColor ?: foreground)
                this.typeface = typeface
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                minHeight = (48 * resources.displayMetrics.density).roundToInt()
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                alpha = if (app.profile?.quiet == true) 0.5f else 1f
                setOnClickListener { openApp(app) }
                setOnLongClickListener { openMenu(app); true }
                setOnTouchListener { _, event -> touch(true, event); false }
            })
        }
    }

    fun setBatteryUpdates(enabled: Boolean) {
        if (enabled == watchingBattery) return
        if (enabled) {
            ContextCompat.registerReceiver(
                context, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )?.let { batteryReceiver.onReceive(context, it) }
        } else {
            context.unregisterReceiver(batteryReceiver)
            battery.stopAnimation()
        }
        watchingBattery = enabled
    }

    override fun onDetachedFromWindow() {
        setBatteryUpdates(false)
        super.onDetachedFromWindow()
    }
}

/** Battery level as a thin clockwise arc. The charging pulse runs only on the visible page. */
internal class ShortcutBatteryRing(
    context: Context,
    attrs: android.util.AttributeSet
) : View(context, attrs) {
    private val strokeWidth = 2f * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = this@ShortcutBatteryRing.strokeWidth
    }
    private var arcColor = Color.WHITE
    private var percent: Int? = null
    private var animatedLevel = 0f
    private var pulse = 1f
    private var levelAnimation: ValueAnimator? = null
    private var pulseAnimation: ValueAnimator? = null

    fun setRingColor(color: Int) {
        arcColor = color
        invalidate()
    }

    fun update(level: Int?, charging: Boolean) {
        if (percent != level) {
            percent = level
            levelAnimation?.cancel()
            val target = (level ?: 0) / 100f
            if (ValueAnimator.areAnimatorsEnabled()) {
                levelAnimation = ValueAnimator.ofFloat(animatedLevel, target).apply {
                    duration = 450
                    addUpdateListener { animatedLevel = it.animatedValue as Float; invalidate() }
                    start()
                }
            } else animatedLevel = target
        }
        contentDescription = level?.let {
            context.getString(
                if (charging) R.string.shortcut_battery_charging else R.string.shortcut_battery_level,
                it
            )
        } ?: context.getString(R.string.widget_battery_unknown)

        if (charging && level != null && ValueAnimator.areAnimatorsEnabled()) {
            if (pulseAnimation == null) {
                pulseAnimation = ValueAnimator.ofFloat(1f, 0.55f).apply {
                    duration = 1100
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    addUpdateListener { pulse = it.animatedValue as Float; invalidate() }
                    start()
                }
            }
        } else stopPulse()
        invalidate()
    }

    private fun stopPulse() {
        pulseAnimation?.cancel()
        pulseAnimation = null
        pulse = 1f
    }

    fun stopAnimation() {
        levelAnimation?.cancel()
        levelAnimation = null
        animatedLevel = (percent ?: 0) / 100f
        stopPulse()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = (minOf(width, height) - strokeWidth * 2) / 2f
        if (radius <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        paint.color = arcColor
        paint.alpha = (Color.alpha(arcColor) * 0.18f).roundToInt()
        canvas.drawCircle(cx, cy, radius, paint)
        if (animatedLevel > 0f) {
            paint.alpha = (Color.alpha(arcColor) * pulse).roundToInt()
            canvas.drawArc(
                cx - radius, cy - radius, cx + radius, cy + radius,
                -90f, 360f * animatedLevel, false, paint
            )
        }
    }
}
