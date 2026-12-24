package me.kavishdevar.librepods.presentation.screens.apple

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.presentation.components.primitives.StyledList
import me.kavishdevar.librepods.presentation.components.primitives.StyledScaffold
import me.kavishdevar.librepods.presentation.components.primitives.StyledToggle
import me.kavishdevar.librepods.presentation.components.primitives.StyledSlider
import me.kavishdevar.librepods.services.HiResMicManager
import me.kavishdevar.librepods.presentation.components.primitives.styledListItem
import me.kavishdevar.librepods.presentation.viewmodel.AppleViewModel
import kotlin.math.roundToInt

@Composable
fun MicrophoneSettingsRoute(
    viewModel: AppleViewModel,
    navigateBack: (() -> Unit)?
) {
    val uiState by viewModel.uiState.collectAsState()

    val state = uiState.state

    val id = ControlCommandIdentifier.MIC_MODE

    // Research toggle: HiResMicManager listens to this pref and arms/disarms right away.
    val prefs = LocalContext.current.getSharedPreferences(HiResMicManager.PREFS, android.content.Context.MODE_PRIVATE)
    var hiResMic by remember { mutableStateOf(prefs.getBoolean(HiResMicManager.KEY_ENABLED, false)) }
    var onlyBtApps by remember { mutableStateOf(prefs.getBoolean(HiResMicManager.KEY_ONLY_BT_APPS, true)) }
    var voip by remember { mutableStateOf(prefs.getBoolean(HiResMicManager.KEY_VOIP, false)) }
    var noiseReduction by remember { mutableStateOf(prefs.getBoolean(HiResMicManager.KEY_NOISE_REDUCTION, false)) }
    var silentStart by remember { mutableStateOf(prefs.getBoolean(HiResMicManager.KEY_SILENT_START, true)) }
    var lingerS by remember { mutableStateOf(prefs.getInt(HiResMicManager.KEY_LINGER_S, 0)) }
    var waitForQuiet by remember { mutableStateOf(prefs.getBoolean(HiResMicManager.KEY_WAIT_FOR_QUIET, HiResMicManager.DEFAULT_WAIT_FOR_QUIET)) }
    var quietMaxS by remember {
        mutableStateOf(prefs.getInt(HiResMicManager.KEY_QUIET_MAX_S, HiResMicManager.DEFAULT_QUIET_MAX_S))
    }

    MicrophoneSettingsScreen(
        hiResMic = hiResMic,
        onHiResMicChanged = {
            hiResMic = it
            prefs.edit().putBoolean(HiResMicManager.KEY_ENABLED, it).apply()
        },
        onlyBtApps = onlyBtApps,
        onOnlyBtAppsChanged = {
            onlyBtApps = it
            prefs.edit().putBoolean(HiResMicManager.KEY_ONLY_BT_APPS, it).apply()
        },
        voip = voip,
        onVoipChanged = {
            voip = it
            prefs.edit().putBoolean(HiResMicManager.KEY_VOIP, it).apply()
        },
        noiseReduction = noiseReduction,
        onNoiseReductionChanged = {
            noiseReduction = it
            prefs.edit().putBoolean(HiResMicManager.KEY_NOISE_REDUCTION, it).apply()
        },
        silentStart = silentStart,
        onSilentStartChanged = {
            silentStart = it
            prefs.edit().putBoolean(HiResMicManager.KEY_SILENT_START, it).apply()
        },
        lingerS = lingerS,
        onLingerChanged = {
            if (it != lingerS) {
                lingerS = it
                prefs.edit().putInt(HiResMicManager.KEY_LINGER_S, it).apply()
            }
        },
        waitForQuiet = waitForQuiet,
        onWaitForQuietChanged = {
            waitForQuiet = it
            prefs.edit().putBoolean(HiResMicManager.KEY_WAIT_FOR_QUIET, it).apply()
        },
        quietMaxS = quietMaxS,
        onQuietMaxChanged = {
            if (it != quietMaxS) {
                quietMaxS = it
                prefs.edit().putInt(HiResMicManager.KEY_QUIET_MAX_S, it).apply()
            }
        },
        navigateBack = navigateBack,
        selectedMode = state.controlStates[id]?.getOrNull(0)?.toInt() ?: 0,
        onMicrophoneSettingsChanged = {
            viewModel.setControlCommand(id, it)
        }
    )
}

