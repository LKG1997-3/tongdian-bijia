package com.tongdian.bijia.a11y

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import com.tongdian.bijia.auto.AutoCoordinator
import com.tongdian.bijia.core.parse.TextLine
import com.tongdian.bijia.data.Prefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * 实验性：仅当用户在系统设置里手动开启、并主动点悬浮按钮时才读一次屏幕。
 * 不做后台监听、不自动点击、不上传。
 *
 * 悬浮按钮用 TYPE_ACCESSIBILITY_OVERLAY 挂在无障碍服务上，
 * 所以不需要 SYSTEM_ALERT_WINDOW（"显示在其他应用上层"）权限。
 */
class CartAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: CartAccessibilityService? = null
            private set

        fun isConnected(): Boolean = instance != null

        fun currentPackage(): String? = instance?.activePackage()

        /** 抓一把当前窗口的文字；没连上返回空 */
        fun capture(): List<TextLine> = instance?.capturePage() ?: emptyList()

        /** App 里开/关悬浮按钮；服务没连上就只记住开关 */
        fun setFloating(ctx: Context, on: Boolean) {
            Prefs.setFloating(ctx, on)
            instance?.applyFloating(on)
        }

        fun isFloatingVisible(): Boolean = instance?.floatingView != null

        /**
         * 在屏幕上弹一条结果提示（4 秒后消失）。
         * 不用 Toast：MIUI 会以「Suppressing toast from package ... by user request」直接吞掉后台 App 的 Toast。
         */
        fun bubble(msg: String): Boolean = instance?.showBubble(msg) ?: false

        /** 当前页面有没有可信的文字（含价格符号）。没有就说明是自绘/H5 容器，要走截屏 OCR。 */
        fun pageHasText(): Boolean {
            val lines = capture()
            return lines.size >= 5 && lines.any { it.text.contains('¥') || it.text.contains('￥') }
        }

        /**
         * API 30+：无障碍服务直接截屏（不需要录屏授权弹窗）。
         * 截图前先把悬浮按钮和气泡收起来，免得截进画面里干扰 OCR。
         */
        suspend fun grabScreenshot(): Bitmap? {
            val svc = instance ?: return null
            return svc.screenshot()
        }
    }

    private var windowManager: WindowManager? = null
    private var floatingView: View? = null
    private var floatingParams: WindowManager.LayoutParams? = null

    private var bubbleView: TextView? = null
    private var bubbleHide: Runnable? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (Prefs.floating(this)) applyFloating(true)
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        hideBubble()
        applyFloating(false)
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hideBubble()
        applyFloating(false)
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 故意留空：只在你主动点按钮时才读屏幕
    }

    override fun onInterrupt() = Unit

    // ---------------- 悬浮按钮 ----------------

    internal fun applyFloating(on: Boolean) {
        if (on) addFloating() else removeFloating()
    }

    private fun addFloating() {
        if (floatingView != null) return
        val wm = windowManager ?: return

        val density = resources.displayMetrics.density
        val size = (56 * density).toInt()
        val stroke = (2 * density).toInt()

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFF1F6F4A.toInt())
            setStroke(stroke, 0xFFFFFFFF.toInt())
        }

        val button = TextView(this).apply {
            text = "比"
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            gravity = Gravity.CENTER
            background = bg
            elevation = 6f * density
        }

        val metrics = resources.displayMetrics
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = metrics.widthPixels - size - (12 * density).toInt()
            y = (metrics.heightPixels * 0.35f).toInt()
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        val slop = (8 * density)

        button.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = e.rawX
                    downRawY = e.rawY
                    startX = params.x
                    startY = params.y
                    dragged = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downRawX
                    val dy = e.rawY - downRawY
                    if (abs(dx) > slop || abs(dy) > slop) dragged = true
                    params.x = startX + dx.toInt()
                    params.y = startY + dy.toInt()
                    runCatching { wm.updateViewLayout(v, params) }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!dragged) AutoCoordinator.onTap(this@CartAccessibilityService)
                    true
                }

                else -> false
            }
        }

        runCatching {
            wm.addView(button, params)
            floatingView = button
            floatingParams = params
        }
    }

    private fun removeFloating() {
        val v = floatingView ?: return
        runCatching { windowManager?.removeView(v) }
        floatingView = null
        floatingParams = null
    }

    // ---------------- 结果气泡 ----------------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun showBubble(msg: String): Boolean {
        val wm = windowManager ?: return false
        hideBubble()
        val tv = TextView(this).apply {
            text = msg
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(16), dp(11), dp(16), dp(11))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(0xE6222222.toInt())
            }
            maxWidth = (resources.displayMetrics.widthPixels * 0.88f).toInt()
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(160)
        }
        val added = runCatching { wm.addView(tv, params) }.isSuccess
        if (!added) return false
        bubbleView = tv
        bubbleHide = Runnable { hideBubble() }.also { mainHandler.postDelayed(it, 4500) }
        return true
    }

    private fun hideBubble() {
        bubbleHide?.let { mainHandler.removeCallbacks(it) }
        bubbleHide = null
        bubbleView?.let { v -> runCatching { windowManager?.removeView(v) } }
        bubbleView = null
    }

    // ---------------- 截屏（给 OCR 用） ----------------

    private suspend fun screenshot(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null

        val floatingWas = floatingView != null
        if (floatingWas) removeFloating()
        hideBubble()
        delay(140)

        val bitmap = suspendCancellableCoroutine<Bitmap?> { cont ->
            runCatching {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(result: ScreenshotResult) {
                            val out = runCatching {
                                Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                                    ?.copy(Bitmap.Config.ARGB_8888, false)
                            }.getOrNull()
                            runCatching { result.hardwareBuffer.close() }
                            if (cont.isActive) cont.resume(out)
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }

        if (floatingWas) addFloating()
        return bitmap
    }

    // ---------------- 读屏 ----------------

    private fun activePackage(): String? {
        val root = runCatching { rootInActiveWindow }.getOrNull()
        root?.packageName?.toString()?.let { return it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            for (w in runCatching { windows }.getOrNull().orEmpty()) {
                val pkg = runCatching { w.root?.packageName?.toString() }.getOrNull()
                if (!pkg.isNullOrBlank()) return pkg
            }
        }
        return null
    }

    /**
     * 只读当前获得焦点的那个窗口。
     *
     * 以前会在「内容太少」时把所有窗口都扫一遍，结果下拉通知栏时把状态栏、通知、
     * 甚至自己的气泡文字一起拼进来，商品名被污染成「华为运动健康通知 / 5G信号强度」这种东西。
     * 现在宁可读不到，也不混着读。
     */
    private fun capturePage(): List<TextLine> {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return emptyList()
        val pkg = runCatching { root.packageName?.toString() }.getOrNull().orEmpty()
        if (pkg == "com.android.systemui") return emptyList()
        val out = ArrayList<TextLine>()
        runCatching { walk(root, out, 0) }
        return out
    }

    private fun walk(node: AccessibilityNodeInfo?, out: MutableList<TextLine>, depth: Int) {
        if (node == null || depth > 40) return
        if (out.size > 800) return

        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val label = text.ifBlank { desc }

        if (label.isNotBlank()) {
            val r = Rect()
            runCatching { node.getBoundsInScreen(r) }
            if (r.width() > 0 && r.height() > 0) {
                out.add(
                    TextLine(
                        text = label,
                        left = r.left.toFloat(),
                        top = r.top.toFloat(),
                        right = r.right.toFloat(),
                        bottom = r.bottom.toFloat(),
                    )
                )
            }
        }

        for (i in 0 until node.childCount) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            walk(child, out, depth + 1)
        }
    }
}
