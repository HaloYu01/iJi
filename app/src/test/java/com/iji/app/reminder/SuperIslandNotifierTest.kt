package com.iji.app.reminder

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 岛参数 JSON 的稳定部分。
 *
 * 这段 JSON 是「系统认不认这张岛」的全部依据，改错一个字段的结果是**静默降级**成普通通知
 * （不报错、不崩溃，只是不上岛），所以关键字段必须被测试钉住：
 * - `param_island.islandTimeout`：过程态（识别中）要给短超时，结束后不会永久占着状态栏；
 * - `protocol` / `updatable` / `business`：决定能不能原地更新同一条岛；
 * - `hintInfo.actionInfo.actionIntentType = 1` + 非空 intent：点「查看」能回应用。
 */
class SuperIslandNotifierTest {

    private fun params(timeoutSeconds: Int = 3600, glow: Boolean = true): JSONObject {
        val json = SuperIslandNotifier.islandParamsJson(
            title = "正在识别",
            content = "已截屏，正在分析账单",
            businessTag = "screenshot_import",
            hintTitle = "正在识别",
            clickUri = "intent:#Intent;component=com.iji.app/.MainActivity;end",
            glowEnabled = glow,
            islandTimeoutSeconds = timeoutSeconds,
        )
        return JSONObject(json)
    }

    private fun JSONObject.paramV2(): JSONObject = getJSONObject("param_v2")

    private fun JSONObject.island(): JSONObject = paramV2().getJSONObject("param_island")

    @Test
    fun `过程态岛的存活时间按参数下发`() {
        // 识屏过程态：2 分钟，异常时自己过期
        assertEquals(120, params(timeoutSeconds = 120).island().getInt("islandTimeout"))
        // 结果态沿用默认的一小时
        assertEquals(3600, params().island().getInt("islandTimeout"))
    }

    @Test
    fun `岛可原地更新且带运营标识`() {
        val v2 = params().paramV2()
        assertEquals(1, v2.getInt("protocol"))
        assertTrue("updatable 为假时同 id 重发会被当成新岛", v2.getBoolean("updatable"))
        assertEquals("screenshot_import", v2.getString("business"))
        // enableFloat 关掉就只有通知、不浮出岛
        assertTrue(v2.getBoolean("enableFloat"))
        assertEquals("reopen", v2.getString("reopen"))
    }

    @Test
    fun `卡片与横条文案按入参渲染`() {
        val v2 = params().paramV2()
        assertEquals("正在识别", v2.getJSONObject("baseInfo").getString("title"))
        assertEquals("已截屏，正在分析账单", v2.getJSONObject("baseInfo").getString("content"))
        assertEquals("正在识别", v2.getJSONObject("hintInfo").getString("title"))
    }

    @Test
    fun `光效开关关闭时传空串`() {
        assertEquals("outer_glow", params(glow = true).paramV2().getString("outEffectSrc"))
        assertEquals("", params(glow = false).paramV2().getString("outEffectSrc"))
    }

    @Test
    fun `按钮走 activity intent 而不是广播`() {
        val action = params().paramV2().getJSONObject("hintInfo").getJSONObject("actionInfo")
        assertEquals(1, action.getInt("actionIntentType"))
        assertTrue(action.getString("actionIntent").isNotBlank())
        assertEquals("查看", action.getString("actionTitle"))
    }

    @Test
    fun `大岛模板为左标题右正文`() {
        val big = params().island().getJSONObject("bigIslandArea")
        assertEquals(2, big.getInt("templateNo"))
        assertEquals("正在识别", big.getJSONObject("imageTextInfoLeft").getJSONObject("textInfo").getString("title"))
        assertEquals("已截屏，正在分析账单", big.getJSONObject("textInfo").getString("title"))
    }

    // ── 协议 3（HyperOS 3）：真机 23127PN0CC / OS3.0 上一旦少了下面任一项就不浮出 ──

