package com.iji.app.data.repository

import com.iji.app.data.model.Category
import com.iji.app.data.model.TransactionType
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 出厂分类目录（旧版里硬编码在 `CategoryCatalog` 里的那批常量）。
 *
 * **现在只是"种子数据"**：首次启动时被写进 [CategoryStore]，之后与用户自建分类完全同权，
 * 可改名、可删除、可排序；[Category.builtin] 仅用于「恢复默认分类」时重建这批初始内容。
 *
 * 两个与旧版不同的地方（都是修 bug，不是行为变化）：
 * 1. 收入的「其他」id 由 `other` 改为 `other-income` —— 旧版支出/收入共用 `other`，
 *    索引去重时后者被丢弃，导致改收入「其他」实际改到支出那条（DB v22 已迁移引用）。
 * 2. `lend` / `borrow` / `transfer` 带上 [Category.semantic]，业务判定不再依赖 id 前缀。
 */
object CategoryDefaults {

    /** 柔化彩度门槛（OKLCH）：低于此值的灰/浅粉/深色不属于彩噪，原样返回 */
    private const val SOFTEN_CHROMA_GATE = 0.05

    /** 柔化目标彩度（OKLCH）：Material You 主色档水平 */
    private const val SOFTEN_CHROMA_TARGET = 0.115

    /** 白字对比度下限：过亮的彩色压到此线（分类图标是彩底白字） */
    private const val SOFTEN_CONTRAST_FLOOR = 2.55

    // 出厂分类色：原版高饱和色板。「柔化」是分类管理页里的可选动作，不强制。
    private const val C_EXPENSE_FOOD = 0xFFFF6B35
    private const val C_EXPENSE_TRANSPORT = 0xFF3B82F6
    private const val C_EXPENSE_SHOPPING = 0xFF8B5CF6
    private const val C_EXPENSE_HOME = 0xFF10B981
    private const val C_EXPENSE_FUN = 0xFFEC4899
    private const val C_EXPENSE_MEDICAL = 0xFFEF4444
    private const val C_EXPENSE_SOCIAL = 0xFFF43F5E
    private const val C_EXPENSE_EDUCATION = 0xFF6366F1
    private const val C_EXPENSE_TRAVEL = 0xFF06B6D4
    private const val C_BORROW_LEND = 0xFFF59E0B
    private const val C_NEUTRAL = 0xFF9CA3AF

    private const val C_INCOME_SALARY = 0xFF10B981
    private const val C_INCOME_INVEST = 0xFF3B82F6
    private const val C_INCOME_REDPACKET = 0xFFEF4444
    private const val C_INCOME_REIMBURSE = 0xFF8B5CF6

    // 柔化目标色板：由下方 OKLCH 管线的实际输出钉死——跨实现浮点差会差 1 LSB，不能手算。
    private const val S_FOOD = 0xFFDD8669
    private const val S_TRANSPORT = 0xFF5D87CC
    private const val S_SHOPPING = 0xFF8574C0
    private const val S_HOME = 0xFF4FB388
    private const val S_FUN = 0xFFC77295
    private const val S_MEDICAL = 0xFFC76E67
    private const val S_SOCIAL = 0xFFCA6F75
    private const val S_EDUCATION = 0xFF6B74BF
    private const val S_TRAVEL = 0xFF2BB1CC
    private const val S_BORROW_LEND = 0xFFD2974D
    private const val S_TAG_TRAVEL = 0xFF4AA4D8

