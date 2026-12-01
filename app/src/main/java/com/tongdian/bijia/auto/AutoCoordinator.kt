package com.tongdian.bijia.auto

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import com.tongdian.bijia.a11y.CartAccessibilityService
import com.tongdian.bijia.core.auto.AutoPicker
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.ComparisonResult
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.parse.RowGrouper
import com.tongdian.bijia.core.parse.TextLine
import com.tongdian.bijia.core.pricing.Comparer
import com.tongdian.bijia.data.DraftRepo
import com.tongdian.bijia.ocr.OcrEngine
import com.tongdian.bijia.ui.money
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 悬浮按钮被点一下之后干的事。
 *
 * 读屏两条通道，谁行用谁：
 *  1. 无障碍文字节点 —— 美团是原生页面，读得又快又准；
 *  2. 无障碍截屏 + 本地 OCR —— 淘宝闪购是自绘容器，节点里只有标签栏，只能靠 OCR。
 *
 * 状态存在 DraftRepo（filesDir/draft.json），不依赖 App 的 ViewModel，
 * 所以换应用、进程被杀、重装之后点按钮照样能接着用。
 */
object AutoCoordinator {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ocr: OcrEngine? = null

    private class PageRead(val lines: List<TextLine>)

    fun onTap(ctx: Context) {
        scope.launch { handle(ctx.applicationContext) }
    }

    private suspend fun handle(ctx: Context) {
        DraftRepo.init(ctx)

        val pkg = CartAccessibilityService.currentPackage().orEmpty()
        when {
            pkg.contains("meituan", ignoreCase = true) -> onMeituan(ctx, readPage(ctx))
            pkg.contains("taobao", ignoreCase = true) || pkg.contains("tmall", ignoreCase = true) ->
                onTaobao(ctx, readPage(ctx))

            else -> say(ctx, "请在美团购物车或淘宝闪购页面点这个按钮")
        }
    }

    // ---------------- 读屏 ----------------

    private suspend fun readPage(ctx: Context): PageRead {
        if (CartAccessibilityService.pageHasText()) {
            val ordered = RowGrouper.group(CartAccessibilityService.capture()).flatten()
            dumpDebug(ctx, "a11y", ordered.joinToString("\n") { it.text })
            return PageRead(ordered)
        }

        val bitmap = CartAccessibilityService.grabScreenshot()
        if (bitmap == null) {
            dumpDebug(ctx, "screenshot-failed", "")
            return PageRead(RowGrouper.group(CartAccessibilityService.capture()).flatten())
        }

        val engine = ocr ?: OcrEngine(ctx).also { ocr = it }
        val cropped = withContext(Dispatchers.Default) { cropStatusBars(bitmap) }
        val result = runCatching { engine.recognizeBitmap(cropped) }.getOrNull()
        if (result == null) {
            dumpDebug(ctx, "ocr-failed", "")
            return PageRead(emptyList())
        }
        val ordered = RowGrouper.group(result.lines).flatten()
        dumpDebug(
            ctx,
            "ocr",
            result.rawText + "\n--- lines ---\n" +
                ordered.joinToString("\n") {
                    "y=${"%.0f".format(it.top)} x=${"%.0f".format(it.left)}..${"%.0f".format(it.right)} ${it.text}"
                },
        )
        // OCR 的行是无序的，按 y 排回阅读顺序
        return PageRead(ordered)
    }

    private fun cropStatusBars(src: Bitmap): Bitmap {
        val top = (src.height * 0.055f).toInt()
        val bottom = (src.height * 0.045f).toInt()
        val h = src.height - top - bottom
        if (h <= 100) return src
        return runCatching { Bitmap.createBitmap(src, 0, top, src.width, h) }.getOrDefault(src)
    }

    private fun dumpDebug(ctx: Context, method: String, text: String) {
        runCatching {
            java.io.File(ctx.filesDir, "last_read.txt")
                .writeText("method=$method\n${text.take(20000)}")
        }
    }

