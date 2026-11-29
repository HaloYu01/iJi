package com.iji.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 一键柔化纯逻辑单测。约定：出厂默认 = 原版高饱和色板（柔化是可选动作）；
 * 柔化输出必须收敛（点两次 == 点一次）；白字对比度 ≥2.5 只约束柔化输出，原版色板不受此限。
 */
class CategoryDefaultsSoftenTest {

    /** WCAG 相对亮度 → 与白色的对比度 */
    private fun contrastAgainstWhite(color: Long): Double {
        fun channel(v: Long): Double {
            val c = v / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        val l = 0.2126 * channel((color shr 16) and 0xFF) +
            0.7152 * channel((color shr 8) and 0xFF) +
            0.0722 * channel(color and 0xFF)
        return 1.05 / (l + 0.05)
    }

    @Test
    fun softenCustom_convergesOnFactorySoftenPalette() {
        // 点两次 == 点一次：取整抖动可能让首次输出差 1 LSB，二次必须稳定
        (CategoryDefaults.softenColorMap.values + CategoryDefaults.pickerPalette).forEach { color ->
            val once = CategoryDefaults.softenCustom(color)
            assertEquals(
                "0x%06X 再次柔化不应继续变化".format(color.toInt()),
                once,
                CategoryDefaults.softenCustom(once),
            )
        }
    }

    @Test
    fun softenColorMap_coversEveryFactoryChromaticColor() {
        // 出厂目录里所有高彩度色（含未来新增分类）都必须能被一键柔化精确映射；
        // 灰类（转账/其他）彩度为 0，柔化时原样保留，不需要 key
        val chromatic = CategoryDefaults.all.map { it.color }.distinct()
            .filter { c ->
                val max = maxOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
                val min = minOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
                (max - min) > 0x2F // ≈0.186，厂色里最淡的高饱和色也远高于此
            }
        assertTrue("出厂目录里应当存在高饱和色（默认=原版色板）", chromatic.isNotEmpty())
        chromatic.forEach { color ->
            val mapped = CategoryDefaults.softenColorMap[color]
            assertNotNull("出厂色 0x%06X 必须在柔化映射表内".format(color.toInt()), mapped)
            assertTrue(
                "柔化后的 0x%06X 白字对比度不得低于 2.5".format(mapped!!.toInt()),
                contrastAgainstWhite(mapped) >= 2.5,
            )
        }
    }

    @Test
    fun softenColorMap_upgradesEveryHistoricSoftenPalette() {
        // 历代柔色（S=0.45 初代灰调 / HSL S=0.60 一日版）：已柔化过的用户再点一次
        // 必须直接升到当前莫奈柔色板，而不是被「已是柔色」挡在门外
        val historic = listOf(
            0xFFCC947CL, 0xFF84A0D0L, 0xFFA490D4L, 0xFF44B490L, 0xFFD48CB0L,
            0xFFD49090L, 0xFFD48C98L, 0xFF9090D4L, 0xFF50ACBCL, 0xFFC09C5CL, 0xFF68A8C4L,
            0xFFDC9074L, 0xFF80A4E0L, 0xFFA084E0L, 0xFF2CB888L, 0xFFE084B0L,
            0xFFE08484L, 0xFFE08494L, 0xFF8488E0L, 0xFF30B0C8L, 0xFFD0983CL, 0xFF54ACD4L,
        )
        historic.forEach { old ->
            val mapped = CategoryDefaults.softenColorMap[old]
            assertNotNull("历史柔色 0x%06X 必须在映射表内".format(old.toInt()), mapped)
            assertNotEquals("历史柔色 0x%06X 必须映射到不同的新值".format(old.toInt()), old, mapped)
            assertTrue(contrastAgainstWhite(mapped!!) >= 2.5)
        }
    }

    @Test
    fun softenCustom_desaturatesHighSaturationColor() {
        // 用户自选的高饱和红：柔化后仍是红系（R 最大）、可读、且再次柔化不再变化
        val softened = CategoryDefaults.softenCustom(0xFFEF4444L)
        assertNotEquals(0xFFEF4444L, softened)
        assertTrue(((softened shr 16) and 0xFF) > ((softened shr 8) and 0xFF))
        assertTrue(((softened shr 16) and 0xFF) > (softened and 0xFF))
        assertTrue(contrastAgainstWhite(softened) >= 2.5)
        assertEquals(softened, CategoryDefaults.softenCustom(softened))
    }

    @Test
    fun softenCustom_keepsLowChromaColorsUntouched() {
        // 中性灰
        assertEquals(0xFF9CA3AFL, CategoryDefaults.softenCustom(0xFF9CA3AFL))
        // 高亮度浅粉：HSL 饱和度会高估它，跨度门槛必须放行
        assertEquals(0xFFF2D7DCL, CategoryDefaults.softenCustom(0xFFF2D7DCL))
        // 深色（对比度高、不构成彩噪）
        assertEquals(0xFF16202EL, CategoryDefaults.softenCustom(0xFF16202EL))
    }
}
