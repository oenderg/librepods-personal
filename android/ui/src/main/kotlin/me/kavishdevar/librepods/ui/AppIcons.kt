package me.kavishdevar.librepods.ui

import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

internal val LocalIconPack = staticCompositionLocalOf { IconPack.MaterialSymbols }
internal val LocalIconPackFilled = staticCompositionLocalOf { true }
internal val LocalTablerAirPodsSolidTips = staticCompositionLocalOf { false }
internal val LocalAirPodsTabIconPose = staticCompositionLocalOf { AirPodsTabIconPose.Pair }
internal val LocalAirPodsMaxTabIconStyle = staticCompositionLocalOf { AirPodsMaxTabIconStyle.M6 }
internal val LocalAirPodsCaseTabIconStyle = staticCompositionLocalOf { AirPodsCaseTabIconStyle.C1 }
internal val LocalAlwaysCustomAirPodsTabIcon = staticCompositionLocalOf { true }
internal val LocalAlwaysCustomDevicesTabIcon = staticCompositionLocalOf { true }

@Composable
private fun chrome(
    slot: String,
    msCodepoint: Int,
    msFillOverride: Boolean? = null,
): ImageVector = when (val pack = LocalIconPack.current) {
    IconPack.MaterialSymbols -> MaterialSymbols.vector(msCodepoint, filled = msFillOverride ?: false)
    else -> ExtraIconPacks.get(pack, slot, filled = msFillOverride ?: false)
}

/** Material Symbols only fills icons in badges. The other packs fill all of them. */
@Composable
private fun content(
    slot: String,
    msCodepoint: Int,
    badge: Boolean = false,
): ImageVector = when (val pack = LocalIconPack.current) {
    IconPack.MaterialSymbols -> MaterialSymbols.vector(msCodepoint, filled = badge && LocalIconPackFilled.current)
    else -> ExtraIconPacks.get(pack, slot, filled = LocalIconPackFilled.current)
}

internal object AppIcons {
    private fun customTabStrokeWidth(pack: IconPack): Float = when (pack) {
        IconPack.Phosphor, IconPack.IonIcons -> 1.5f
        IconPack.MaterialSymbols -> 1.725f // matches font weight 400
        else -> 2.0f
    }

    // Bottom Navigation (outlined unselected / filled selected)
    @Composable
    fun navDevices(selected: Boolean): ImageVector {
        val pack = LocalIconPack.current
        val useCustom = pack == IconPack.Tabler || LocalAlwaysCustomDevicesTabIcon.current
        if (useCustom) {
            return ExtraIconPacks.customDevicesTabIcon(
                selected = selected,
                strokeWidth = customTabStrokeWidth(pack),
            )
        }
        return chrome(
            slot = "navDevices",
            msCodepoint = MaterialSymbols.Devices,
            msFillOverride = selected,
        )
    }

    @Composable
    fun navAirPods(selected: Boolean): ImageVector {
        val pack = LocalIconPack.current
        val useCustom = pack == IconPack.Tabler || LocalAlwaysCustomAirPodsTabIcon.current
        if (useCustom) {
            return ExtraIconPacks.customAirPodsTabIcon(
                pose = LocalAirPodsTabIconPose.current,
                solidTips = LocalTablerAirPodsSolidTips.current,
                maxStyle = LocalAirPodsMaxTabIconStyle.current,
                caseStyle = LocalAirPodsCaseTabIconStyle.current,
                selected = selected,
                strokeWidth = customTabStrokeWidth(pack),
            )
        }
        return chrome(
            slot = "navAirPods",
            msCodepoint = MaterialSymbols.Headphones,
            msFillOverride = selected,
        )
    }

    @Composable
    fun navSettings(selected: Boolean): ImageVector = chrome(
        slot = "navSettings",
        msCodepoint = MaterialSymbols.Settings,
        msFillOverride = selected,
    )

    // Chrome / Navigation
    @Composable
    fun back(): ImageVector = chrome(
        slot = "back",
        msCodepoint = MaterialSymbols.ArrowBack,
    )