    private fun paramsV3(timeoutSeconds: Int = 120, glow: Boolean = true): JSONObject = JSONObject(
        SuperIslandNotifier.islandParamsJsonV3(
            title = "正在识别",
            content = "已截屏，正在分析账单",
            businessTag = "screenshot_import",
            ticker = "准备识屏",
            islandTimeoutSeconds = timeoutSeconds,
            glowEnabled = glow,
        ),
    )

    @Test
    fun `协议3带上浮出与存活字段`() {
        val v2 = paramsV3().paramV2()
        assertEquals(3, v2.getInt("protocol"))
        // 这三个字段是「建出岛事件但不浮出」与「正常浮出」的分水岭
        assertTrue(v2.getBoolean("isShowNotification"))
        assertTrue(v2.getBoolean("islandFirstFloat"))
        assertEquals(120, v2.getInt("timeout"))
        assertEquals(120, v2.getJSONObject("param_island").getInt("islandTimeout"))
        assertEquals("准备识屏", v2.getString("ticker"))
        assertEquals("准备识屏", v2.getString("aodTitle"))
    }

    @Test
    fun `协议3带reopen避免被已删除名单抑制`() {
        // SystemUI 把用户划掉过的通知 key 拉黑 24h，reopen 缺省是 close → 同 id 重发不浮岛
        // （真机日志：addDynamicIslandView "(true && true) || false"）
        assertEquals("reopen", paramsV3().paramV2().getString("reopen"))
        assertEquals("reopen", paramsLarge().paramV2().getString("reopen"))
    }

    @Test
    fun `协议3的大岛是左图标右文字两栏`() {
        val big = paramsV3().island().getJSONObject("bigIslandArea")
        assertEquals("miui.focus.pic_app", big.getJSONObject("imageTextInfoLeft").getJSONObject("picInfo").getString("pic"))
        assertEquals("正在识别", big.getJSONObject("imageTextInfoRight").getJSONObject("textInfo").getString("title"))
        // 协议 1 的 templateNo 在协议 3 里不存在，混着发会让系统取不到模板
        assertTrue(!big.has("templateNo"))
    }

    @Test
    fun `协议3的图标键与悬浮关掉时的光效`() {
        val v2 = paramsV3(glow = false).paramV2()
        assertEquals("miui.focus.pic_app", v2.getJSONObject("picInfo").getString("pic"))
        assertEquals("miui.focus.pic_ticker", v2.getString("tickerPic"))
        assertEquals("miui.focus.pic_aod", v2.getString("aodPic"))
        assertEquals("", v2.getString("outEffectSrc"))
    }

    @Test
    fun `协议3的展开卡文案来自 baseInfo`() {
        val base = paramsV3().paramV2().getJSONObject("baseInfo")
        assertEquals("正在识别", base.getString("title"))
        assertEquals("已截屏，正在分析账单", base.getString("content"))
    }

    // ── 协议 3 大岛：新图文组件 + 识别图形组件 1 + 按钮组件 4（识别结果的「忽略 / 保存」）──

    private val BILL_TITLE = "支出 12.00 餐饮"
    private val BILL_NOTE = "午饭"

    private fun paramsLarge(
        buttonTitles: List<String> = listOf("忽略", "保存"),
        title: String = BILL_TITLE,
        content: String = BILL_NOTE,
    ): JSONObject = JSONObject(
        SuperIslandNotifier.islandParamsJsonV3Large(
            title = title,
            content = content,
            businessTag = "screenshot_import",
            ticker = title,
            buttonTitles = buttonTitles,
            islandTimeoutSeconds = 120,
            clickTargetPage = "com.iji.app.MainActivity",
        ),
    )

    /** 缩小态（岛缩回状态栏后）右侧的文字区 */
    private fun JSONObject.capsuleText(): JSONObject =
        island().getJSONObject("bigIslandArea").getJSONObject("imageTextInfoRight").getJSONObject("textInfo")

    @Test
    fun `大岛以展开卡浮出并按参数存活`() {
        val v2 = paramsLarge().paramV2()
        assertEquals(3, v2.getInt("protocol"))
        assertTrue(v2.getBoolean("isShowNotification"))
        assertTrue(v2.getBoolean("islandFirstFloat"))
        assertEquals(120, v2.getInt("timeout"))
        assertEquals(120, v2.getJSONObject("param_island").getInt("islandTimeout"))
        // 1 是小胶囊；2 才是浮出的展开卡
        assertEquals(2, v2.getJSONObject("param_island").getInt("islandProperty"))
    }

