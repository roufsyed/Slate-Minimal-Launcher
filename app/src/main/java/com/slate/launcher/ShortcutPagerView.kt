package com.slate.launcher

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class ShortcutPage {
    HOME, LIBRARY;

    fun destination(direction: Direction): ShortcutPage? = when {
        this == HOME && direction == Direction.LEFT -> LIBRARY
        this == LIBRARY && direction == Direction.RIGHT -> HOME
        else -> null
    }
}

internal fun horizontalPageDirection(dx: Float, dy: Float, threshold: Int): Direction? =
    when {
        abs(dx) < threshold || abs(dy) > abs(dx) * 0.65f -> null
        dx < 0 -> Direction.LEFT
        else -> Direction.RIGHT
    }

/** Takes ownership of clear horizontal swipes before an interactive child can treat them as taps. */
internal class ShortcutPagerView(context: Context) : FrameLayout(context) {
    var pagingEnabled: () -> Boolean = { false }
    var onPageSwipe: (Direction) -> Unit = {}

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val pageDistance = (48 * resources.displayMetrics.density).roundToInt()
    private var startX = 0f
    private var startY = 0f
    private var pagingAllowed = false

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                pagingAllowed = pagingEnabled()
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> pagingAllowed = false
            MotionEvent.ACTION_MOVE -> if (pagingAllowed) {
                val dx = event.x - startX
                val dy = event.y - startY
                if (horizontalPageDirection(dx, dy, slop) != null) return true
                // Once the gesture commits to vertical scrolling, leave it with its child.
                if (abs(dy) > slop) pagingAllowed = false
            }
        }
        return super.onInterceptTouchEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!pagingAllowed) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_UP -> {
                pagingAllowed = false
                horizontalPageDirection(event.x - startX, event.y - startY, pageDistance)
                    ?.let(onPageSwipe)
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> pagingAllowed = false
        }
        return true
    }
}
