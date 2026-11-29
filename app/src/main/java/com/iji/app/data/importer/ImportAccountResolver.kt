package com.iji.app.data.importer

/**
 * 导入时的账户名计算：账单文件里的账户（微信零钱 / 招商银行…）多半在应用里还没有，
 * 导入前要先算出「会用到但不存在」的名字，由 ViewModel 补建账户，否则写账单时
 * adjustBalance 对着不存在的账户空转，余额永远对不上。
 *
 * 只做纯计算（trim / 去重 / 比对），建账户的动作在 MainViewModel.ensureImportAccounts。
 */
object ImportAccountResolver {

    /**
     * 这批导入实际会用到的账户名：整批指定了账户就以它为准（行内自带账户被覆盖），
     * 空则用每行自带的。去空格、去重、按首次出现顺序返回，空名跳过。
     */
    fun usedAccountNames(batchAccount: String, rowAccounts: Collection<String>): List<String> {
        val names = if (batchAccount.isNotBlank()) listOf(batchAccount) else rowAccounts
        return distinctNames(names)
    }

    /** 去空格、去重、保序、滤掉空名 */
    fun distinctNames(names: Collection<String>): List<String> {
        val seen = LinkedHashSet<String>()
        names.forEach { n ->
            val t = n.trim()
            if (t.isNotEmpty()) seen += t
        }
        return seen.toList()
    }

    /** [usedNames] 里尚不存在（与 existingNames 去空格后精确比对）的名字，保持传入顺序 */
    fun missingAccounts(usedNames: Collection<String>, existingNames: Collection<String>): List<String> {
        val existing = existingNames.map { it.trim() }.toHashSet()
        return distinctNames(usedNames).filter { it !in existing }
    }
}