    @Test
    fun `展开卡是类别图标加主要文本与备注并带右上角应用图标`() {
        val v2 = paramsLarge().paramV2()
        val card = v2.getJSONObject("iconTextInfo")
        assertEquals("miui.focus.pic_category", card.getJSONObject("animIconInfo").getString("src"))
        assertEquals(BILL_TITLE, card.getString("title"))
        // 次要文本只放备注，不再重复金额 / 类别，也没有第三行
        assertEquals(BILL_NOTE, card.getString("content"))
        assertTrue(!card.has("subContent"))
        // 识别图形组件 1 固定 type 1（appicon），取桌面图标键
        val pic = v2.getJSONObject("picInfo")
        assertEquals(1, pic.getInt("type"))
        assertEquals("miui.focus.pic_app", pic.getString("pic"))
    }

    @Test
    fun `缩小态只留标题且与展开卡主要文本同文`() {
        val text = paramsLarge().capsuleText()
        assertEquals(BILL_TITLE, text.getString("title"))
        // 副行留空：系统对空 content 是隐藏该行，填了就会重复展示
        assertEquals("", text.getString("content"))
    }

    @Test
    fun `备注为空时次要文本就是空串`() {
        // 由系统隐藏该行；若自行补「识别到 1 笔」之类的兜底文案就违背「只放备注」
        assertEquals("", paramsLarge(content = "").paramV2().getJSONObject("iconTextInfo").getString("content"))
    }

    @Test
    fun `展开卡文字转义HTML而缩小态保持原文`() {
        val raw = "支出 12.00 交通&出行"
        val json = paramsLarge(title = raw)
        // 展开卡由系统按 HTML 解析，裸的 & 会截掉其后的内容
        assertEquals("支出 12.00 交通&amp;出行", json.paramV2().getJSONObject("iconTextInfo").getString("title"))
        // 缩小态是纯文本渲染，转义了会原样显示 &amp;
        assertEquals(raw, json.capsuleText().getString("title"))
    }

    @Test
    fun `按钮组件4忽略在左保存在右`() {
        val buttons = paramsLarge().paramV2().getJSONArray("textButton")
        assertEquals(2, buttons.length())
        assertEquals("忽略", buttons.getJSONObject(0).getString("actionTitle"))
        assertEquals("保存", buttons.getJSONObject(1).getString("actionTitle"))
    }

    @Test
    fun `保存键淡蓝底深蓝字其余键走系统默认`() {
        val buttons = paramsLarge().paramV2().getJSONArray("textButton")
        val ignore = buttons.getJSONObject(0)
        val save = buttons.getJSONObject(1)
        assertEquals(SuperIslandNotifier.PRIMARY_BUTTON_BG, save.getString("actionBgColor"))
        assertEquals(SuperIslandNotifier.PRIMARY_BUTTON_BG, save.getString("actionBgColorDark"))
        assertEquals(SuperIslandNotifier.PRIMARY_BUTTON_TITLE, save.getString("actionTitleColor"))
        assertEquals(SuperIslandNotifier.PRIMARY_BUTTON_TITLE, save.getString("actionTitleColorDark"))
        // 「忽略」不指定配色：竖屏变体里第一个按钮的 actionTitleColor 会串到第二个按钮上
        assertTrue(!ignore.has("actionBgColor"))
        assertTrue(!ignore.has("actionTitleColor"))
    }

    @Test
    fun `只有主按钮或没有按钮时配色不出错`() {
        val only = paramsLarge(listOf("保存")).paramV2().getJSONArray("textButton")
        assertEquals(1, only.length())
        assertEquals(SuperIslandNotifier.PRIMARY_BUTTON_BG, only.getJSONObject(0).getString("actionBgColor"))
        assertEquals(0, paramsLarge(emptyList()).paramV2().getJSONArray("textButton").length())
    }