    /**
     * 一键柔化映射表：历代出厂/柔色 → 当前柔色板（含当前色板自映射）。
     * 命中即精确替换，柔化过任何一版的用户再点一次都收敛到当前柔色板；
     * 未命中的自定义色走 [softenCustom] 通用柔化。
     */
    val softenColorMap: Map<Long, Long> = mapOf(
        0xFFFF6B35L to S_FOOD,
        0xFF3B82F6L to S_TRANSPORT,
        0xFF8B5CF6L to S_SHOPPING,
        0xFF10B981L to S_HOME,
        0xFFEC4899L to S_FUN,
        0xFFEF4444L to S_MEDICAL,
        0xFFF43F5EL to S_SOCIAL,
        0xFF6366F1L to S_EDUCATION,
        0xFF06B6D4L to S_TRAVEL,
        0xFFF59E0BL to S_BORROW_LEND,
        // 初代柔色（S=0.45 灰调）
        0xFFCC947CL to S_FOOD,
        0xFF84A0D0L to S_TRANSPORT,
        0xFFA490D4L to S_SHOPPING,
        0xFF44B490L to S_HOME,
        0xFFD48CB0L to S_FUN,
        0xFFD49090L to S_MEDICAL,
        0xFFD48C98L to S_SOCIAL,
        0xFF9090D4L to S_EDUCATION,
        0xFF50ACBCL to S_TRAVEL,
        0xFFC09C5CL to S_BORROW_LEND,
        0xFF68A8C4L to S_TAG_TRAVEL,
        // 二代柔色（HSL S=0.60）
        0xFFDC9074L to S_FOOD,
        0xFF80A4E0L to S_TRANSPORT,
        0xFFA084E0L to S_SHOPPING,
        0xFF2CB888L to S_HOME,
        0xFFE084B0L to S_FUN,
        0xFFE08484L to S_MEDICAL,
        0xFFE08494L to S_SOCIAL,
        0xFF8488E0L to S_EDUCATION,
        0xFF30B0C8L to S_TRAVEL,
        0xFFD0983CL to S_BORROW_LEND,
        0xFF54ACD4L to S_TAG_TRAVEL,
        // 当前柔色板自映射：已柔化用户再点不计变更数
        S_FOOD to S_FOOD,
        S_TRANSPORT to S_TRANSPORT,
        S_SHOPPING to S_SHOPPING,
        S_HOME to S_HOME,
        S_FUN to S_FUN,
        S_MEDICAL to S_MEDICAL,
        S_SOCIAL to S_SOCIAL,
        S_EDUCATION to S_EDUCATION,
        S_TRAVEL to S_TRAVEL,
        S_BORROW_LEND to S_BORROW_LEND,
        S_TAG_TRAVEL to S_TAG_TRAVEL,
    )

    /** 分类编辑页的快捷色板：与出厂种子同一套高饱和色 + 中性灰 */
    val pickerPalette: List<Long> = listOf(
        C_EXPENSE_TRANSPORT, C_EXPENSE_FOOD, C_EXPENSE_HOME, C_EXPENSE_SHOPPING,
        C_EXPENSE_MEDICAL, C_EXPENSE_SOCIAL, C_EXPENSE_EDUCATION, C_EXPENSE_TRAVEL,
        C_BORROW_LEND, C_EXPENSE_FUN, C_NEUTRAL,
    )

    /**
     * 自定义色通用柔化（出厂历史色走 [softenColorMap]，不走这里）：OKLCH 空间把彩度
     * 钳到 Material You 主色档；出 sRGB 色域时降彩度迁就（硬钳通道会把青色挤成草绿）；
     * 亮度只压不抬，低彩度（灰/浅粉/深色）原样返回。迭代到不动点，点两次 == 点一次。
     */
    fun softenCustom(color: Long): Long {
        var current = color
        repeat(4) {
            val next = softenOnce(current)
            if (next == current) return current
            current = next
        }
        return current
    }

    private fun softenOnce(color: Long): Long {
        val r = ((color shr 16) and 0xFF) / 255.0
        val g = ((color shr 8) and 0xFF) / 255.0
        val b = (color and 0xFF) / 255.0
        val (l0, c0, h) = rgbToOklch(r, g, b)
        if (c0 <= SOFTEN_CHROMA_GATE) return color
        val cTarget = minOf(c0, SOFTEN_CHROMA_TARGET)
        val l = if (whiteContrast(r, g, b) >= SOFTEN_CONTRAST_FLOOR) {
            l0
        } else {
            solveLightnessForContrast(l0, cTarget, h)
        }
        return lchToBytes(l, gamutFit(l, cTarget, h), h)
    }

    /** 亮度二分：在 (0.3, l0] 内找到白字对比度恰好达标的最亮 L（只压不抬，故上界是原亮度） */
    private fun solveLightnessForContrast(l0: Double, cTarget: Double, h: Double): Double {
        var lo = 0.30
        var hi = l0
        repeat(48) {
            val mid = (lo + hi) / 2.0
            val rgb = lchToRgb(mid, gamutFit(mid, cTarget, h), h)
            if (whiteContrast(rgb[0], rgb[1], rgb[2]) >= SOFTEN_CONTRAST_FLOOR) {
                lo = mid
            } else {
                hi = mid
            }
        }
        return lo
    }

    /** 目标彩度超出 sRGB 色域时二分降彩度 */
    private fun gamutFit(l: Double, cMax: Double, h: Double): Double {
        if (inGamut(l, cMax, h)) return cMax
        var lo = 0.0
        var hi = cMax
        repeat(40) {
            val mid = (lo + hi) / 2.0
            if (inGamut(l, mid, h)) lo = mid else hi = mid
        }
        return lo
    }

