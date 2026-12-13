package com.iji.app.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 远程配置解析的纯逻辑单测。
 *
 * 管理平台是静态 JSON，写错没有编译器兜底：schema 版本、坏行剔除、公告坏块隔离
 * 任何一条写错，用户端就会显示错名单或弹不出公告，必须用测试锁住口径。
 */
class RemoteConfigParserTest {

    private fun fullPayload(): String = """
        {
          "schemaVersion": 1,
          "updatedAt": "2026-12-11 20:00",
          "donations": {
            "qrUrl": "https://example.com/qr.png",
            "records": [
              {"name": "张三", "amount": 5000, "date": "2026-12-01", "note": "微信"},
              {"name": "李四", "amount": 1000}
            ]
          },
          "announcement": {
            "id": "2026-12-11-1",
            "title": "公告标题",
            "body": "公告正文",
            "date": "2026-12-11"
          }
        }
    """.trimIndent()

    @Test
    fun parse_fullPayloadMapsAllFields() {
        val result = RemoteConfigParser.parse(fullPayload())
        val content = (result as RemoteConfigResult.Success).content
        assertEquals("2026-12-11 20:00", content.updatedAt)
        val donations = assertNotNull(content.donations)
        assertEquals("https://example.com/qr.png", donations.qrUrl)
        assertEquals(2, donations.records.size)
        assertEquals("张三", donations.records[0].name)
        assertEquals(5000L, donations.records[0].amountCents)
        assertEquals("2026-12-01", donations.records[0].date)
        assertEquals("微信", donations.records[0].note)
        assertNull(donations.records[1].note)
        val ann = assertNotNull(content.announcement)
        assertEquals("2026-12-11-1", ann.id)
        assertEquals("公告标题", ann.title)
        assertEquals("公告正文", ann.body)
        assertEquals("2026-12-11", ann.date)
    }

    @Test
    fun parse_donationsBlockMissingFallsBackToNull() {
        val json = """{"schemaVersion":1,"announcement":null}"""
        val content = (RemoteConfigParser.parse(json) as RemoteConfigResult.Success).content
        assertNull(content.donations)
        assertNull(content.announcement)
    }

    @Test
    fun parse_emptyRecordsIsAuthoritative() {
        // 管理端清空名单也要如实生效：空表 ≠ 未下发，只有整块缺失才回落内置
        val json = """{"schemaVersion":1,"donations":{"records":[]}}"""
        val content = (RemoteConfigParser.parse(json) as RemoteConfigResult.Success).content
        assertEquals(0, assertNotNull(content.donations).records.size)
    }

    @Test
    fun parse_invalidRecordRowsDroppedGoodRowsKept() {
        val json = """
            {"schemaVersion":1,"donations":{"records":[
              {"name": "  ", "amount": 5000},
              {"name": "王五", "amount": 0},
              {"name": "赵六"},
              {"name": "钱七", "amount": 800, "note": "支付宝"}
            ]}}
        """.trimIndent()
        val content = (RemoteConfigParser.parse(json) as RemoteConfigResult.Success).content
        val records = assertNotNull(content.donations).records
        assertEquals(1, records.size)
        assertEquals("钱七", records[0].name)
        assertEquals(800L, records[0].amountCents)
    }

    @Test
    fun parse_schemaVersionMissingOrUnsupportedRejected() {
        assertTrue(RemoteConfigParser.parse("""{"donations":{"records":[]}}""") is RemoteConfigResult.Failure)
        assertTrue(
            RemoteConfigParser.parse("""{"schemaVersion":2,"donations":{"records":[]}}""") is RemoteConfigResult.Failure,
        )
    }

    @Test
    fun parse_malformedJsonRejected() {
        assertTrue(RemoteConfigParser.parse("not-json") is RemoteConfigResult.Failure)
        assertTrue(RemoteConfigParser.parse("") is RemoteConfigResult.Failure)
    }

    @Test
    fun parse_invalidAnnouncementIgnoredButDonationsKept() {
        // 公告缺 id 只影响公告本身，不拖垮名单
        val json = """
            {"schemaVersion":1,
             "donations":{"records":[{"name":"张三","amount":5000}]},
             "announcement":{"title":"没有 id 的公告","body":"正文"}}
        """.trimIndent()
        val content = (RemoteConfigParser.parse(json) as RemoteConfigResult.Success).content
        assertNull(content.announcement)
        assertEquals(1, assertNotNull(content.donations).records.size)
    }