    @Test
    fun `按钮的action与extras里的键同名`() {
        val buttons = paramsLarge().paramV2().getJSONArray("textButton")
        // SystemUI 按 action 键名到 miui.focus.actions 里取 PendingIntent：键名对不上，按钮点了没反应
        assertEquals(SuperIslandNotifier.textButtonActionKey(0), buttons.getJSONObject(0).getString("action"))
        assertEquals(SuperIslandNotifier.textButtonActionKey(1), buttons.getJSONObject(1).getString("action"))
        assertTrue(SuperIslandNotifier.textButtonActionKey(0) != SuperIslandNotifier.textButtonActionKey(1))
    }

    @Test
    fun `按钮超过官方上限时只保留前两个`() {
        assertEquals(2, paramsLarge(listOf("忽略", "保存", "多余")).paramV2().getJSONArray("textButton").length())
    }

    @Test
    fun `换成按钮组件4后不再带底栏`() {
        // 模板按组件组合识别：底栏（hintInfo）是另一套按钮组件，混着发会被判成别的模板
        assertTrue(!paramsLarge().paramV2().has("hintInfo"))
    }

    // ── 协议 3「新图文组件 + 按钮组件 1」：记账提醒，右侧一个「去记账」文字按钮 ──

    private fun paramsSide(): JSONObject = JSONObject(
        SuperIslandNotifier.islandParamsJsonV3SideButton(
            title = "今天还没记账",
            content = "趁还记得，把今天的收支补上吧",
            businessTag = "record_reminder",
            ticker = "今天还没记账",
            buttonTitle = "去记账",
        ),
    )

    @Test
    fun `提醒卡是新图文组件加右侧文字按钮`() {
        val v2 = paramsSide().paramV2()
        val card = v2.getJSONObject("iconTextInfo")
        assertEquals("今天还没记账", card.getString("title"))
        assertEquals("趁还记得，把今天的收支补上吧", card.getString("content"))
        // 0 = 静态图标；深色模式取 srcDark，缺了图标整块隐藏
        val icon = card.getJSONObject("animIconInfo")
        assertEquals(0, icon.getInt("type"))
        assertEquals("miui.focus.pic_app", icon.getString("src"))
        assertEquals("miui.focus.pic_app", icon.getString("srcDark"))
        val actions = v2.getJSONArray("actions")
        assertEquals(1, actions.length())
        val button = actions.getJSONObject(0)
        // 2 = 文字按钮：不是 2 就按图标按钮渲染，没有图就是一片空白
        assertEquals(2, button.getInt("type"))
        assertEquals("去记账", button.getString("actionTitle"))
        // 点击靠 extras 里同名键的 PendingIntent，键名对不上按钮点了没反应
        assertEquals(SuperIslandNotifier.textButtonActionKey(0), button.getString("action"))
    }

    @Test
    fun `提醒卡只带这一组组件不与别的模板混搭`() {
        // 系统按「有哪个对象」给三个区域各选模块，多带一个就凑成别的模板
        val v2 = paramsSide().paramV2()
        for (key in listOf("picInfo", "baseInfo", "hintInfo", "textButton")) {
            assertTrue("不该带 $key", !v2.has(key))
        }
    }

    @Test
    fun `提醒卡沿用已验证的浮出字段与摘要态岛`() {
        val json = paramsSide()
        val v2 = json.paramV2()
        assertEquals(3, v2.getInt("protocol"))
        assertEquals("reopen", v2.getString("reopen"))
        assertTrue(v2.getBoolean("islandFirstFloat"))
        assertEquals("今天还没记账", v2.getString("ticker"))
        val island = json.island()
        assertEquals(1, island.getInt("islandProperty"))
        val text = island.getJSONObject("bigIslandArea").getJSONObject("imageTextInfoRight")
            .getJSONObject("textInfo")
        assertEquals("今天还没记账", text.getString("title"))
        assertEquals("趁还记得，把今天的收支补上吧", text.getString("content"))
    }

    // ── 协议 3「文本组件1 + 识别图形组件1 + 进度组件2」：预算提醒 ──

