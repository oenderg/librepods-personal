package me.kavishdevar.librepods.presentation.activities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Android takes the heart rate permission back on an update without these, which no other test would show. Read from
 * the source manifest, which no build type or flavor changes.
 */
class HealthPermissionsManifestTest {
    private val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(File("src/main/AndroidManifest.xml"))

    private fun elements(parent: Element, tag: String) =
        parent.getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private val activities = elements(manifest.documentElement, "activity")
    private val aliases = elements(manifest.documentElement, "activity-alias")

    private fun Element.name() = getAttribute("android:name")

    private fun Element.answers(action: String, category: String? = null) = elements(this, "intent-filter").any { filter ->
        elements(filter, "action").any { it.name() == action } &&
            (category == null || elements(filter, "category").any { it.name() == category })
    }

    private fun Element.isExported() = getAttribute("android:exported") == "true"

    /** What the Health Connect app of Android 13 opens. */
    @Test
    fun thePermissionRationaleIsAnswered() {
        val activity = activities.single { it.answers("androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE") }
        assertTrue(activity.isExported())
    }

    /** What Android 14 and later look for before they give a health permission, and on every update. */
    @Test
    fun thePermissionUsageIsAnswered() {
        val alias = aliases.single {
            it.answers("android.intent.action.VIEW_PERMISSION_USAGE", "android.intent.category.HEALTH_PERMISSIONS")
        }
        assertTrue(alias.isExported())
        assertEquals("ViewPermissionUsageActivity", alias.name())
        assertEquals("android.permission.START_VIEW_PERMISSION_USAGE", alias.getAttribute("android:permission"))
        val target = activities.single { it.name() == alias.getAttribute("android:targetActivity") }
        assertTrue(target.isExported())
    }
}
