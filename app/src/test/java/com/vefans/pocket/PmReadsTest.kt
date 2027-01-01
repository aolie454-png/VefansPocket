package com.vefans.pocket

import com.vefans.pocket.data.model.PmItem
import com.vefans.pocket.data.repository.withPmReads
import com.vefans.pocket.data.repository.PmArrivals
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

    @Test fun unmarkedArrivalsSurvivePollingAndLocalReadsWin() {
        for (base in 0L..50L) {
            val old = (1L..base).map { pm(it).copy(isUnread = false) }
            val initial = PmArrivals().observe(old)
            assertEquals(old, initial.flag(old))
            val fresh = pm(base + 1).copy(isUnread = false)
            val rows = listOf(fresh) + old + pm(base + 2).copy(isFromMe = true, isUnread = false)
            val state = initial.observe(rows)
            assertEquals(base + 1, state.latest)
            assertEquals(state, state.observe(rows))
            assertEquals(listOf(fresh.id), state.flag(rows).filter { it.isUnread }.map { it.id })
            assertEquals(rows, state.flag(rows).withPmReads(setOf(fresh.id), 0))
            assertEquals(rows, state.flag(rows).withPmReads(emptySet(), base + 1))
            assertEquals(emptySet<String>(), state.observe(listOf(fresh.copy(explicitlyRead = true))).pending)
        }
    }

    @Test fun olderPagesAndExplicitReadsNeverCreateArrivals() {
        val old = PmArrivals(50)
        val rows = listOf(pm(10).copy(isUnread = false), pm(51).copy(isUnread = false, explicitlyRead = true))
        assertEquals(rows, old.observe(rows).flag(rows))
        assertEquals(old, old.observe(listOf(pm(90).copy(isFromMe = true))))
        assertEquals(old, old.observe(listOf(pm(0))))
    }
}
