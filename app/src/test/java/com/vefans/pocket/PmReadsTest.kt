package com.vefans.pocket

import com.vefans.pocket.data.model.PmItem
import com.vefans.pocket.data.repository.withPmReads
import org.junit.Assert.assertEquals
import org.junit.Test

class PmReadsTest {
    private fun pm(n: Long) = PmItem("r_$n", "peer", subject = "test", pmid = n, isUnread = true)

    @Test fun readAllSurvivesRefreshAndOlderPagesButAllowsNewMessages() {
        val rows = listOf(pm(12), pm(11), pm(2), pm(12))
        assertEquals(listOf(12L), rows.withPmReads(emptySet(), 11).filter { it.isUnread }.map { it.pmid })
    }

    @Test fun individualReadsDoNotHideOtherMessages() {
        val rows = listOf(pm(1), pm(2), pm(3).copy(isFromMe = true), pm(0))
        assertEquals(listOf(1L, 0L), rows.withPmReads(setOf("r_2"), 0).filter { it.isUnread }.map { it.pmid })
    }
}
