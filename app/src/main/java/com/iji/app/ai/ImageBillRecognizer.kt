package com.iji.app.ai

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 单张图片 → 一笔账单：「图片识别用 AI」开着先问视觉模型，失败回落本机 OCR。
 *
 * 列表页整屏（一屏多笔）不走这里：`BILL_IMAGE` 提示词一张图只出一笔，
 * 那条链路固定用 [ScreenshotBillParser] 按行切分。
 */
object ImageBillRecognizer {

    private const val HINT_BOTH_FAILED = "模型识别失败，已回落本地识别，仍未认出账单"
    private const val HINT_LOCAL_ONLY = "本机未认出金额；可在「AI 配置」页开启「图片识别用 AI」后重试"

    data class BillOutcome(
        val bill: AiBookkeepingService.BillResult? = null,
        val hint: String? = null,
    )

    private suspend fun askModel(context: Context, bmp: Bitmap): AiBookkeepingService.BillResult? {
        val base64 = withContext(Dispatchers.Default) { encodeImageForModel(bmp) }
        return runCatching { AiBookkeepingService.parseBillFromImage(base64, context) }.getOrNull()
    }

    suspend fun recognizeSingle(context: Context, bmp: Bitmap): BillOutcome {
        if (AiConfig.visionUsesAi(context)) {
            val bill = askModel(context, bmp)
            if (bill != null) return BillOutcome(bill)
            val local = LocalOcrEngine.recognize(bmp)
            return if (local != null) BillOutcome(local) else BillOutcome(hint = HINT_BOTH_FAILED)
        }
        val local = LocalOcrEngine.recognize(bmp)
        return if (local != null) BillOutcome(local) else BillOutcome(hint = HINT_LOCAL_ONLY)
    }
}
