package me.kavishdevar.librepods.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TalkingVolumeTest {
    private val talking = TalkingVolume()

    @Test
    fun ducksToAShareOfTheMaximumAndBackToTheOriginal() {
        talking.start(82)
        assertEquals(32, talking.ducked(20, 160))
        assertEquals(82, talking.stop())
    }

    @Test
    fun duckingNeverRaisesTheVolume() {
        talking.start(20)
        assertEquals(20, talking.ducked(40, 160))
    }

    @Test
    fun aSecondReportKeepsTheFirstOriginal() {
        talking.start(82)
        talking.start(32)
        assertEquals(82, talking.stop())
    }

    @Test
    fun talkingAgainOnTheWayBackKeepsTheOriginal() {
        talking.start(82)
        talking.stop()
        talking.start(50)
        assertEquals(82, talking.stop())
    }

    @Test
    fun onceBackTheNextTalkStartsFromTheVolumeThen() {
        talking.start(82)
        talking.stop()
        talking.returned()
        talking.start(60)
        assertEquals(60, talking.stop())
    }

    @Test
    fun endingAtOnceAlsoCoversARampStillOnItsWay() {
        talking.start(82)
        talking.stop()
        assertEquals(82, talking.end())
        assertNull(talking.end())
    }

    @Test
    fun nothingWhileNobodyTalks() {
        assertNull(talking.ducked(20, 160))
        assertNull(talking.stop())
        assertNull(talking.end())
    }

    @Test
    fun volumesKeepTheirPlaceOnAnotherScale() {
        assertEquals(50, rescaleVolume(50, 160, 160))
        assertEquals(8, rescaleVolume(82, 160, 16))
        assertEquals(80, rescaleVolume(8, 16, 160))
    }
}