@Composable
fun MicrophoneSettingsScreen(
    navigateBack: (() -> Unit)?,
    selectedMode: Int,
    onMicrophoneSettingsChanged: (Int) -> Unit,
    hiResMic: Boolean = false,
    onHiResMicChanged: (Boolean) -> Unit = {},
    onlyBtApps: Boolean = true,
    onOnlyBtAppsChanged: (Boolean) -> Unit = {},
    voip: Boolean = false,
    onVoipChanged: (Boolean) -> Unit = {},
    noiseReduction: Boolean = false,
    onNoiseReductionChanged: (Boolean) -> Unit = {},
    silentStart: Boolean = true,
    onSilentStartChanged: (Boolean) -> Unit = {},
    lingerS: Int = 0,
    onLingerChanged: (Int) -> Unit = {},
    waitForQuiet: Boolean = HiResMicManager.DEFAULT_WAIT_FOR_QUIET,
    onWaitForQuietChanged: (Boolean) -> Unit = {},
    quietMaxS: Int = HiResMicManager.DEFAULT_QUIET_MAX_S,
    onQuietMaxChanged: (Int) -> Unit = {}
) {
    val scrollState = rememberScrollState()

    StyledScaffold(
        title = stringResource(R.string.microphone),
        navigateBack = navigateBack
    ) { topPadding, bottomPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = 8.dp)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(topPadding))

            StyledList {
                styledListItem(
                    contentText = stringResource(R.string.microphone_automatic),
                    selected = selectedMode == 0,
                    onClick = { onMicrophoneSettingsChanged(0) }
                )

                styledListItem(
                    contentText = stringResource(R.string.microphone_always_right),
                    selected = selectedMode == 1,
                    onClick = { onMicrophoneSettingsChanged(1) }
                )

                styledListItem(
                    contentText = stringResource(R.string.microphone_always_left),
                    selected = selectedMode == 2,
                    onClick = { onMicrophoneSettingsChanged(2) }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            StyledToggle(
                title = "Research",
                label = "Hi-res mic (test)",
                description = "Apps that record get the AirPods' high-quality mic instead of the phone's. " +
                    "Off: apps use the phone mic.",
                checked = hiResMic,
                onCheckedChange = onHiResMicChanged
            )

            StyledToggle(
                label = "Only apps that ask for the Bluetooth mic",
                description = "On: assistants like Gemini get the hi-res mic instead of call mode, and apps like the " +
                    "Camera keep the phone mic. Off: every recording app gets the hi-res mic.",
                checked = onlyBtApps,
                enabled = hiResMic,
                onCheckedChange = onOnlyBtAppsChanged
            )

            StyledToggle(
                label = "App calls on the hi-res mic (experimental)",
                description = "Calls in apps like WhatsApp, Telegram or Discord stay on the AirPods' music link and " +
                    "use the hi-res mic instead of switching to the Bluetooth call link. Needs the LSPosed module " +
                    "with System Framework in its scope. Phone calls are not affected.",
                checked = voip,
                enabled = hiResMic,
                onCheckedChange = onVoipChanged
            )

            StyledToggle(
                label = "Noise reduction",
                description = "Removes background noise like a room full of people, fans or traffic from the hi-res " +
                    "mic on the phone (DeepFilterNet3). Adds about 20 ms of delay.",
                checked = noiseReduction,
                enabled = hiResMic,
                onCheckedChange = onNoiseReductionChanged
            )

            StyledToggle(
                label = "Start on the AirPods mic",
                description = "On: voice messages and other recordings use the AirPods mic from the start. The first " +
                    "moment (about 0.2–0.5 s) is silent while the AirPods' mic starts, as on an iPhone. Off: the phone " +
                    "mic records that moment, then the recording switches to the AirPods with an audible jump.",
                checked = silentStart,
                enabled = hiResMic,
                onCheckedChange = onSilentStartChanged
            )

            StyledToggle(
                label = "Wait until audio stops",
                description = "Stopping the AirPods' mic briefly interrupts what's playing on them (about 0.4 s). On: " +
                    "the mic stays on after a recording until no app has played audio for a second, so an " +
                    "assistant's spoken reply isn't cut. Off: it stops after the time below.",
                checked = waitForQuiet,
                enabled = hiResMic,
                onCheckedChange = onWaitForQuietChanged
            )

            StyledSlider(
                label = "Keep the mic on after recording",
                value = lingerS.toFloat(),
                onValueChange = { onLingerChanged(it.roundToInt()) },
                valueRange = 0f..HiResMicManager.MAX_LINGER_S.toFloat(),
                snapPoints = listOf(0f, 5f, 10f, 15f, 20f, 30f, 45f, 60f),
                startLabel = "Off",
                endLabel = "${HiResMicManager.MAX_LINGER_S} s",
                description = (if (lingerS == 0) "Off: the AirPods' mic stops as soon as a recording ends."
                    else "The AirPods' mic keeps running for $lingerS s after a recording ends, so the next one " +
                        "starts without waiting for it."),
                enabled = hiResMic && !waitForQuiet,
                independent = true
            )

            if (waitForQuiet) {
                StyledSlider(
                    label = "Stop anyway after",
                    value = quietMaxS.toFloat(),
                    onValueChange = { onQuietMaxChanged(it.roundToInt()) },
                    valueRange = HiResMicManager.MIN_QUIET_MAX_S.toFloat()..HiResMicManager.MAX_QUIET_MAX_S.toFloat(),
                    snapPoints = listOf(5f, 10f, 15f, 20f, 30f, 45f, 60f),
                    startLabel = "${HiResMicManager.MIN_QUIET_MAX_S} s",
                    endLabel = "${HiResMicManager.MAX_QUIET_MAX_S} s",
                    description = "If audio is still playing $quietMaxS s after a recording ends (music, say), " +
                        "the mic stops anyway.",
                    enabled = hiResMic,
                    independent = true
                )
            }

            Spacer(modifier = Modifier.height(bottomPadding))
        }
    }
}
