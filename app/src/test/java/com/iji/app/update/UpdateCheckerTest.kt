package com.iji.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「检查更新」的纯逻辑单测。
 *
 * 更新源是 GitHub 与 Gitee 的 Releases 接口（两家 tag_name / assets 字段同构）。版本比较、
 * x.x.x 格式与字段映射一旦写错，用户会被误导成「已经最新」或者下载到错的文件（比如把
 * Release 里附带的校验文件当安装包）；双源取最新版的合并逻辑写错会报错版本——都必须有测试锁住。
 */
class UpdateCheckerTest {

    // ── 版本比较 ──

    @Test
    fun isNewer_ignoresLeadingV() {
        assertTrue(UpdateChecker.isNewer("v1.1.0", "1.0.0"))
    }

    @Test
    fun isNewer_comparesNumericallyNotLexically() {
        // 字符串比较会得出 "1.9.9" > "1.10.0"，这正是要避免的
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.9"))
        assertFalse(UpdateChecker.isNewer("1.9.9", "1.10.0"))
    }

    @Test
    fun isNewer_equalOrOlderIsFalse() {
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("0.9.9", "1.0.0"))
    }

    @Test
    fun isNewer_missingSegmentsTreatedAsZero() {
        assertFalse(UpdateChecker.isNewer("1.0", "1.0.0"))
        assertTrue(UpdateChecker.isNewer("1.0.1", "1.0"))
    }

    @Test
    fun isNewer_prereleaseOfSameVersionIsNotNewer() {
        assertFalse(UpdateChecker.isNewer("1.1.0-beta", "1.1.0"))
    }

    // ── 内置更新源 ──

    @Test
    fun feeds_areBuiltInGithubAndGiteeRepos() {
        assertEquals(
            "https://api.github.com/repos/HaloYu01/iJi/releases/latest",
            UpdateChecker.GITHUB_FEED,
        )
        assertEquals(
            "https://gitee.com/api/v5/repos/HaloYu01/iJi-release/releases/latest",
            UpdateChecker.GITEE_FEED,
        )
    }

    // ── Releases 协议解析（GitHub / Gitee 通用）──

    @Test
    fun parseFeed_releasePayloadMapsAllFields() {
        val json = """
            {
              "tag_name": "v2.0.0",
              "body": "新版日志",
              "assets": [
                {"name": "sha256.txt", "size": 64,
                 "browser_download_url": "https://gitee.com/a/sha256.txt"},
                {"name": "iji-2.0.0.apk", "size": 12345678,
                 "browser_download_url": "https://gitee.com/a/iji-2.0.0.apk"}
              ]
            }
        """.trimIndent()
        val info = (UpdateChecker.parseFeed(json, "1.1.0") as UpdateChecker.CheckResult.Available).info
        assertEquals("2.0.0", info.version)
        assertEquals("新版日志", info.notes)
        // 附件里选 .apk，跳过校验文件
        assertEquals("https://gitee.com/a/iji-2.0.0.apk", info.downloadUrl)
        assertEquals("iji-2.0.0.apk", info.fileName)
        assertEquals(12345678L, info.sizeBytes)
        // Release 接口不带哈希
        assertEquals(null, info.sha256)
        assertTrue(info.hasApk)
    }

    @Test
    fun parseFeed_releaseWithoutApkFallsBackToFirstAsset() {
        val json = """
            {"tag_name":"2.0.0","body":"",
             "assets":[{"name":"iji.zip","size":1,"browser_download_url":"https://gitee.com/a/iji.zip"}]}
        """.trimIndent()
        val info = (UpdateChecker.parseFeed(json, "1.1.0") as UpdateChecker.CheckResult.Available).info
        assertEquals("https://gitee.com/a/iji.zip", info.downloadUrl)
        assertEquals("iji.zip", info.fileName)
    }

    @Test
    fun parseFeed_releaseWithoutAssetsFails() {
        val result = UpdateChecker.parseFeed("""{"tag_name":"v2.0.0","body":""}""", "1.1.0")
        assertTrue((result as UpdateChecker.CheckResult.Failed).reason.contains("下载地址"))
    }

    @Test
    fun parseFeed_releaseMissingVersionFails() {
        val result = UpdateChecker.parseFeed(
            """{"assets":[{"name":"a.apk","browser_download_url":"https://gitee.com/a.apk"}]}""",
            "1.1.0",
        )
        assertTrue((result as UpdateChecker.CheckResult.Failed).reason.contains("版本号"))
    }

    @Test
    fun parseFeed_releaseSameOrOlderIsUpToDate() {
        val body = """{"tag_name":"v1.2.0","assets":[{"name":"a.apk","browser_download_url":"https://gitee.com/a.apk"}]}"""
        assertEquals(UpdateChecker.CheckResult.UpToDate, UpdateChecker.parseFeed(body, "1.2.0"))
        assertEquals(UpdateChecker.CheckResult.UpToDate, UpdateChecker.parseFeed(body, "1.3.0"))
    }

    @Test
    fun parseFeed_releaseRejectsNonSemverTag() {
        // 约定只有 x.x.x；带后缀的 tag 一律拒绝，不能截断后误判
        for (tag in listOf("v1.0.0-beta", "1.0", "beta")) {
            val json = """{"tag_name":"$tag","assets":[{"name":"a.apk","browser_download_url":"https://gitee.com/a.apk"}]}"""
            assertTrue("$tag 应被拒绝", UpdateChecker.parseFeed(json, "1.0.0") is UpdateChecker.CheckResult.Failed)
        }
    }

    @Test
    fun parseFeed_notJsonFails() {
        assertTrue(UpdateChecker.parseFeed("<html>404</html>", "1.1.0") is UpdateChecker.CheckResult.Failed)
    }

    // ── 失败提示 ──

    @Test
    fun httpFailureReason_isActionable() {
        assertTrue(UpdateChecker.httpFailureReason(404).contains("404"))
        assertTrue(UpdateChecker.httpFailureReason(503).contains("503"))
        assertEquals("检查更新失败，请稍后重试", UpdateChecker.FAILURE_HINT)
    }

    // ── 双源结论合成（merge）──

    private fun feed(label: String) = UpdateChecker.Feed(label, "https://example.com/$label")

    private fun available(version: String, url: String = "https://example.com/a.apk") =
        UpdateChecker.CheckResult.Available(
            UpdateChecker.UpdateInfo(version, "n", url, "a.apk"),
        )

    @Test
    fun merge_picksNewestVersionAcrossSources() {
        // 两边都在线但版本不同步：提示版本号更新的那个，慢同步的一侧不能拖后腿
        val merged = UpdateChecker.merge(
            listOf(feed("GitHub") to available("1.0.4"), feed("Gitee") to available("1.0.5")),
        )
        assertEquals("1.0.5", (merged as UpdateChecker.CheckResult.Available).info.version)
    }

    @Test
    fun merge_versionTieKeepsEarlierSource() {
        val merged = UpdateChecker.merge(
            listOf(feed("GitHub") to available("1.0.5"), feed("Gitee") to available("1.0.5")),
        )
        assertEquals("1.0.5", (merged as UpdateChecker.CheckResult.Available).info.version)
    }

    @Test
    fun merge_sameVersionCarriesFallbackUrlFromOtherSource() {
        // 版本并列选前者时，后者的同版本直链必须留作下载备用（换源重试的数据来源）
        val merged = UpdateChecker.merge(
            listOf(
                feed("GitHub") to available("1.0.5"),
                feed("Gitee") to available("1.0.5", "https://gitee.com/a.apk"),
            ),
        )
        val info = (merged as UpdateChecker.CheckResult.Available).info
        assertEquals("https://example.com/a.apk", info.downloadUrl)
        assertEquals("https://gitee.com/a.apk", info.altDownloadUrl)
    }

    @Test
    fun merge_versionMismatchDoesNotCarryFallback() {
        // 版本不同步时另一源没有同一个包，换源会下到旧包，必须不带备用直链
        val merged = UpdateChecker.merge(
            listOf(
                feed("GitHub") to available("1.0.6"),
                feed("Gitee") to available("1.0.5", "https://gitee.com/a.apk"),
            ),
        )
        assertEquals(null, (merged as UpdateChecker.CheckResult.Available).info.altDownloadUrl)
    }

    @Test
    fun merge_singleSourceAvailableHasNoFallback() {
        val merged = UpdateChecker.merge(
            listOf(
                feed("GitHub") to UpdateChecker.CheckResult.Failed("请求超时（4 秒）"),
                feed("Gitee") to available("1.0.5", "https://gitee.com/a.apk"),
            ),
        )
        assertEquals(null, (merged as UpdateChecker.CheckResult.Available).info.altDownloadUrl)
    }

    @Test
    fun merge_oneSourceFailedStillReportsTheOther() {
        val merged = UpdateChecker.merge(
            listOf(
                feed("GitHub") to UpdateChecker.CheckResult.Failed("请求超时（4 秒）"),
                feed("Gitee") to available("1.0.5"),
            ),
        )
        assertEquals("1.0.5", (merged as UpdateChecker.CheckResult.Available).info.version)
    }

    @Test
    fun merge_upToDateBeatsFailure() {
        // 一路确认已最新就足以下结论，别把限频 / 抖动报成故障
        val merged = UpdateChecker.merge(
            listOf(
                feed("GitHub") to UpdateChecker.CheckResult.UpToDate,
                feed("Gitee") to UpdateChecker.CheckResult.Failed("更新源不存在（HTTP 404）"),
            ),
        )
        assertEquals(UpdateChecker.CheckResult.UpToDate, merged)
    }

    @Test
    fun merge_allFailedListsEverySourceReason() {
        val merged = UpdateChecker.merge(
            listOf(
                feed("GitHub") to UpdateChecker.CheckResult.Failed("请求超时（4 秒）"),
                feed("Gitee") to UpdateChecker.CheckResult.Failed("更新源返回 HTTP 404"),
            ),
        )
        val reason = (merged as UpdateChecker.CheckResult.Failed).reason
        assertTrue(reason.startsWith(UpdateChecker.FAILURE_HINT))
        assertTrue(reason.contains("GitHub"))
        assertTrue(reason.contains("请求超时"))
        assertTrue(reason.contains("Gitee"))
        assertTrue(reason.contains("404"))
    }
}