    private fun inGamut(l: Double, c: Double, h: Double): Boolean {
        val (r, g, b) = oklchToLinear(l, c, h)
        val e = 1e-4
        return r >= -e && r <= 1 + e && g >= -e && g <= 1 + e && b >= -e && b <= 1 + e
    }

    private fun lchToBytes(l: Double, c: Double, h: Double): Long {
        val rgb = lchToRgb(l, c, h)
        fun byte(v: Double): Long = (v * 255.0).roundToInt().coerceIn(0, 255).toLong()
        return 0xFF000000L or (byte(rgb[0]) shl 16) or (byte(rgb[1]) shl 8) or byte(rgb[2])
    }

    /** OKLCH → 0..1 sRGB（gamma 已编码，越界通道钳回色域内） */
    private fun lchToRgb(l: Double, c: Double, h: Double): DoubleArray {
        val (r, g, b) = oklchToLinear(l, c, h)
        fun encode(v: Double): Double {
            val clamped = v.coerceIn(0.0, 1.0)
            return if (clamped <= 0.0031308) clamped * 12.92 else 1.055 * Math.pow(clamped, 1 / 2.4) - 0.055
        }
        return doubleArrayOf(encode(r), encode(g), encode(b))
    }

    private fun whiteContrast(r: Double, g: Double, b: Double): Double {
        fun linear(c: Double) = if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        val lum = 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
        return 1.05 / (lum + 0.05)
    }

    /** sRGB → OKLCH（OKLab）。返回 [L, C, hue(rad)] */
    private fun rgbToOklch(r: Double, g: Double, b: Double): DoubleArray {
        fun linear(c: Double) = if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        val lr = linear(r)
        val lg = linear(g)
        val lb = linear(b)
        val l = 0.4122214708 * lr + 0.5363325363 * lg + 0.0514459929 * lb
        val m = 0.2119034982 * lr + 0.6806995451 * lg + 0.1073969566 * lb
        val s = 0.0883024619 * lr + 0.2817188376 * lg + 0.6299787005 * lb
        val lRoot = Math.cbrt(l)
        val mRoot = Math.cbrt(m)
        val sRoot = Math.cbrt(s)
        val lum = 0.2104542553 * lRoot + 0.7936177850 * mRoot - 0.0040720468 * sRoot
        val a = 1.9779984951 * lRoot - 2.4285922050 * mRoot + 0.4505937099 * sRoot
        val b2 = 0.0259040371 * lRoot + 0.7827717662 * mRoot - 0.8086757660 * sRoot
        // 用 OKLab 的 b2 分量算彩度——外层参数 b 是蓝通道，遮蔽写错彩度恒超标
        return doubleArrayOf(lum, sqrt(a * a + b2 * b2), atan2(b2, a))
    }

    private fun oklchToLinear(l: Double, c: Double, h: Double): DoubleArray {
        val a = c * cos(h)
        val b = c * sin(h)
        val lRoot = l + 0.3963377774 * a + 0.2158037573 * b
        val mRoot = l - 0.1055613458 * a - 0.0638541728 * b
        val sRoot = l - 0.0894841775 * a - 1.2914855480 * b
        val ll = lRoot * lRoot * lRoot
        val mm = mRoot * mRoot * mRoot
        val ss = sRoot * sRoot * sRoot
        return doubleArrayOf(
            4.0767416621 * ll - 3.3077115913 * mm + 0.2309699292 * ss,
            -1.2684380046 * ll + 2.6097574011 * mm - 0.3413193965 * ss,
            -0.0041960863 * ll - 0.7034186147 * mm + 1.7076147010 * ss,
        )
    }

    /** 借出 / 借入的语义标记：资产页借此判断方向，用户改名/搬父级都不会失效 */
    const val SEMANTIC_LEND = "lend"
    const val SEMANTIC_BORROW = "borrow"
    const val SEMANTIC_TRANSFER = "transfer"

