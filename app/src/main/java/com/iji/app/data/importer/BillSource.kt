package com.iji.app.data.importer

/** 账单文件的来源类型，决定用哪个解析器。 */
enum class BillKind {
    /** 按内容指纹自动判断 */
    AUTO,

    /** 本项目的通用 CSV（表头：日期,类型,分类,金额,账户,标签,备注…） */
    CSV_COMMON,

    /** 微信支付账单 CSV */
    CSV_WECHAT,

    /** 支付宝交易记录 CSV */
    CSV_ALIPAY,

    /** 蜜蜂记账 CSV */
    CSV_BEECOUNT,

    /** 小青账 CSV */
    CSV_XIAOQING,

    /** 飞鸭记账 CSV */
    CSV_FEIYA,

    /** 钱迹导出的 JSON 数组 */
    QIANJI_JSON,

    /** 一木记账 xlsx */
    XLSX_YIMU,

    /** 小米钱包 xlsx */
    XLSX_XIAOMI,

    /** 咔皮记账 xlsx */
    XLSX_KAPI,
}

private val TEXT_MIMES = arrayOf(
    "text/*",
    "text/csv",
    "application/csv",
    // 很多 CSV 导出把自己标成 ms-excel，不写这个会选不到文件
    "application/vnd.ms-excel",
)

private val XLSX_MIMES = arrayOf(
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "*/*",
)

private val JSON_MIMES = arrayOf("application/json", "text/plain", "*/*")

/**
 * 「选择导入来源」列表的一行。
 *
 * mimes 直接给系统文件选择器做过滤：选一木/小米/咔皮时只放行表格，选文本类时只放行
 * text —— 避免用户选到不支持的文件再回来换。
 */
enum class BillSource(val label: String, val kind: BillKind, val mimes: Array<String>) {
    AUTO("自动识别", BillKind.AUTO, TEXT_MIMES + XLSX_MIMES),
    COMMON_CSV("通用 CSV", BillKind.CSV_COMMON, TEXT_MIMES),
    WECHAT("微信账单 (CSV / xlsx)", BillKind.CSV_WECHAT, TEXT_MIMES + XLSX_MIMES),
    ALIPAY("支付宝账单 (CSV)", BillKind.CSV_ALIPAY, TEXT_MIMES),
    QIANJI("钱迹 (JSON)", BillKind.QIANJI_JSON, JSON_MIMES),
    BEECOUNT("蜜蜂记账 (CSV)", BillKind.CSV_BEECOUNT, TEXT_MIMES),
    XIAOQING("小青账 (CSV)", BillKind.CSV_XIAOQING, TEXT_MIMES),
    FEIYA("飞鸭记账 (CSV)", BillKind.CSV_FEIYA, TEXT_MIMES),
    // 一木导出常见 .xls 但也有 .xlsx，POI 按魔数都能读，后缀如实标两种
    YIMU("一木记账 (xls / xlsx)", BillKind.XLSX_YIMU, XLSX_MIMES),
    XIAOMI("小米钱包 (xlsx)", BillKind.XLSX_XIAOMI, XLSX_MIMES),
    KAPI("咔皮记账 (xlsx)", BillKind.XLSX_KAPI, XLSX_MIMES),
    ;

    /** 二进制表格来源需要走 Sheet 解析，文本来源走 Text 解析 */
    val isSpreadsheet: Boolean
        get() = kind == BillKind.XLSX_YIMU || kind == BillKind.XLSX_XIAOMI || kind == BillKind.XLSX_KAPI
}