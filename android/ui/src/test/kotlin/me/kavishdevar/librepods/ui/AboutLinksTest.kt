package me.kavishdevar.librepods.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutLinksTest {
    private val opened = mutableListOf<String>()
    private val groups = aboutLinks { opened += it }

    private fun urlOf(row: HostRow) = opened.apply { clear(); row.onClick() }.single()

    @Test
    fun supportIsInTheFirstGroupAndGoesToTheForksSponsorsPage() {
        val support = groups.first().rows.single { it.title == R.string.lpui_support_librepods }
        assertEquals("https://github.com/sponsors/oenderg", urlOf(support))
    }

    @Test
    fun everyLinkIsMarkedAsLeavingForTheBrowser() {
        assertTrue(groups.flatMap { it.rows }.all { it.opensWeb })
        assertFalse(HostRow(R.string.lpui_support_librepods) {}.opensWeb)
    }

    @Test
    fun theOriginalProjectStaysLinked() {
        assertEquals("https://github.com/librepods-org/librepods", urlOf(groups.last().rows.single()))
    }
}