    private val expenses = listOf(
        Category("food", "餐饮", C_EXPENSE_FOOD, TransactionType.EXPENSE),
        Category("food-meal", "正餐", C_EXPENSE_FOOD, TransactionType.EXPENSE, parentId = "food"),
        Category("food-snack", "零食", C_EXPENSE_FOOD, TransactionType.EXPENSE, parentId = "food"),
        Category("food-drink", "饮品", C_EXPENSE_FOOD, TransactionType.EXPENSE, parentId = "food"),
        Category("food-grocery", "食材", C_EXPENSE_FOOD, TransactionType.EXPENSE, parentId = "food"),
        Category("food-breakfast", "早餐", C_EXPENSE_FOOD, TransactionType.EXPENSE, parentId = "food"),
        Category("food-takeout", "外卖", C_EXPENSE_FOOD, TransactionType.EXPENSE, parentId = "food"),
        Category("food-fruit", "水果", C_EXPENSE_FOOD, TransactionType.EXPENSE, parentId = "food"),
        Category("food-midnight", "夜宵", C_EXPENSE_FOOD, TransactionType.EXPENSE, parentId = "food"),
        Category("transport", "交通", C_EXPENSE_TRANSPORT, TransactionType.EXPENSE),
        Category("transport-subway", "地铁", C_EXPENSE_TRANSPORT, TransactionType.EXPENSE, parentId = "transport"),
        Category("transport-bus", "公交", C_EXPENSE_TRANSPORT, TransactionType.EXPENSE, parentId = "transport"),
        Category("transport-taxi", "打车", C_EXPENSE_TRANSPORT, TransactionType.EXPENSE, parentId = "transport"),
        Category("transport-fuel", "加油", C_EXPENSE_TRANSPORT, TransactionType.EXPENSE, parentId = "transport"),
        Category("transport-train", "火车", C_EXPENSE_TRANSPORT, TransactionType.EXPENSE, parentId = "transport"),
        Category("transport-hsr", "高铁", C_EXPENSE_TRANSPORT, TransactionType.EXPENSE, parentId = "transport"),
        Category("transport-plane", "飞机", C_EXPENSE_TRANSPORT, TransactionType.EXPENSE, parentId = "transport"),
        Category("transport-park", "停车", C_EXPENSE_TRANSPORT, TransactionType.EXPENSE, parentId = "transport"),
        Category("shopping", "购物", C_EXPENSE_SHOPPING, TransactionType.EXPENSE),
        Category("shopping-clothes", "服饰", C_EXPENSE_SHOPPING, TransactionType.EXPENSE, parentId = "shopping"),
        Category("shopping-daily", "日用品", C_EXPENSE_SHOPPING, TransactionType.EXPENSE, parentId = "shopping"),
        Category("shopping-digital", "数码", C_EXPENSE_SHOPPING, TransactionType.EXPENSE, parentId = "shopping"),
        Category("shopping-beauty", "美妆", C_EXPENSE_SHOPPING, TransactionType.EXPENSE, parentId = "shopping"),
        Category("shopping-bag", "鞋包", C_EXPENSE_SHOPPING, TransactionType.EXPENSE, parentId = "shopping"),
        Category("shopping-baby", "母婴", C_EXPENSE_SHOPPING, TransactionType.EXPENSE, parentId = "shopping"),
        Category("shopping-book", "书籍", C_EXPENSE_SHOPPING, TransactionType.EXPENSE, parentId = "shopping"),
        Category("home", "居住", C_EXPENSE_HOME, TransactionType.EXPENSE),
        Category("home-rent", "房租", C_EXPENSE_HOME, TransactionType.EXPENSE, parentId = "home"),
        Category("home-util", "水电煤", C_EXPENSE_HOME, TransactionType.EXPENSE, parentId = "home"),
        Category("home-network", "宽带", C_EXPENSE_HOME, TransactionType.EXPENSE, parentId = "home"),
        Category("home-property", "物业", C_EXPENSE_HOME, TransactionType.EXPENSE, parentId = "home"),
        Category("home-repair", "维修", C_EXPENSE_HOME, TransactionType.EXPENSE, parentId = "home"),
        Category("home-housekeeping", "家政", C_EXPENSE_HOME, TransactionType.EXPENSE, parentId = "home"),
        Category("fun", "娱乐", C_EXPENSE_FUN, TransactionType.EXPENSE),
        Category("fun-movie", "电影", C_EXPENSE_FUN, TransactionType.EXPENSE, parentId = "fun"),
        Category("fun-game", "游戏", C_EXPENSE_FUN, TransactionType.EXPENSE, parentId = "fun"),
        Category("fun-travel", "游玩", C_EXPENSE_FUN, TransactionType.EXPENSE, parentId = "fun"),
        Category("fun-ktv", "KTV", C_EXPENSE_FUN, TransactionType.EXPENSE, parentId = "fun"),
        Category("fun-show", "演出", C_EXPENSE_FUN, TransactionType.EXPENSE, parentId = "fun"),
        Category("fun-sport", "运动", C_EXPENSE_FUN, TransactionType.EXPENSE, parentId = "fun"),
        Category("medical", "医疗", C_EXPENSE_MEDICAL, TransactionType.EXPENSE),
        Category("medical-outpatient", "门诊", C_EXPENSE_MEDICAL, TransactionType.EXPENSE, parentId = "medical"),
        Category("medical-drug", "药品", C_EXPENSE_MEDICAL, TransactionType.EXPENSE, parentId = "medical"),
        Category("medical-hospital", "住院", C_EXPENSE_MEDICAL, TransactionType.EXPENSE, parentId = "medical"),
        Category("medical-health", "保健", C_EXPENSE_MEDICAL, TransactionType.EXPENSE, parentId = "medical"),
        Category("social", "人情", C_EXPENSE_SOCIAL, TransactionType.EXPENSE),
        Category("social-treat", "请客", C_EXPENSE_SOCIAL, TransactionType.EXPENSE, parentId = "social"),
        Category("social-gift", "礼物", C_EXPENSE_SOCIAL, TransactionType.EXPENSE, parentId = "social"),
        Category("social-wedding", "喜事", C_EXPENSE_SOCIAL, TransactionType.EXPENSE, parentId = "social"),
        Category("education", "教育", C_EXPENSE_EDUCATION, TransactionType.EXPENSE),
        Category("education-tuition", "学费", C_EXPENSE_EDUCATION, TransactionType.EXPENSE, parentId = "education"),
        Category("education-book", "书本", C_EXPENSE_EDUCATION, TransactionType.EXPENSE, parentId = "education"),
        Category("education-training", "培训", C_EXPENSE_EDUCATION, TransactionType.EXPENSE, parentId = "education"),
        Category("travel", "旅行", C_EXPENSE_TRAVEL, TransactionType.EXPENSE),
        Category("travel-flight", "机票", C_EXPENSE_TRAVEL, TransactionType.EXPENSE, parentId = "travel"),
        Category("travel-hotel", "酒店", C_EXPENSE_TRAVEL, TransactionType.EXPENSE, parentId = "travel"),
        Category("travel-ticket", "门票", C_EXPENSE_TRAVEL, TransactionType.EXPENSE, parentId = "travel"),
        Category("lend", "借出", C_BORROW_LEND, TransactionType.EXPENSE, semantic = SEMANTIC_LEND),
        Category("lend-loan", "借款", C_BORROW_LEND, TransactionType.EXPENSE, parentId = "lend"),
        Category("other", "其他", C_NEUTRAL, TransactionType.EXPENSE),
    )