    @Test
    fun parse_optionalStringsBlankBecomesNull() {
        val json = """{"schemaVersion":1,"donations":{"qrUrl":"  ","records":[{"name":"张三","amount":1,"date":"  "}]}}"""
        val content = (RemoteConfigParser.parse(json) as RemoteConfigResult.Success).content
        val donations = assertNotNull(content.donations)
        assertNull(donations.qrUrl)
        assertNull(donations.records[0].date)
        assertNull(content.updatedAt)
    }

    // ── roadmap 开发进度 ──

    @Test
    fun parse_roadmapMapsFieldsAndCoercesStatus() {
        val json = """
            {"schemaVersion":1,"roadmap":{"items":[
              {"phase":"v1.0.6","title":"云端远程配置","status":"已完成","detail":"管理平台下发"},
              {"phase":"后期","title":"桌面小部件","status":"in_progress"},
              {"phase":"后期","title":"多语言","status":"随便写的状态","detail":"当前仅中文"}
            ]}}
        """.trimIndent()
        val content = (RemoteConfigParser.parse(json) as RemoteConfigResult.Success).content
        val items = assertNotNull(content.roadmap).items
        assertEquals(3, items.size)
        assertEquals("v1.0.6", items[0].phase)
        assertEquals("云端远程配置", items[0].title)
        assertEquals(RoadmapStatus.DONE, items[0].status)
        assertEquals(RoadmapStatus.DOING, items[1].status)
        assertNull(items[1].detail)
        // 未知状态回落「规划中」，不丢条目
        assertEquals(RoadmapStatus.PLAN, items[2].status)
    }

    @Test
    fun parse_roadmapBadRowsDroppedAndEmptyIsAuthoritative() {
        val json = """
            {"schemaVersion":1,"roadmap":{"items":[
              {"title":"  ","status":"done"},
              {"title":"云端远程配置","status":"done"}
            ]}}
        """.trimIndent()
        val content = (RemoteConfigParser.parse(json) as RemoteConfigResult.Success).content
        assertEquals(1, assertNotNull(content.roadmap).items.size)

        val empty = """{"schemaVersion":1,"roadmap":{"items":[]}}"""
        val cleared = (RemoteConfigParser.parse(empty) as RemoteConfigResult.Success).content
        assertEquals(0, assertNotNull(cleared.roadmap).items.size)
    }

    @Test
    fun parse_roadmapMissingBlockIsNull() {
        val json = """{"schemaVersion":1,"donations":{"records":[]}}"""
        val content = (RemoteConfigParser.parse(json) as RemoteConfigResult.Success).content
        assertNull(content.roadmap)
        // 缺 items 数组同样算未下发
        val malformed = """{"schemaVersion":1,"roadmap":{}}"""
        assertNull((RemoteConfigParser.parse(malformed) as RemoteConfigResult.Success).content.roadmap)
    }

    @Test
    fun roadmapStatusNormalizeCoversAliasesAndBlank() {
        assertEquals(RoadmapStatus.DONE, RoadmapStatus.normalize("DONE"))
        assertEquals(RoadmapStatus.DONE, RoadmapStatus.normalize(" 已上线 "))
        assertEquals(RoadmapStatus.DONE, RoadmapStatus.normalize("已完成"))
        assertEquals(RoadmapStatus.READY, RoadmapStatus.normalize("待发版"))
        assertEquals(RoadmapStatus.DOING, RoadmapStatus.normalize("开发中"))
        assertEquals(RoadmapStatus.PLAN, RoadmapStatus.normalize("planned"))
        assertEquals(RoadmapStatus.PLAN, RoadmapStatus.normalize(""))
        assertEquals(RoadmapStatus.PLAN, RoadmapStatus.normalize(null))
        assertEquals("已发版", RoadmapStatus.label(RoadmapStatus.DONE))
        assertEquals("待发版", RoadmapStatus.label(RoadmapStatus.READY))
        assertEquals("开发中", RoadmapStatus.label(RoadmapStatus.DOING))
        assertEquals("规划中", RoadmapStatus.label(RoadmapStatus.PLAN))
    }
}

private fun <T> assertNotNull(value: T?): T = requireNotNull(value) { "unexpected null" }
