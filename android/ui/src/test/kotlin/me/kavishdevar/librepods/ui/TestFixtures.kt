package me.kavishdevar.librepods.ui

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.lang.reflect.Proxy
import javax.xml.parsers.DocumentBuilderFactory

/** The English strings by resource id, read from the source file: unit tests have no Android resources. */
internal val englishStrings: Map<Int, String> by lazy {
    val ids = R.string::class.java.fields.associate { it.name to it.getInt(null) }
    val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(File("src/main/res/values/strings.xml"))
        .getElementsByTagName("string")
    (0 until nodes.length).associate { i ->
        val name = nodes.item(i).attributes.getNamedItem("name").nodeValue
        ids.getValue(name) to nodes.item(i).textContent.replace("\\'", "'").replace("\\\"", "\"")
    }
}

internal val demoTools = DemoTools(onBatteryTap = { _, _ -> }, experiments = { _, _ -> }, settings = emptyList())

internal class FakeHost(
    override val demoTools: DemoTools? = null,
    override val hasSettingsTab: Boolean = true,
    private val rows: (SubRoute?) -> List<HostRowGroup>? = { null },
) : LibrePodsUiHost {
    val opened = mutableListOf<OpenPage>()
    override val isSubPageInFront = false
    override fun openSubPage(page: OpenPage) {
        opened += page
    }
    override fun closeSubPage() = false
    override fun applyPredictiveBack(context: Context, enabled: Boolean) = Unit
    override val mediaListener: ComponentName get() = error("Not used")
    override fun hostRows(route: SubRoute?, device: DeviceUiState) = rows(route)
}

/** Preferences that hold nothing, so the state starts with its defaults. */
internal fun emptyPreferences(): SharedPreferences {
    lateinit var editor: SharedPreferences.Editor
    editor = Proxy.newProxyInstance(
        SharedPreferences.Editor::class.java.classLoader,
        arrayOf(SharedPreferences.Editor::class.java),
    ) { _, method, _ -> if (method.name == "apply") null else editor } as SharedPreferences.Editor
    return Proxy.newProxyInstance(
        SharedPreferences::class.java.classLoader,
        arrayOf(SharedPreferences::class.java),
    ) { _, method, args ->
        when (method.name) {
            "edit" -> editor
            "contains" -> false
            else -> args?.getOrNull(1)
        }
    } as SharedPreferences
}

/** AirPods that have everything. */
internal val fullDevice = DeviceUiState(
    id = "full",
    info = DeviceInfo(
        name = "Test AirPods",
        modelName = "Model",
        modelNumber = "A0000",
        firmwareVersion = "9A000",
        serialNumber = "DEMO00000001",
        images = DeviceImages(0),
        supportsHeartRate = true,
        supportsLoudSoundReduction = true,
    ),
    connection = DeviceConnectionState.Connected,
    lastConnectedLabel = "",
    listeningMode = ListeningModeState(ListeningMode.Adaptive),
    conversationAwareness = true,
    equalizer = EqualizerState(),
    settings = DeviceSettings(
        earDetection = true,
        disconnectWhenNotWearing = true,
        personalizedVolume = true,
        pauseWhenAsleep = true,
        microphone = MicrophoneMode.Automatic,
        holdModes = setOf(ListeningMode.Transparency, ListeningMode.NoiseCancellation),
        muteGesture = PressGesture.PressOnce,
        headGestures = true,
        pressSpeed = PressSpeed.Default,
        pressDuration = PressDuration.Default,
        oneAirPodAnc = true,
        toneVolume = 50f,
        volumeSwipe = true,
        swipeWait = SwipeWait.Default,
        optimizedChargeLimit = true,
        en352 = false,
    ),
)