    private val incomes = listOf(
        Category("salary", "工资", C_INCOME_SALARY, TransactionType.INCOME),
        Category("salary-bonus", "奖金", C_INCOME_SALARY, TransactionType.INCOME, parentId = "salary"),
        Category("salary-allowance", "津贴", C_INCOME_SALARY, TransactionType.INCOME, parentId = "salary"),
        Category("invest", "理财", C_INCOME_INVEST, TransactionType.INCOME),
        Category("invest-interest", "利息", C_INCOME_INVEST, TransactionType.INCOME, parentId = "invest"),
        Category("invest-dividend", "分红", C_INCOME_INVEST, TransactionType.INCOME, parentId = "invest"),
        Category("redpacket", "红包", C_INCOME_REDPACKET, TransactionType.INCOME),
        Category("redpacket-lottery", "中奖", C_INCOME_REDPACKET, TransactionType.INCOME, parentId = "redpacket"),
        Category("reimburse", "报销", C_INCOME_REIMBURSE, TransactionType.INCOME),
        Category("borrow", "借入", C_BORROW_LEND, TransactionType.INCOME, semantic = SEMANTIC_BORROW),
        Category("other-income", "其他", C_NEUTRAL, TransactionType.INCOME),
    )

    private val transfers = listOf(
        Category("transfer", "转账", 0xFF6B7280, TransactionType.TRANSFER, semantic = SEMANTIC_TRANSFER),
    )

    /**
     * 出厂目录：三个类型各自按数组顺序编号 `sortOrder`，并统一打上 `builtin = true`。
     * 一级/二级共用一条 sortOrder 序列不影响展示——渲染时是同层级内比较。
     */
    val all: List<Category> = (expenses + incomes + transfers)
        .mapIndexed { index, category -> category.copy(sortOrder = index, builtin = true) }

    /** 「其他」的 id（删除分类时的迁移目标）；收入侧单独一个 id，见类注释 */
    fun fallbackId(type: TransactionType): String = when (type) {
        TransactionType.INCOME -> "other-income"
        else -> "other"
    }
}
