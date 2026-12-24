package me.kavishdevar.librepods.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TakeoverRuleTest {
    private val all = listOf(false, true).let { values ->
        values.flatMap { free -> values.flatMap { idle -> values.map { playing -> TakeoverRule(free, idle, playing) } } }
    }

    @Test
    fun fourCombinationsAreChoicesAndTheOthersAreCustom() {
        val expected = mapOf(
            TakeoverRule(whenFree = false, whenIdle = false, whenPlaying = false) to TakeoverChoice.Never,
            TakeoverRule(whenFree = true, whenIdle = false, whenPlaying = false) to TakeoverChoice.WhenFree,
            TakeoverRule(whenFree = true, whenIdle = true, whenPlaying = false) to TakeoverChoice.WhenIdle,
            TakeoverRule(whenFree = true, whenIdle = true, whenPlaying = true) to TakeoverChoice.WhenPlaying,
        )
        assertEquals(8, all.toSet().size)
        all.forEach { assertEquals("$it", expected[it], it.choice) }
        TakeoverChoice.entries.forEach { assertEquals(it, it.rule.choice) }
    }

    @Test
    fun eachCustomCombinationSaysWhatItDoes() {
        val custom = all.filter { it.choice == null }
        assertEquals(4, custom.size)
        assertEquals(
            mapOf(
                TakeoverRule(false, false, true) to "Only while another device is playing",
                TakeoverRule(false, true, false) to "Only when another device has them but isn't playing",
                TakeoverRule(false, true, true) to "Only when another device has them, playing or not",
                TakeoverRule(true, false, true) to
                    "When they're not connected to anything or another device is playing, but not when it has them without playing",
            ),
            custom.associateWith { englishStrings.getValue(it.customDescription) },
        )
    }

    @Test
    fun pickingAChoiceChangesOnlyThatRule() {
        val custom = TakeoverRule(whenFree = false, whenIdle = true, whenPlaying = false)
        val before = fullDevice.settings.copy(incomingCalls = custom, media = custom)
        assertEquals(before.copy(media = TakeoverChoice.Never.rule), before.with(SettingChange.Media(TakeoverChoice.Never)))
        assertEquals(
            before.copy(incomingCalls = TakeoverChoice.WhenFree.rule),
            before.with(SettingChange.IncomingCalls(TakeoverChoice.WhenFree)),
        )
        assertEquals(before.copy(connectWhenFree = false), before.with(SettingChange.ConnectWhenFree(false)))
        assertNull(before.with(SettingChange.En352(true)).media?.choice)
    }
}