    @Composable
    fun chevronRight(): ImageVector = chrome(
        slot = "chevronRight",
        msCodepoint = MaterialSymbols.ChevronRight,
    )

    @Composable
    fun advanced(): ImageVector = content(
        slot = "navSettings",
        msCodepoint = MaterialSymbols.Settings,
        badge = true,
    )

    /**
     * Material's bell, as in the previous design's icons, for every icon pack: none has one here, and the bundled font
     * lacks the glyph. Filled like the other badges.
     */
    @Composable
    fun notifications(): ImageVector = if (LocalIconPackFilled.current) bellFilled else bellOutline

    private const val BELL = "M4 19V17H6V10Q6 7.93 7.25 6.31T10.5 4.2V3.5q0-.63.44-1.06T12 2t1.06.44T13.5 3.5V4.2" +
        "q2 .5 3.25 2.11T18 10v7h2v2H4zM12 22q-.82 0-1.41-.59T10 20h4q0 .82-.59 1.41T12 22z"

    /** Cut out of [BELL], which runs the other way round. */
    private const val BELL_INSIDE = "M8 17h8V10Q16 8.35 14.83 7.18T12 6T9.18 7.18T8 10v7z"

    private val bellFilled: ImageVector by lazy { materialPath(BELL) }
    private val bellOutline: ImageVector by lazy { materialPath(BELL + BELL_INSIDE) }

    private fun materialPath(path: String): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()

    /** Material's "open in new" for every icon pack: none has its own here, and the bundled font lacks the glyph. */
    fun openInBrowser(): ImageVector = openInNew

    private val openInNew: ImageVector by lazy {
        // Material Symbols Rounded, weight 400, whose grid is 960 wide with y from -960 to 0
        val path = "M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h240q17 0 28.5 11.5T480-800q0 17-11.5 " +
            "28.5T440-760H200v560h560v-240q0-17 11.5-28.5T800-480q17 0 28.5 11.5T840-440v240q0 33-23.5 " +
            "56.5T760-120H200Zm560-584L416-360q-11 11-28 11t-28-11q-11-11-11-28t11-28l344-344H600q-17 " +
            "0-28.5-11.5T560-800q0-17 11.5-28.5T600-840h200q17 0 28.5 11.5T840-800v200q0 17-11.5 " +
            "28.5T800-560q-17 0-28.5-11.5T760-600v-104Z"
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 960f, viewportHeight = 960f)
            .addGroup(translationY = 960f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .clearGroup()
            .build()
    }

    @Composable
    fun dropdownIndicator(): ImageVector = when (val pack = LocalIconPack.current) {
        IconPack.MaterialSymbols -> MaterialSymbols.vector(MaterialSymbols.UnfoldMore)
        else -> ExtraIconPacks.get(pack, "dropdown", filled = false)
    }

    @Composable
    fun darkLight(dark: Boolean): ImageVector = chrome(
        slot = if (dark) "lightMode" else "darkMode",
        msCodepoint = if (dark) MaterialSymbols.LightMode else MaterialSymbols.DarkMode,
        msFillOverride = LocalIconPackFilled.current,
    )

    @Composable
    fun search(): ImageVector = when (val pack = LocalIconPack.current) {
        IconPack.MaterialSymbols -> Icons.Rounded.Search
        else -> ExtraIconPacks.get(pack, "search", filled = false)
    }

    // AirPods Tab & Subpages
    @Composable
    fun volume(badge: Boolean = false): ImageVector = content(
        slot = "volume",
        msCodepoint = MaterialSymbols.VolumeUp,
        badge = badge,
    )

    @Composable
    fun hearingHealth(badge: Boolean = false): ImageVector = content(
        slot = "hearing",
        msCodepoint = MaterialSymbols.Hearing,
        badge = badge,
    )

    @Composable
    fun controls(): ImageVector = content(
        slot = "controls",
        msCodepoint = MaterialSymbols.TouchApp,
        badge = true,
    )

