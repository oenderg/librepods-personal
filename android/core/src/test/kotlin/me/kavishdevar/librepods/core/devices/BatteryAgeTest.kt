package me.kavishdevar.librepods.core.devices

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAgeTest {

    private val start = 1_000_000L
    private val limit = BATTERY_CURRENT_MS

    private fun battery(
        component: BatteryComponent,
        level: Int,
        status: BatteryStatus = BatteryStatus.NOT_CHARGING,
        source: BatterySource = BatterySource.CASE_ADVERT,
        at: Long = start,
    ) = Battery(component, level, status, source, at)

    private fun case(
        level: Int,
        status: BatteryStatus = BatteryStatus.NOT_CHARGING,
        source: BatterySource = BatterySource.CASE_ADVERT,
        at: Long = start,
    ) = battery(BatteryComponent.CASE, level, status, source, at)

    private fun left(level: Int, status: BatteryStatus = BatteryStatus.NOT_CHARGING, source: BatterySource = BatterySource.AACP, at: Long = start) =
        battery(BatteryComponent.LEFT, level, status, source, at)

    private fun away(component: BatteryComponent, level: Int = 0, at: Long = start) =
        battery(component, level, BatteryStatus.DISCONNECTED, BatterySource.AACP, at)

    private fun Set<Battery>.of(component: BatteryComponent) = single { it.component == component }
    private val Set<Battery>.case get() = of(BatteryComponent.CASE)
    private val Set<Battery>.left get() = of(BatteryComponent.LEFT)

    @Test
    fun aReadingIsCurrentForThreeMinutes() {
        val levels = setOf(case(40, BatteryStatus.CHARGING))
        assertEquals(levels, levels.expired(start + limit, aacpLinkUp = false))
        assertEquals(180_000L, limit)
    }

    @Test
    fun anOldReadingKeepsItsLevelAndLosesTheBolt() {
        val levels = setOf(case(40, BatteryStatus.CHARGING), left(90, BatteryStatus.OPTIMIZED_CHARGING, BatterySource.BUDS_ADVERT))
        val later = levels.expired(start + limit + 1, aacpLinkUp = false)
        assertEquals(2, later.size)
        assertTrue(later.none { it.isCurrent })
        assertEquals(listOf(40, 90), listOf(later.case.level, later.left.level))
        assertEquals(BatteryStatus.DISCONNECTED, later.case.status)
    }

    @Test
    fun theSameLevelReceivedAgainRenewsItsAge() {
        val first = setOf(case(40))
        val confirmed = first.withAdvertBatteries(listOf(case(40, at = start + 100_000)), aacpConnected = false)
        assertTrue(confirmed.expired(start + limit + 1, aacpLinkUp = false).case.isCurrent)
        assertFalse(confirmed.expired(start + 100_000 + limit + 1, aacpLinkUp = false).case.isCurrent)
    }

    @Test
    fun anExpiredReadingComesBackWithTheNextSignal() {
        val expired = setOf(case(8)).expired(start + limit + 1, aacpLinkUp = false)
        val heard = expired.withAdvertBatteries(listOf(case(17, at = start + limit + 5_000)), aacpConnected = false)
        assertTrue(heard.case.isCurrent)
        assertEquals(17, heard.case.level)
    }

    @Test
    fun levelsFromTheAirPodsDoNotAgeWhileTheLinkIsUp() {
        val levels = setOf(left(80), case(8))
        val later = levels.expired(start + 10 * limit, aacpLinkUp = true)
        assertTrue(later.left.isCurrent)
        assertFalse("A case level from its own signal ages while the AirPods are connected", later.case.isCurrent)
    }

    @Test
    fun levelsFromTheAirPodsAgeWithoutTheirLink() {
        assertFalse(setOf(left(80)).expired(start + limit + 1, aacpLinkUp = false).left.isCurrent)
    }

    @Test
    fun theAgeOfTheAirPodsLevelsCountsFromTheEndOfTheLink() {
        val end = start + 10 * limit
        val levels = setOf(
            left(80),
            case(40, at = end - 60_000),
            away(BatteryComponent.RIGHT, level = 70),
        )
        val ended = levels.ageFromLinkEnd(end)
        assertEquals(end, ended.left.timestamp)
        assertEquals("A signal keeps its own time", end - 60_000, ended.case.timestamp)
        assertEquals("A part that was away stays as it was", away(BatteryComponent.RIGHT, level = 70), ended.of(BatteryComponent.RIGHT))

        assertTrue(ended.expired(end + limit, aacpLinkUp = false).left.isCurrent)
        assertFalse(ended.expired(end + limit + 1, aacpLinkUp = false).left.isCurrent)
        assertFalse(ended.expired(end + 120_001, aacpLinkUp = false).case.isCurrent)
    }

    @Test
    fun aSavedLevelStaysGrayUntilSomethingConfirmsIt() {
        val saved = setOf(away(BatteryComponent.CASE, level = 55, at = 0))
        assertEquals(saved, saved.expired(10, aacpLinkUp = false))
        val heard = saved.withAdvertBatteries(listOf(case(55, at = 10)), aacpConnected = false)
        assertTrue(heard.case.isCurrent)
    }

    @Test
    fun bluetoothGoingOffGraysEveryLevelAtOnce() {
        val levels = setOf(left(80, BatteryStatus.CHARGING), case(40), away(BatteryComponent.RIGHT, level = 70))
        val off = levels.allAway()
        assertEquals(3, off.size)
        assertTrue(off.none { it.isCurrent })
        assertEquals(listOf(80, 40), listOf(off.left.level, off.case.level))
        assertEquals("A part that was away stays as it was", levels.of(BatteryComponent.RIGHT), off.of(BatteryComponent.RIGHT))
        assertEquals("The end of the link brings no color back", off, off.ageFromLinkEnd(start + 1_000))
        assertEquals(off, levels.ageFromLinkEnd(start + 1_000).allAway().allAway().map { it.copy(timestamp = start) }.toSet())
    }

    @Test
    fun theNextReportMakesALevelCurrentAgainAfterBluetoothWasOff() {
        val off = setOf(left(80), case(40)).allAway()
        val signal = off.withAdvertBatteries(listOf(case(40, at = start + 60_000)), aacpConnected = false)
        assertTrue(signal.case.isCurrent)
        assertFalse(signal.left.isCurrent)
        val report = off.withAacpBatteries(listOf(left(79, at = start + 60_000)), keepAway = true)
        assertTrue(report.left.isCurrent)
    }

    @Test
    fun anOlderResultOfABatchDoesNotReplaceANewerLevel() {
        val levels = setOf(case(30, at = start + 4_000))
        val late = levels.withAdvertBatteries(listOf(case(31, at = start)), aacpConnected = false)
        assertEquals(30, late.case.level)
        val same = levels.withAdvertBatteries(listOf(case(29, at = start + 4_000)), aacpConnected = false)
        assertEquals(29, same.case.level)
    }

    @Test
    fun aPartThatIsAwayTakesAnEarlierResultToo() {
        val levels = setOf(away(BatteryComponent.CASE, level = 30, at = start + 4_000))
        val late = levels.withAdvertBatteries(listOf(case(29, at = start)), aacpConnected = true)
        assertTrue(late.case.isCurrent)
        assertEquals(29, late.case.level)
    }

    @Test
    fun anAwayReportKeepsACurrentSignalReading() {
        val heard = case(17, BatteryStatus.CHARGING)
        val merged = setOf(heard).withAacpBatteries(listOf(away(BatteryComponent.CASE, at = start + limit)), keepAway = true)
        assertEquals(setOf(heard), merged)
    }

    @Test
    fun anAwayReportGraysAnOldSignalReading() {
        val merged = setOf(case(17)).withAacpBatteries(listOf(away(BatteryComponent.CASE, at = start + limit + 1)), keepAway = true)
        assertFalse(merged.case.isCurrent)
        assertEquals(17, merged.case.level)
    }

    @Test
    fun anAwayReportGraysALevelTheAirPodsReported() {
        val merged = setOf(left(80)).withAacpBatteries(listOf(away(BatteryComponent.LEFT, at = start + 1_000)), keepAway = true)
        assertFalse(merged.left.isCurrent)
        assertEquals(80, merged.left.level)
    }

    @Test
    fun withoutKeepingAwayPartsTheMessageReplacesAll() {
        val message = listOf(away(BatteryComponent.CASE, at = start + 1_000))
        val merged = setOf(case(17), left(80)).withAacpBatteries(message, keepAway = false)
        assertEquals(message.toSet(), merged)
    }

    @Test
    fun aMessageKeepsThePartsItLeavesOut() {
        val merged = setOf(case(17), left(80)).withAacpBatteries(listOf(left(79)), keepAway = true)
        assertEquals(setOf(case(17), left(79)), merged)
    }

    @Test
    fun anUnknownLevelFromTheAirPodsKeepsTheOldReading() {
        for (keepAway in listOf(true, false)) {
            val merged = setOf(left(80)).withAacpBatteries(listOf(left(127), case(255, source = BatterySource.AACP)), keepAway)
            assertEquals(setOf(left(80)), merged)
        }
    }

    @Test
    fun anAwayReportWithAnUnknownLevelKeepsTheOldOne() {
        val report = listOf(away(BatteryComponent.LEFT, level = 255))
        assertEquals(80, setOf(left(80)).withAacpBatteries(report, keepAway = true).left.level)
        assertEquals(0, emptySet<Battery>().withAacpBatteries(report, keepAway = true).left.level)
        assertEquals(0, setOf(left(80)).withAacpBatteries(report, keepAway = false).left.level)
    }
}