    // ---------------- 美团侧：把当前店铺的商品收进清单 ----------------

    private fun onMeituan(ctx: Context, page: PageRead) {
        val parsed = AutoPicker.readPage(RowGrouper.group(page.lines), Platform.MEITUAN)
        val items = AutoPicker.usable(parsed.items)
        if (items.isEmpty()) return say(ctx, "没读到购物车商品，确认停在购物车页面")

        val draft = DraftRepo.update { d ->
            val merged = (d.meituanItems + items).distinctBy { it.name to it.price }.take(60)
            d.copy(meituanItems = merged, meituanShop = parsed.shopName.ifBlank { d.meituanShop })
        }

        val first = items.first()
        val shop = draft.meituanShop.ifBlank { "这家店" }
        val extra = if (parsed.stores.size > 1) {
            "\n（购物车里有 ${parsed.stores.size} 家店，只采了「$shop」）"
        } else {
            ""
        }
        say(
            ctx,
            "美团「$shop」收下 ${items.size} 件\n" +
                "第一件：${first.name} ${money(first.price)} ×${first.qty}\n" +
                "切到淘宝闪购这家店再点一次「比」，会自动对出同款$extra",
        )
    }

    // ---------------- 闪购侧：自动对出对应商品 ----------------

    private fun onTaobao(ctx: Context, page: PageRead) {
        val meituan = DraftRepo.get().meituanItems
        if (meituan.isEmpty()) {
            return say(ctx, "先去美团购物车点一次「比」，再来闪购这页对商品")
        }
        if (page.lines.isEmpty()) {
            return say(ctx, "这一页读不到内容。停在闪购这家店的商品列表页再点一次")
        }

        val (hits, missing) = AutoPicker.matchByText(page.lines, meituan)
        if (hits.isEmpty()) {
            return say(
                ctx,
                "这一页没找到「${meituan.first().name}」的同款。\n" +
                    "确认进的是同一家店，让商品露出来再点一次。",
            )
        }

        val matched = hits.map { hit ->
            CartItem(
                name = hit.pageText,
                price = hit.price,
                qty = hit.target.qty,
            )
        }
        val draft = DraftRepo.update { d ->
            d.copy(
                taobaoItems = matched,
                // 同一家店的假设下，用美团那边的店名，避免 OCR 把标题栏认成乱码
                taobaoShop = d.meituanShop,
            )
        }

        runCatching {
            java.io.File(ctx.filesDir, "last_pair.txt").writeText(
                hits.joinToString("\n") { "${it.target.name} => ${it.pageText} @ ${it.price} score=${"%.2f".format(it.score)}" } +
                    "\nmissing=" + missing.joinToString("、") { it.name },
            )
        }
        val result = Comparer.compare(draft.basket(Platform.MEITUAN), draft.basket(Platform.TAOBAO))
        val tail = if (missing.isEmpty()) {
            ""
        } else {
            "\n另有 ${missing.size} 件没找到同款：" + missing.take(2).joinToString("、") { it.name }
        }
        say(ctx, "对上 ${hits.size}/${meituan.size} 件\n" + summarize(result) + tail)
    }

    private fun summarize(r: ComparisonResult): String {
        val singleBest = minOf(r.meituan.total, r.taobao.total)
        val split = r.split
        val head = "美团 ${money(r.meituan.total)} vs 闪购 ${money(r.taobao.total)}"
        val verdict = when {
            split != null && split.total < singleBest - 0.004 ->
                "拆单最省 ${money(split.total)}（再省 ${money(singleBest - split.total)}）"

            r.winner == Platform.MEITUAN -> "美团便宜 ${money(r.gap)}"
            r.winner == Platform.TAOBAO -> "闪购便宜 ${money(r.gap)}"
            else -> "两边差不多"
        }
        return "$head\n$verdict"
    }

    private fun say(ctx: Context, msg: String) {
        if (CartAccessibilityService.bubble(msg)) return
        runCatching { Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show() }
    }
}