    @Composable
    fun accessibility(): ImageVector = content(
        slot = "accessibility",
        msCodepoint = MaterialSymbols.AccessibilityNew,
        badge = true,
    )

    @Composable
    fun battery(): ImageVector = content(
        slot = "battery",
        msCodepoint = MaterialSymbols.BatteryChargingFull,
        badge = true,
    )

    @Composable
    fun privacy(): ImageVector = content(
        slot = "privacy",
        msCodepoint = MaterialSymbols.FrontHand,
        badge = true,
    )

    @Composable
    fun equalizer(): ImageVector = content(
        slot = "equalizer",
        msCodepoint = MaterialSymbols.GraphicEq,
    )

    /** Filled while it shows a live value, like other small status symbols, whatever the icon pack's style is. */
    @Composable
    fun heart(isLive: Boolean): ImageVector = chrome(
        slot = "heart",
        msCodepoint = MaterialSymbols.Favorite,
        msFillOverride = isLive,
    )

    @Composable
    fun bluetooth(): ImageVector = content(
        slot = "bluetooth",
        msCodepoint = MaterialSymbols.Bluetooth,
    )

    /** Drawn here for all icon packs, in the line width of each. */
    @Composable
    fun phone(): ImageVector {
        val pack = LocalIconPack.current
        return remember(pack) {
            ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
                .apply {
                    for (line in listOf(PhoneOutline, PhoneHomeBar)) {
                        addPath(
                            pathData = PathParser().parsePathString(line).toNodes(),
                            stroke = SolidColor(Color.Black),
                            strokeLineWidth = customTabStrokeWidth(pack),
                            strokeLineCap = StrokeCap.Round,
                            strokeLineJoin = StrokeJoin.Round,
                        )
                    }
                }
                .build()
        }
    }

    private const val PhoneOutline = "M9 2.5H15A2.5 2.5 0 0 1 17.5 5V19A2.5 2.5 0 0 1 15 21.5H9A2.5 2.5 0 0 1 6.5 19V5A2.5 2.5 0 0 1 9 2.5Z"
    private const val PhoneHomeBar = "M11 18.5H13"

    @Composable
    fun bluetoothSearch(): ImageVector = content(
        slot = "bluetoothSearch",
        msCodepoint = MaterialSymbols.BluetoothSearching,
        badge = true,
    )

    @Composable
    fun headphones(): ImageVector = content(
        slot = "headphones",
        msCodepoint = MaterialSymbols.Headphones,
    )

    // Settings Tab
    @Composable
    fun appearance(): ImageVector = content(
        slot = "appearance",
        msCodepoint = MaterialSymbols.Palette,
        badge = true,
    )

    @Composable
    fun overlays(): ImageVector = content(
        slot = "overlays",
        msCodepoint = MaterialSymbols.Layers,
        badge = true,
    )

    @Composable
    fun info(): ImageVector = content(
        slot = "info",
        msCodepoint = MaterialSymbols.Info,
        badge = true,
    )

    @Composable
    fun check(): ImageVector = chrome(
        slot = "check",
        msCodepoint = MaterialSymbols.Check,
    )

    val MaterialBolt: ImageVector by lazy {
        ImageVector.Builder("MaterialBolt", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M11,21h-1l1,-7H7.5c-0.88,0 -0.33,-0.75 -0.31,-0.78C8.48,10.94 10.42,7.54 13.01,3h1l-1,7h3.51c0.4,0 0.62,0.19 0.4,0.66C12.97,17.55 11,21 11,21z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build()
    }

    val MaterialMusicNote: ImageVector by lazy {
        ImageVector.Builder("MaterialMusicNote", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7h4V3h-6z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build()
    }

    val MaterialPause: ImageVector by lazy {
        ImageVector.Builder("MaterialPause", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M8,19c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2s-2,0.9 -2,2v10c0,1.1 0.9,2 2,2zm6,-12v10c0,1.1 0.9,2 2,2s2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2s-2,0.9 -2,2z"
                ).toNodes(),
                fill = SolidColor(Color.Black),
            )
        }.build()
    }
}