    private fun paramsProgress(customIcon: Boolean = true, percent: Int = 85): JSONObject = JSONObject(
        SuperIslandNotifier.islandParamsJsonV3Progress(
            progressCard = SuperIslandNotifier.ProgressCard(
                content = "餐饮（本月）",
                subContent = "剩余 50.00",
                title = "已用 85%",
                extraTitle = "即将超支",
                percent = percent,
                accentColor = "#FF9500",
                customIcon = customIcon,
            ),
            businessTag = "budget_alert",
            ticker = "餐饮 85%",
        ),
    )

    @Test
    fun `预算卡是次要文本行在上的文本组件1`() {
        val base = paramsProgress().paramV2().getJSONObject("baseInfo")
        // 1 = 次要文本行在上；2 会把主要文本行翻到上面
        assertEquals(1, base.getInt("type"))
        assertEquals("已用 85%", base.getString("title"))
        assertEquals("即将超支", base.getString("extraTitle"))
        assertEquals("餐饮（本月）", base.getString("content"))
        assertEquals("剩余 50.00", base.getString("subContent"))
        // 次要文本行靠「|」分开两段灰字；主要文本行的状态靠强调色区分，不加竖线
        assertTrue(base.getBoolean("showContentDivider"))
        assertTrue(!base.getBoolean("showDivider"))
        // 补充文本与进度条同一个强调色；深色模式取带 Dark 后缀的那套
        assertEquals("#FF9500", base.getString("colorExtraTitle"))
        assertEquals("#FF9500", base.getString("colorExtraTitleDark"))
    }

    @Test
    fun `预算卡右上角图标总预算用应用图标分类预算用类别图标`() {
        fun icon(customIcon: Boolean) = paramsProgress(customIcon).paramV2().getJSONObject("picInfo")
        // 1 = 识别图形组件（右上角小图标）
        assertEquals(1, icon(true).getInt("type"))
        assertEquals("miui.focus.pic_app", icon(false).getString("pic"))
        assertEquals("miui.focus.pic_category", icon(true).getString("pic"))
        assertEquals("miui.focus.pic_category_dark", icon(true).getString("picDark"))
    }

    @Test
    fun `预算卡的进度是不带图标的进度组件2`() {
        val progress = paramsProgress(percent = 130).paramV2().getJSONObject("progressInfo")
        // 超支时百分比可能 >100，进度条最多铺满
        assertEquals(100, progress.getInt("progress"))
        // colorProgress 为空系统不认这个组件；多带任何 picXXX 字段就变成要全套素材的进度组件 1
        assertEquals("#FF9500", progress.getString("colorProgress"))
        val keys = mutableListOf<String>()
        progress.keys().forEach { keys += it }
        assertEquals(setOf("progress", "colorProgress"), keys.toSet())
    }

    @Test
    fun `预算卡只带这三个组件并沿用浮出字段`() {
        val json = paramsProgress()
        val v2 = json.paramV2()
        for (key in listOf("iconTextInfo", "actions", "textButton", "hintInfo")) {
            assertTrue("不该带 $key", !v2.has(key))
        }
        assertEquals("reopen", v2.getString("reopen"))
        assertEquals("餐饮 85%", v2.getString("ticker"))
        // 摘要态岛：主要文本行 + 次要文本 1，左侧图标与卡片右上角保持一致
        val area = json.island().getJSONObject("bigIslandArea")
        assertEquals("miui.focus.pic_category", area.getJSONObject("imageTextInfoLeft").getJSONObject("picInfo").getString("pic"))
        assertEquals(
            "miui.focus.pic_app",
            paramsProgress(customIcon = false).island().getJSONObject("bigIslandArea")
                .getJSONObject("imageTextInfoLeft").getJSONObject("picInfo").getString("pic"),
        )
        // 小岛只剩图标，固定用应用图标
        assertEquals("miui.focus.pic_app", json.island().getJSONObject("smallIslandArea").getJSONObject("picInfo").getString("pic"))
        val text = area.getJSONObject("imageTextInfoRight").getJSONObject("textInfo")
        assertEquals("已用 85%", text.getString("title"))
        assertEquals("餐饮（本月）", text.getString("content"))
    }
}
