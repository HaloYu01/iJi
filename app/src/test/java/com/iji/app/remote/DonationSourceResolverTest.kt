package com.iji.app.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 赞赏展示来源的三级回落：本会话新拉 → 缓存（stale）→ 内置；口径写错用户会看到假「已同步」 */
class DonationSourceResolverTest {

    private fun content(records: Int = 1): RemoteConfigContent = RemoteConfigContent(
        updatedAt = null,
        donations = RemoteDonations(
            qrUrl = "https://example.com/qr.png",
            records = (1..records).map { RemoteDonationRecord("名单$it", it * 100L, null, null) },
        ),
        announcement = null,
    )

    @Test
    fun resolve_noContentOrNoDonationsBlockFallsBackToBuiltIn() {
        assertTrue(DonationSourceResolver.resolve(synced = true, content = null, fetchedAt = null) is DonationSource.BuiltIn)
        assertTrue(
            DonationSourceResolver.resolve(
                synced = true,
                content = RemoteConfigContent(updatedAt = null, donations = null, announcement = null),
                fetchedAt = 1L,
            ) is DonationSource.BuiltIn,
        )
    }

    @Test
    fun resolve_remoteBlockWinsWhenSynced() {
        val source = DonationSourceResolver.resolve(synced = true, content = content(records = 3), fetchedAt = 1000L)
        source as DonationSource.Remote
        assertEquals(3, source.records.size)
        assertFalse(source.stale)
        assertEquals(1000L, source.fetchedAt)
        assertEquals("https://example.com/qr.png", source.qrUrl)
    }

    @Test
    fun resolve_cachedContentWithoutSyncIsStale() {
        // 缓存命中但本次没连上网：仍展示缓存，但必须带 stale 标注
        val source = DonationSourceResolver.resolve(synced = false, content = content(), fetchedAt = 2000L)
        source as DonationSource.Remote
        assertTrue(source.stale)
        assertEquals(2000L, source.fetchedAt)
    }

    @Test
    fun resolve_missingFetchTimeDefaultsToZero() {
        val source = DonationSourceResolver.resolve(synced = true, content = content(), fetchedAt = null)
        assertEquals(0L, (source as DonationSource.Remote).fetchedAt)
    }
}
