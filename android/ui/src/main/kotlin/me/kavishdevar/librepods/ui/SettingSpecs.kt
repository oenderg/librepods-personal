package me.kavishdevar.librepods.ui

import androidx.annotation.StringRes
import me.kavishdevar.librepods.ui.SettingSpec.Reveal

/**
 * Every setting of the shared pages. To add one, define it here and give it a row on its page, see
 * docs/fork/SETTINGS.md.
 */
object SettingSpecs {
    private val defined = mutableListOf<SettingSpec>()

    /** In the order they are defined below. */
    val all: List<SettingSpec> get() = defined

    private fun setting(
        key: String,
        @StringRes title: Int,
        page: Page,
        @StringRes description: Int? = null,
        @StringRes keywords: Int? = null,
        @StringRes section: Int? = null,
        needsConnection: Boolean = page.tab == MainTab.AirPods,
        demoOnly: Boolean = false,
        notReady: Boolean = false,
        permission: AppPermission? = null,
        offeredBy: (LibrePodsUiHost) -> Boolean = { true },
        reveal: Reveal? = null,
        supportedBy: (DeviceUiState) -> Boolean = { true },
    ) = SettingSpec(
        key = key,
        title = title,
        page = page,
        description = description,
        keywords = keywords,
        section = section,
        needsConnection = needsConnection,
        demoOnly = demoOnly,
        notReady = notReady,
        permission = permission,
        offeredBy = offeredBy,
        reveal = reveal,
        supportedBy = supportedBy,
    ).also { defined += it }

    /** A row that opens [route], on the page that comes before it. */
    private fun link(
        key: String,
        route: SubRoute,
        @StringRes description: Int? = null,
        @StringRes keywords: Int? = null,
        @StringRes title: Int = route.title,
        badge: SettingBadge? = null,
        needsConnection: Boolean = route.tab == MainTab.AirPods,
        demoOnly: Boolean = false,
        notReady: Boolean = false,
        reveal: Reveal? = null,
        supportedBy: (DeviceUiState) -> Boolean = { true },
    ) = SettingSpec(
        key = key,
        title = title,
        page = route.parent,
        description = description,
        keywords = keywords,
        badge = badge,
        opens = route,
        needsConnection = needsConnection,
        demoOnly = demoOnly,
        notReady = notReady,
        reveal = reveal,
        supportedBy = supportedBy,
    ).also { defined += it }

    // AirPods

    val ListeningMode = setting(
        key = "listening_mode",
        title = R.string.lpui_listening_mode,
        page = MainTab.AirPods,
        keywords = R.string.lpui_listening_mode_keywords,
        supportedBy = { it.listeningMode != null },
    )
    val ConversationAwareness = setting(
        key = "conversation_awareness",
        title = R.string.lpui_conversation_awareness,
        page = MainTab.AirPods,
        keywords = R.string.lpui_conversation_awareness_keywords,
        supportedBy = { it.conversationAwareness != null },
    )
    val MediaVolume = setting(
        key = "media_volume",
        title = R.string.lpui_media_volume,
        page = MainTab.AirPods,
        keywords = R.string.lpui_media_volume_keywords,
        demoOnly = true,
        reveal = Reveal(by = { ShowVolumeSlider }, shown = { state, _ -> state.showVolumeSlider }),
    )
    val AudioAndRouting = link(
        key = "audio_and_routing",
        route = SubRoute.AudioAndRouting,
        keywords = R.string.lpui_audio_and_routing_keywords,
        needsConnection = false,
        badge = SettingBadge(IosRed) { AppIcons.volume(badge = true) },
    )
    val HearingHealth = link(
        key = "hearing_health",
        route = SubRoute.HearingHealth,
        badge = SettingBadge(IosBlue) { AppIcons.hearingHealth(badge = true) },
    )
    val ControlsAndGestures = link(
        key = "controls_and_gestures",
        route = SubRoute.ControlsAndGestures,
        badge = SettingBadge(IosGrayBadge) { AppIcons.controls() },
    )
    val Accessibility = link(
        key = "accessibility",
        route = SubRoute.Accessibility,
        badge = SettingBadge(IosBlue) { AppIcons.accessibility() },
    )
    val Battery = link(
        key = "battery",
        route = SubRoute.Battery,
        badge = SettingBadge(IosGreen) { AppIcons.battery() },
        needsConnection = false,
    )
    val PrivacyAndSensors = link(
        key = "privacy_and_sensors",
        route = SubRoute.PrivacyAndSensors,
        badge = SettingBadge(IosBlue) { AppIcons.privacy() },
        needsConnection = false,
        supportedBy = { it.info.supportsHeartRate },
    )
    val DeviceName = setting(
        key = "device_name",
        title = R.string.lpui_device_name,
        page = MainTab.AirPods,
        section = R.string.lpui_about,
        keywords = R.string.lpui_device_name_keywords,
    )
    val SerialNumber = setting(
        key = "serial_number",
        title = R.string.lpui_serial_number,
        page = MainTab.AirPods,
        section = R.string.lpui_about,
        keywords = R.string.lpui_serial_number_keywords,
        needsConnection = false,
        supportedBy = { it.info.serialNumber.isNotEmpty() },
    )
    val FirmwareVersion = setting(
        key = "firmware_version",
        title = R.string.lpui_version,
        page = MainTab.AirPods,
        section = R.string.lpui_about,
        keywords = R.string.lpui_version_keywords,
        needsConnection = false,
        supportedBy = { it.info.firmwareVersion.isNotEmpty() },
    )

    // Audio & Routing

    val PersonalizedVolume = setting(
        key = "personalized_volume",
        title = R.string.lpui_personalized_volume,
        page = SubRoute.AudioAndRouting,
        description = R.string.lpui_personalized_volume_description,
        keywords = R.string.lpui_personalized_volume_keywords,
        supportedBy = { it.settings.personalizedVolume != null },
    )
    val AutomaticEarDetection = setting(
        key = "automatic_ear_detection",
        title = R.string.lpui_automatic_ear_detection,
        page = SubRoute.AudioAndRouting,
        description = R.string.lpui_automatic_ear_detection_description,
        keywords = R.string.lpui_automatic_ear_detection_keywords,
        supportedBy = { it.settings.earDetection != null },
    )
    val DisconnectWhenNotWearing = setting(
        key = "disconnect_when_not_wearing",
        title = R.string.lpui_disconnect_when_not_wearing,
        page = SubRoute.AudioAndRouting,
        keywords = R.string.lpui_disconnect_when_not_wearing_keywords,
        supportedBy = { it.settings.disconnectWhenNotWearing != null },
    )
    val ConnectToThisPhone = link(
        key = "connect_to_this_phone",
        route = SubRoute.AutomaticConnections,
        keywords = R.string.lpui_connect_to_this_phone_keywords,
        needsConnection = false,
    )
    val Equalizer = link(
        key = "equalizer",
        route = SubRoute.Equalizer,
        keywords = R.string.lpui_equalizer_keywords,
        supportedBy = { it.equalizer != null },
    )
    val Microphone = link(
        key = "microphone",
        route = SubRoute.Microphone,
        keywords = R.string.lpui_microphone_keywords,
        needsConnection = false,
        supportedBy = { it.settings.microphone != null },
    )
    val PauseFallingAsleep = setting(
        key = "pause_falling_asleep",
        title = R.string.lpui_pause_falling_asleep,
        page = SubRoute.AudioAndRouting,
        keywords = R.string.lpui_pause_falling_asleep_keywords,
        supportedBy = { it.settings.pauseWhenAsleep != null },
    )
    val ChargingCaseSounds = setting(
        key = "charging_case_sounds",
        title = R.string.lpui_charging_case_sounds,
        page = SubRoute.AudioAndRouting,
        keywords = R.string.lpui_charging_case_sounds_keywords,
        notReady = true,
        supportedBy = { it.settings.holdModes != null },
    )
    val OffListeningMode = setting(
        key = "off_listening_mode",
        title = R.string.lpui_off_listening_mode,
        page = SubRoute.AudioAndRouting,
        keywords = R.string.lpui_off_listening_mode_keywords,
        supportedBy = { it.listeningMode?.offSettingSupported == true },
    )

    // Connect to This Phone. LibrePods keeps all of these itself.

    val IncomingCalls = setting(
        key = "incoming_calls",
        title = R.string.lpui_incoming_calls,
        page = SubRoute.AutomaticConnections,
        keywords = R.string.lpui_incoming_calls_keywords,
        needsConnection = false,
        supportedBy = { it.settings.incomingCalls != null },
    )
    val MediaPlayback = setting(
        key = "media_playback",
        title = R.string.lpui_media,
        page = SubRoute.AutomaticConnections,
        keywords = R.string.lpui_media_keywords,
        needsConnection = false,
        supportedBy = { it.settings.media != null },
    )
    val TakeoverNonMediaSession = setting(
        key = "takeover_non_mediasession",
        title = R.string.lpui_takeover_non_mediasession,
        page = SubRoute.AutomaticConnections,
        description = R.string.lpui_takeover_non_mediasession_description,
        keywords = R.string.lpui_takeover_non_mediasession_keywords,
        needsConnection = false,
    )
    val ConnectWhenFree = setting(
        key = "connect_when_free",
        title = R.string.lpui_connect_when_free,
        page = SubRoute.AutomaticConnections,
        description = R.string.lpui_connect_when_free_description,
        keywords = R.string.lpui_connect_when_free_keywords,
        needsConnection = false,
        supportedBy = { it.settings.connectWhenFree != null },
    )
    val RulesWhenBluetoothTurnsOn = setting(
        key = "rules_when_bluetooth_turns_on",
        title = R.string.lpui_rules_when_bluetooth_turns_on,
        page = SubRoute.AutomaticConnections,
        description = R.string.lpui_rules_when_bluetooth_turns_on_description,
        keywords = R.string.lpui_rules_when_bluetooth_turns_on_keywords,
        needsConnection = false,
    )

    // Microphone

    val HiResMicrophone = link(
        key = "hi_res_microphone",
        route = SubRoute.HiResMicrophone,
        keywords = R.string.lpui_hi_res_mic_keywords,
        needsConnection = false,
    )

    // Hi-Res Microphone. LibrePods keeps all of these itself.

    val HiResMic = setting(
        key = "hi_res_mic",
        title = R.string.lpui_hi_res_mic,
        page = SubRoute.HiResMicrophone,
        description = R.string.lpui_hi_res_mic_description,
        keywords = R.string.lpui_hi_res_mic_keywords,
        needsConnection = false,
    )
    val HiResMicBluetoothApps = setting(
        key = "hi_res_mic_bluetooth_apps",
        title = R.string.lpui_hi_res_mic_bluetooth_apps,
        page = SubRoute.HiResMicrophone,
        description = R.string.lpui_hi_res_mic_bluetooth_apps_description,
        keywords = R.string.lpui_hi_res_mic_bluetooth_apps_keywords,
        needsConnection = false,
    )
    val HiResMicAppCalls = setting(
        key = "hi_res_mic_app_calls",
        title = R.string.lpui_hi_res_mic_app_calls,
        page = SubRoute.HiResMicrophone,
        description = R.string.lpui_hi_res_mic_app_calls_description,
        keywords = R.string.lpui_hi_res_mic_app_calls_keywords,
        needsConnection = false,
    )
    val HiResMicNoiseReduction = setting(
        key = "hi_res_mic_noise_reduction",
        title = R.string.lpui_hi_res_mic_noise_reduction,
        page = SubRoute.HiResMicrophone,
        description = R.string.lpui_hi_res_mic_noise_reduction_description,
        keywords = R.string.lpui_hi_res_mic_noise_reduction_keywords,
        needsConnection = false,
    )
    val HiResMicSilentStart = setting(
        key = "hi_res_mic_silent_start",
        title = R.string.lpui_hi_res_mic_silent_start,
        page = SubRoute.HiResMicrophone,
        description = R.string.lpui_hi_res_mic_silent_start_description,
        keywords = R.string.lpui_hi_res_mic_silent_start_keywords,
        section = R.string.lpui_recording_start_and_end,
        needsConnection = false,
    )
    val HiResMicWaitForQuiet = setting(
        key = "hi_res_mic_wait_for_quiet",
        title = R.string.lpui_hi_res_mic_wait_for_quiet,
        page = SubRoute.HiResMicrophone,
        description = R.string.lpui_hi_res_mic_wait_for_quiet_description,
        keywords = R.string.lpui_hi_res_mic_wait_for_quiet_keywords,
        section = R.string.lpui_recording_start_and_end,
        needsConnection = false,
    )
    val HiResMicMaxWait = setting(
        key = "hi_res_mic_max_wait",
        title = R.string.lpui_hi_res_mic_max_wait,
        page = SubRoute.HiResMicrophone,
        keywords = R.string.lpui_hi_res_mic_max_wait_keywords,
        section = R.string.lpui_recording_start_and_end,
        needsConnection = false,
        reveal = Reveal(by = { HiResMicWaitForQuiet }, shown = { state, _ -> state.common.values.hiResMic.waitForQuiet }),
    )
    val HiResMicKeepOn = setting(
        key = "hi_res_mic_keep_on",
        title = R.string.lpui_hi_res_mic_keep_on,
        page = SubRoute.HiResMicrophone,
        description = R.string.lpui_hi_res_mic_keep_on_description,
        keywords = R.string.lpui_hi_res_mic_keep_on_keywords,
        section = R.string.lpui_recording_start_and_end,
        needsConnection = false,
        reveal = Reveal(by = { HiResMicWaitForQuiet }, shown = { state, _ -> !state.common.values.hiResMic.waitForQuiet }),
    )

    // Hearing Health

    val HearingProtection = link(
        key = "hearing_protection",
        route = SubRoute.HearingProtection,
        keywords = R.string.lpui_hearing_protection_keywords,
    )
    val LoudSoundReduction = setting(
        key = "loud_sound_reduction",
        title = R.string.lpui_loud_sound_reduction,
        page = SubRoute.HearingProtection,
        description = R.string.lpui_loud_sound_reduction_description,
        keywords = R.string.lpui_loud_sound_reduction_keywords,
        supportedBy = { it.info.supportsLoudSoundReduction },
    )
    val En352Protection = setting(
        key = "en352_protection",
        title = R.string.lpui_en352,
        page = SubRoute.HearingProtection,
        keywords = R.string.lpui_en352_keywords,
        supportedBy = { it.settings.en352 != null },
    )
    val HearingAssistance = link(
        key = "hearing_assistance",
        route = SubRoute.HearingAssistance,
        keywords = R.string.lpui_hearing_assistance_keywords,
        demoOnly = true,
    )
    val TransparencyCustomization = link(
        key = "transparency_customization",
        route = SubRoute.TransparencyCustomization,
        title = R.string.lpui_transparency_customization,
        keywords = R.string.lpui_transparency_customization_keywords,
        supportedBy = { it.info.supportsLoudSoundReduction },
    )
    val CustomizeTransparency = setting(
        key = "customize_transparency",
        title = R.string.lpui_customize_transparency,
        page = SubRoute.TransparencyCustomization,
    )
    val Amplification = setting(
        key = "transparency_amplification",
        title = R.string.lpui_amplification,
        page = SubRoute.TransparencyCustomization,
    )
    val Balance = setting(
        key = "transparency_balance",
        title = R.string.lpui_balance,
        page = SubRoute.TransparencyCustomization,
    )
    val Tone = setting(
        key = "transparency_tone",
        title = R.string.lpui_tone,
        page = SubRoute.TransparencyCustomization,
    )
    val AmbientNoiseReduction = setting(
        key = "transparency_ambient_noise_reduction",
        title = R.string.lpui_ambient_noise_reduction,
        page = SubRoute.TransparencyCustomization,
    )
    val OwnVoiceAmplification = setting(
        key = "transparency_own_voice",
        title = R.string.lpui_own_voice_amplification,
        page = SubRoute.TransparencyCustomization,
        keywords = R.string.lpui_own_voice_amplification_keywords,
        // Unknown until the AirPods were asked
        supportedBy = { it.settings.customTransparency?.levels?.containsKey(TransparencyLevel.OwnVoice) != false },
    )
    val ConversationBoost = setting(
        key = "conversation_boost",
        title = R.string.lpui_conversation_boost,
        page = SubRoute.TransparencyCustomization,
        description = R.string.lpui_conversation_boost_description,
        keywords = R.string.lpui_conversation_boost_keywords,
    )

    // Controls & Gestures

    val PressHoldLeft = link(
        key = "press_hold_left",
        route = SubRoute.PressAndHold(isLeft = true),
        title = R.string.lpui_press_hold_left,
        keywords = R.string.lpui_press_hold_left_keywords,
        supportedBy = { it.settings.holdModes != null },
    )
    val PressHoldRight = link(
        key = "press_hold_right",
        route = SubRoute.PressAndHold(isLeft = false),
        title = R.string.lpui_press_hold_right,
        keywords = R.string.lpui_press_hold_right_keywords,
        supportedBy = { it.settings.holdModes != null },
    )
    /** On both of the pages above, search leads to the left one. */
    val HoldForAssistant = setting(
        key = "press_hold_assistant",
        title = R.string.lpui_voice_assistant,
        page = SubRoute.PressAndHold(isLeft = true),
        keywords = R.string.lpui_voice_assistant_keywords,
        notReady = true,
        supportedBy = { it.settings.holdModes != null },
    )
    val MuteUnmute = setting(
        key = "mute_unmute",
        title = R.string.lpui_mute_unmute,
        page = SubRoute.ControlsAndGestures,
        keywords = R.string.lpui_call_controls_keywords,
        supportedBy = { it.settings.muteGesture != null },
    )
    val EndCall = setting(
        key = "end_call",
        title = R.string.lpui_end_call,
        page = SubRoute.ControlsAndGestures,
        keywords = R.string.lpui_call_controls_keywords,
        supportedBy = { it.settings.muteGesture != null },
    )
    val HeadGestures = setting(
        key = "head_gestures",
        title = R.string.lpui_head_gestures,
        page = SubRoute.ControlsAndGestures,
        description = R.string.lpui_head_gestures_description,
        keywords = R.string.lpui_head_gestures_keywords,
        permission = AppPermission.Phone,
        supportedBy = { it.settings.headGestures != null },
    )
    val CameraRemote = setting(
        key = "camera_remote",
        title = R.string.lpui_camera_remote,
        page = SubRoute.ControlsAndGestures,
        keywords = R.string.lpui_camera_remote_keywords,
        notReady = true,
        supportedBy = { it.settings.holdModes != null },
    )

    // Accessibility

    val PressSpeed = setting(
        key = "press_speed",
        title = R.string.lpui_press_speed,
        page = SubRoute.Accessibility,
        keywords = R.string.lpui_press_speed_keywords,
        supportedBy = { it.settings.pressSpeed != null },
    )
    val PressDuration = setting(
        key = "press_duration",
        title = R.string.lpui_press_duration,
        page = SubRoute.Accessibility,
        supportedBy = { it.settings.pressDuration != null },
    )
    val OneAirPodAnc = setting(
        key = "one_airpod_anc",
        title = R.string.lpui_one_airpod_anc,
        page = SubRoute.Accessibility,
        description = R.string.lpui_one_airpod_anc_description,
        keywords = R.string.lpui_one_airpod_anc_keywords,
        supportedBy = { it.settings.oneAirPodAnc != null },
    )
    val ToneVolume = setting(
        key = "tone_volume",
        title = R.string.lpui_tone_volume,
        page = SubRoute.Accessibility,
        keywords = R.string.lpui_tone_volume_keywords,
        supportedBy = { it.settings.toneVolume != null },
    )
    val VolumeSwipe = setting(
        key = "volume_swipe",
        title = R.string.lpui_volume_swipe,
        page = SubRoute.Accessibility,
        description = R.string.lpui_volume_swipe_description,
        keywords = R.string.lpui_volume_swipe_keywords,
        supportedBy = { it.settings.volumeSwipe != null },
    )
    val SwipeWaitTime = setting(
        key = "swipe_wait_time",
        title = R.string.lpui_swipe_wait_time,
        page = SubRoute.Accessibility,
        reveal = Reveal(by = { VolumeSwipe }, shown = { _, device -> device?.settings?.volumeSwipe != false }),
        supportedBy = { it.settings.swipeWait != null },
    )

    // Battery

    val OptimizedChargeLimit = setting(
        key = "optimized_charge_limit",
        title = R.string.lpui_optimized_charge_limit,
        page = SubRoute.Battery,
        description = R.string.lpui_optimized_charge_limit_description,
        keywords = R.string.lpui_optimized_charge_limit_keywords,
        supportedBy = { it.settings.optimizedChargeLimit != null },
    )
    val ChargingNotifications = setting(
        key = "charging_notifications",
        title = R.string.lpui_charging_notifications,
        page = SubRoute.Battery,
        description = R.string.lpui_charging_notifications_description,
        keywords = R.string.lpui_charging_notifications_keywords,
        permission = AppPermission.LiveAlerts,
        needsConnection = false,
    )

    // Privacy & Sensors

    val MeasureHeartRate = setting(
        key = "measure_heart_rate",
        title = R.string.lpui_measure_heart_rate,
        page = SubRoute.PrivacyAndSensors,
        keywords = R.string.lpui_heart_rate_keywords,
        needsConnection = false,
    )
    val HeartRateInBackground = setting(
        key = "heart_rate_in_background",
        title = R.string.lpui_heart_rate_in_background,
        page = SubRoute.PrivacyAndSensors,
        keywords = R.string.lpui_heart_rate_in_background_keywords,
        needsConnection = false,
    )
    val HighHeartRateAlert = setting(
        key = "high_heart_rate_alert",
        title = R.string.lpui_high_heart_rate_alert,
        page = SubRoute.PrivacyAndSensors,
        keywords = R.string.lpui_high_heart_rate_alert_keywords,
        needsConnection = false,
        permission = AppPermission.Notifications,
    )
    val HeartRateLimit = setting(
        key = "heart_rate_limit",
        title = R.string.lpui_heart_rate_limit,
        page = SubRoute.PrivacyAndSensors,
        keywords = R.string.lpui_heart_rate_limit_keywords,
        needsConnection = false,
        reveal = Reveal(
            by = { HighHeartRateAlert },
            // Like the switch, which only shows on with the permission
            shown = { state, device ->
                device?.settings?.heartRateAlert == true && state.host.isGranted(AppPermission.Notifications)
            },
        ),
    )
    val SaveToHealthConnect = setting(
        key = "save_to_health_connect",
        title = R.string.lpui_save_to_health_connect,
        page = SubRoute.PrivacyAndSensors,
        keywords = R.string.lpui_save_to_health_connect_keywords,
        needsConnection = false,
        permission = AppPermission.HealthConnect,
    )
    val AllowAppsToMeasure = setting(
        key = "allow_apps_to_measure",
        title = R.string.lpui_allow_apps_to_measure,
        page = SubRoute.PrivacyAndSensors,
        description = R.string.lpui_allow_apps_to_measure_description,
        keywords = R.string.lpui_allow_apps_to_measure_keywords,
        needsConnection = false,
    )

    // Settings

    val Appearance = link(
        key = "appearance",
        route = SubRoute.AppAppearance,
        keywords = R.string.lpui_appearance_keywords,
        badge = SettingBadge(IosPurple) { AppIcons.appearance() },
    )
    val IconPack = setting(
        key = "icon_pack",
        title = R.string.lpui_icon_pack,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_icon_pack_keywords,
    )
    val Overlays = link(
        key = "overlays",
        route = SubRoute.AppOverlays,
        badge = SettingBadge(IosTeal) { AppIcons.overlays() },
    )
    val NotificationsAndQuickSettings = link(
        key = "notification_and_quick_settings",
        route = SubRoute.AppNotifications,
        keywords = R.string.lpui_quick_settings_tile_keywords,
        badge = SettingBadge(IosRed) { AppIcons.notifications() },
    )
    val Advanced = link(
        key = "advanced",
        route = SubRoute.AppAdvanced,
        badge = SettingBadge(IosGrayBadge) { AppIcons.advanced() },
    )
    val BatteryNotification = setting(
        key = "device_notification",
        title = R.string.lpui_battery_notification,
        page = SubRoute.AppNotifications,
        description = R.string.lpui_battery_notification_description,
        keywords = R.string.lpui_battery_notification_keywords,
        permission = AppPermission.Notifications,
    )
    val NotificationModeButtons = setting(
        key = "notification_mode_buttons",
        title = R.string.lpui_notification_mode_buttons,
        page = SubRoute.AppNotifications,
        description = R.string.lpui_notification_mode_buttons_description,
        keywords = R.string.lpui_notification_mode_buttons_keywords,
        permission = AppPermission.Notifications,
    )
    val ActAsAppleDevice = setting(
        key = "act_as_apple_device",
        title = R.string.lpui_act_as_apple_device,
        page = SubRoute.AppAdvanced,
        description = R.string.lpui_act_as_apple_device_description,
        keywords = R.string.lpui_act_as_apple_device_keywords,
    )
    val BleScanning = link(
        key = "ble_scanning",
        route = SubRoute.AppBleSettings,
        keywords = R.string.lpui_ble_scanning_keywords,
    )
    val NewDesign = setting(
        key = "new_design",
        title = R.string.lpui_new_design,
        page = SubRoute.AppAdvanced,
        description = R.string.lpui_new_design_description,
        keywords = R.string.lpui_new_design_keywords,
        offeredBy = { it.hasOldDesign },
    )
    val UiExperiments = link(
        key = "ui_experiments",
        route = SubRoute.AppUiExperiments,
        keywords = R.string.lpui_ui_experiments_keywords,
        demoOnly = true,
    )
    val About = link(
        key = "about_librepods",
        route = SubRoute.AppAbout,
        badge = SettingBadge(IosBlue) { AppIcons.info() },
    )
    val Licenses = link(
        key = "licenses",
        route = SubRoute.AppLicenses,
    )

    // Appearance

    val ThemeMode = setting(
        key = "theme_color_mode",
        title = R.string.lpui_theme_mode,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_theme_mode_keywords,
    )
    val DarkStyle = setting(
        key = "dark_theme_style",
        title = R.string.lpui_dark_style,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_dark_style_keywords,
        reveal = Reveal(by = { ThemeMode }, shown = { state, _ -> state.themeColorMode != ThemeColorMode.Light }),
    )
    val FollowMaterialColors = setting(
        key = "follow_material_colors",
        title = R.string.lpui_follow_material_colors,
        page = SubRoute.AppAppearance,
        description = R.string.lpui_follow_material_colors_description,
        keywords = R.string.lpui_follow_material_colors_keywords,
    )
    val DynamicColor = setting(
        key = "dynamic_color",
        title = R.string.lpui_dynamic_color,
        page = SubRoute.AppAppearance,
        description = R.string.lpui_dynamic_color_description,
        keywords = R.string.lpui_dynamic_color_keywords,
        reveal = Reveal(by = { FollowMaterialColors }, shown = { state, _ -> state.followMaterialColors }),
    )
    val PaletteStyle = setting(
        key = "palette_style",
        title = R.string.lpui_palette_style,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_palette_style_keywords,
        reveal = Reveal(by = { FollowMaterialColors }, shown = { state, _ -> state.followMaterialColors }),
    )
    val ColorfulBadges = setting(
        key = "colorful_badges",
        title = R.string.lpui_colorful_badges,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_colorful_badges_keywords,
    )
    val BadgeStyle = setting(
        key = "badge_style",
        title = R.string.lpui_badge_style,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_badge_style_keywords,
    )
    val PageScale = setting(
        key = "page_scale",
        title = R.string.lpui_page_scale,
        page = SubRoute.AppAppearance,
        description = R.string.lpui_page_scale_description,
        keywords = R.string.lpui_page_scale_keywords,
    )
    val HeroCard = setting(
        key = "show_hero_card",
        title = R.string.lpui_hero_card,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_hero_card_keywords,
    )
    val DeviceTileCard = setting(
        key = "show_device_tile_card",
        title = R.string.lpui_device_tile_card,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_device_tile_card_keywords,
    )
    val PodBatteryIcons = setting(
        key = "use_pod_battery_icons",
        title = R.string.lpui_pod_battery_icons,
        page = SubRoute.AppAppearance,
        description = R.string.lpui_pod_battery_icons_description,
        keywords = R.string.lpui_pod_battery_icons_keywords,
    )
    val SpringOverscroll = setting(
        key = "spring_overscroll",
        title = R.string.lpui_spring_overscroll,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_spring_overscroll_keywords,
    )
    val ContourGlow = setting(
        key = "contour_glow",
        title = R.string.lpui_contour_glow,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_contour_glow_keywords,
    )
    val PredictiveBack = setting(
        key = "predictive_back",
        title = R.string.lpui_predictive_back,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_predictive_back_keywords,
    )
    val PageTransition = setting(
        key = "page_transition",
        title = R.string.lpui_page_transition,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_page_transition_keywords,
    )
    val ShowVolumeSlider = setting(
        key = "show_volume_slider",
        title = R.string.lpui_show_volume_slider,
        page = SubRoute.AppAppearance,
        description = R.string.lpui_show_volume_slider_description,
        keywords = R.string.lpui_show_volume_slider_keywords,
        demoOnly = true,
    )
    val SearchButton = setting(
        key = "search_placement",
        title = R.string.lpui_search_button,
        page = SubRoute.AppAppearance,
        keywords = R.string.lpui_search_button_keywords,
    )
    val HideNavbarTitles = setting(
        key = "hide_nav_bar_titles",
        title = R.string.lpui_hide_navbar_titles,
        page = SubRoute.AppAppearance,
        description = R.string.lpui_hide_navbar_titles_description,
        keywords = R.string.lpui_hide_navbar_titles_keywords,
    )
    val CustomAirPodsIcon = setting(
        key = "always_custom_airpods_tab_icon",
        title = R.string.lpui_custom_airpods_icon,
        page = SubRoute.AppAppearance,
        description = R.string.lpui_custom_airpods_icon_description,
        keywords = R.string.lpui_custom_airpods_icon_keywords,
    )
    val CustomDevicesIcon = setting(
        key = "always_custom_devices_tab_icon",
        title = R.string.lpui_custom_devices_icon,
        page = SubRoute.AppAppearance,
        description = R.string.lpui_custom_devices_icon_description,
        keywords = R.string.lpui_custom_devices_icon_keywords,
    )

    // Overlays & Live Alerts

    val Style = setting(
        key = "overlay_style",
        title = R.string.lpui_overlay_style,
        page = SubRoute.AppOverlays,
        keywords = R.string.lpui_overlay_style_keywords,
    )

    // Which of the rows below are there goes by the style
    private val withLiveAlerts =
        Reveal(by = { Style }, shown = { state, _ -> state.app.values.overlayStyle == OverlayStyle.LiveAlerts })
    private val withIsland =
        Reveal(by = { Style }, shown = { state, _ -> state.app.values.overlayStyle == OverlayStyle.IslandAndCard })

    val ConnectedAlert = setting(
        key = "connected_alert",
        title = R.string.lpui_connected_alert,
        page = SubRoute.AppOverlays,
        keywords = R.string.lpui_connected_alert_keywords,
        permission = AppPermission.LiveAlerts,
    )
    val AlertModeButtons = setting(
        key = "alert_mode_buttons",
        title = R.string.lpui_alert_mode_buttons,
        page = SubRoute.AppOverlays,
        description = R.string.lpui_alert_mode_buttons_description,
        keywords = R.string.lpui_alert_mode_buttons_keywords,
        reveal = withLiveAlerts,
    )
    val MovedAlert = setting(
        key = "moved_alert",
        title = R.string.lpui_moved_alert,
        page = SubRoute.AppOverlays,
        keywords = R.string.lpui_moved_alert_keywords,
        permission = AppPermission.LiveAlerts,
    )
    val ModeChangeAlerts = setting(
        key = "mode_change_alerts",
        title = R.string.lpui_mode_change_alerts,
        page = SubRoute.AppOverlays,
        description = R.string.lpui_mode_change_alerts_description,
        keywords = R.string.lpui_mode_change_alerts_keywords,
        permission = AppPermission.LiveAlerts,
        // It's a pill, which can't be seen before Android 16
        offeredBy = { it.alertPlatform.hasPills },
        reveal = withLiveAlerts,
    )
    val PillSymbols = setting(
        key = "alert_pill_symbols",
        title = R.string.lpui_pill_symbols,
        page = SubRoute.AppOverlays,
        description = R.string.lpui_pill_symbols_description,
        keywords = R.string.lpui_pill_symbols_keywords,
        // Only Fluid Cloud has pictures in its pills
        offeredBy = { it.alertPlatform.fluidCloud },
        reveal = withLiveAlerts,
    )
    val CaseAlert = setting(
        key = "case_alert",
        title = R.string.lpui_case_alert,
        page = SubRoute.AppOverlays,
        description = R.string.lpui_case_alert_description,
        keywords = R.string.lpui_case_alert_keywords,
        permission = AppPermission.LiveAlerts,
    )

    val CustomizeIsland = link(
        key = "customize_island",
        route = SubRoute.AppCustomizeIsland,
        description = R.string.lpui_customize_overlay_description,
        keywords = R.string.lpui_overlay_style_keywords,
        reveal = withIsland,
    )
    val CustomizeCard = link(
        key = "customize_card",
        route = SubRoute.AppCustomizeCard,
        description = R.string.lpui_customize_overlay_description,
        keywords = R.string.lpui_overlay_style_keywords,
        reveal = withIsland,
    )

    // Customize Island (all redirect to Style while Live Alerts is selected)

    val IslandKeepCompactVisible = setting(
        key = "island_keep_compact_visible",
        title = R.string.lpui_island_keep_compact_visible,
        page = SubRoute.AppCustomizeIsland,
        description = R.string.lpui_island_keep_compact_visible_description,
        keywords = R.string.lpui_island_customize_keywords,
        reveal = withIsland,
    )
    val IslandAccessibilityService = setting(
        key = "island_accessibility_service",
        title = R.string.lpui_island_accessibility_service,
        page = SubRoute.AppCustomizeIsland,
        description = R.string.lpui_island_accessibility_service_description,
        keywords = R.string.lpui_island_accessibility_keywords,
        offeredBy = { it.supportsOverlayPreview },
        reveal = withIsland,
    )
    val IslandOffsetX = setting(
        key = "island_offset_x",
        title = R.string.lpui_horizontal_offset,
        page = SubRoute.AppCustomizeIsland,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val IslandOffsetY = setting(
        key = "island_offset_y",
        title = R.string.lpui_vertical_offset,
        page = SubRoute.AppCustomizeIsland,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )

    val IslandExpandedOpacity = setting(
        key = "island_expanded_opacity",
        title = R.string.lpui_opacity,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_island_customize_keywords,
        reveal = withIsland,
    )
    val IslandExpandedIcon = setting(
        key = "island_expanded_icon",
        title = R.string.lpui_overlay_icon,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_island_customize_keywords,
        reveal = withIsland,
    )
    val IslandListeningModeControls = setting(
        key = "island_listening_mode_controls",
        title = R.string.lpui_island_listening_mode_controls,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_alert_mode_buttons_keywords,
        reveal = withIsland,
    )
    val IslandExpandedBatteryStyle = setting(
        key = "island_expanded_battery_style",
        title = R.string.lpui_overlay_battery_style,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_island_customize_keywords,
        reveal = withIsland,
    )
    val IslandExpandedTapAction = setting(
        key = "island_expanded_tap_action",
        title = R.string.lpui_overlay_on_tap,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_island_customize_keywords,
        reveal = withIsland,
    )
    val IslandFontSize = setting(
        key = "island_font_size",
        title = R.string.lpui_overlay_font_size,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_island_customize_keywords,
        reveal = withIsland,
    )
    val IslandExpandedWidth = setting(
        key = "island_expanded_width",
        title = R.string.lpui_overlay_width,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val IslandExpandedHeight = setting(
        key = "island_expanded_height",
        title = R.string.lpui_overlay_height,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val IslandExpandedBorderRadius = setting(
        key = "island_expanded_border_radius",
        title = R.string.lpui_overlay_border_radius,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val IslandExpandedBorderWidth = setting(
        key = "island_expanded_border_width",
        title = R.string.lpui_overlay_border_width,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_expanded,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )

    val IslandCompactIcon = setting(
        key = "island_compact_icon",
        title = R.string.lpui_overlay_icon,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_compact,
        keywords = R.string.lpui_island_customize_keywords,
        reveal = withIsland,
    )
    val IslandCompactBatteryStyle = setting(
        key = "island_compact_battery_style",
        title = R.string.lpui_overlay_battery_style,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_compact,
        keywords = R.string.lpui_island_customize_keywords,
        reveal = withIsland,
    )
    val IslandCompactTapAction = setting(
        key = "island_compact_tap_action",
        title = R.string.lpui_overlay_on_tap,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_compact,
        keywords = R.string.lpui_island_customize_keywords,
        reveal = withIsland,
    )
    val IslandCompactWidth = setting(
        key = "island_compact_width",
        title = R.string.lpui_overlay_width,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_compact,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val IslandCompactHeight = setting(
        key = "island_compact_height",
        title = R.string.lpui_overlay_height,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_compact,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val IslandCompactBorderRadius = setting(
        key = "island_compact_border_radius",
        title = R.string.lpui_overlay_border_radius,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_compact,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val IslandCompactBorderWidth = setting(
        key = "island_compact_border_width",
        title = R.string.lpui_overlay_border_width,
        page = SubRoute.AppCustomizeIsland,
        section = R.string.lpui_island_compact,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )

    // Customize Card (all redirect to Style while Live Alerts is selected)

    val CardOpacity = setting(
        key = "card_opacity",
        title = R.string.lpui_opacity,
        page = SubRoute.AppCustomizeCard,
        keywords = R.string.lpui_card_customize_keywords,
        reveal = withIsland,
    )
    val CardShowCloseButton = setting(
        key = "card_show_close_button",
        title = R.string.lpui_card_show_close_button,
        page = SubRoute.AppCustomizeCard,
        keywords = R.string.lpui_card_customize_keywords,
        reveal = withIsland,
    )
    val CardShowConnectButton = setting(
        key = "card_show_connect_button",
        title = R.string.lpui_card_show_connect_button,
        page = SubRoute.AppCustomizeCard,
        keywords = R.string.lpui_card_customize_keywords,
        reveal = withIsland,
    )
    val CardUseVideo = setting(
        key = "card_use_video",
        title = R.string.lpui_card_use_video,
        page = SubRoute.AppCustomizeCard,
        keywords = R.string.lpui_card_customize_keywords,
        reveal = withIsland,
    )
    val CardOffsetY = setting(
        key = "card_offset_y",
        title = R.string.lpui_vertical_offset,
        page = SubRoute.AppCustomizeCard,
        section = R.string.lpui_size_and_position,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val CardWidth = setting(
        key = "card_width",
        title = R.string.lpui_overlay_width,
        page = SubRoute.AppCustomizeCard,
        section = R.string.lpui_size_and_position,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val CardHeight = setting(
        key = "card_height",
        title = R.string.lpui_overlay_height,
        page = SubRoute.AppCustomizeCard,
        section = R.string.lpui_size_and_position,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val CardBorderRadius = setting(
        key = "card_border_radius",
        title = R.string.lpui_overlay_border_radius,
        page = SubRoute.AppCustomizeCard,
        section = R.string.lpui_size_and_position,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )
    val CardBorderWidth = setting(
        key = "card_border_width",
        title = R.string.lpui_overlay_border_width,
        page = SubRoute.AppCustomizeCard,
        section = R.string.lpui_size_and_position,
        keywords = R.string.lpui_overlay_size_keywords,
        reveal = withIsland,
    )

    // Quick Settings Tile

    val TileBatteryRing = setting(
        key = "tile_ring",
        title = R.string.lpui_tile_ring,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_tile_appearance_keywords,
    )
    val TileRingSymbols = setting(
        key = "tile_symbols",
        title = R.string.lpui_tile_symbols,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_tile_appearance_keywords,
    )
    val TileDisconnectedSymbols = setting(
        key = "tile_disconnected_symbols",
        title = R.string.lpui_tile_disconnected_symbols,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_tile_appearance_keywords,
    )
    val TileSymbolSize = setting(
        key = "tile_symbol_scale",
        title = R.string.lpui_tile_symbol_size,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_tile_appearance_keywords,
    )
    val TileText = setting(
        key = "tile_text",
        title = R.string.lpui_tile_text,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_tile_appearance_keywords,
    )
    val TileChargingIndicator = setting(
        key = "tile_charging_indicator",
        title = R.string.lpui_tile_charging_indicator,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_tile_appearance_keywords,
    )
    val TapAction = setting(
        key = "tile_tap_behavior",
        title = R.string.lpui_tile_tap_action,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_quick_settings_tile_keywords,
    )
    val DisconnectedAction = setting(
        key = "tile_disconnected_behavior",
        title = R.string.lpui_tile_disconnected_action,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_tile_disconnected_keywords,
    )
    val HoldAction = setting(
        key = "tile_hold_behavior",
        title = R.string.lpui_tile_hold_action,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_quick_settings_tile_keywords,
    )
    val ModesToCycle = setting(
        key = "tile_modes_to_cycle",
        title = R.string.lpui_modes_to_cycle,
        page = SubRoute.AppNotifications,
        keywords = R.string.lpui_quick_settings_tile_keywords,
        reveal = Reveal(by = { TapAction }, shown = { state, _ -> state.app.values.tileTapAction == QsTileTapAction.CycleModes }),
    )

    // BLE Scanning Settings

    val ScanMode = setting(
        key = "ble_scan_mode",
        title = R.string.lpui_scan_mode,
        page = SubRoute.AppBleSettings,
    )
    val ReportDelay = setting(
        key = "ble_report_delay",
        title = R.string.lpui_report_delay,
        page = SubRoute.AppBleSettings,
    )

    // UI Experiments

    val HeroSwitcher = setting(
        key = "show_hero_switcher",
        title = R.string.lpui_hero_switcher,
        page = SubRoute.AppUiExperiments,
        keywords = R.string.lpui_hero_switcher_keywords,
    )
    val SolidEarTips = setting(
        key = "tabler_airpods_solid_tips",
        title = R.string.lpui_solid_ear_tips,
        page = SubRoute.AppUiExperiments,
        reveal = Reveal(by = { CustomAirPodsIcon }, shown = { state, _ -> state.airPodsTabIconHasEarTips }),
    )

    /** What search shows before anything is typed. */
    internal val suggested = listOf(
        Equalizer,
        ConversationAwareness,
        HiResMicrophone,
        En352Protection,
        VolumeSwipe,
        NotificationsAndQuickSettings,
    )

    private val links: Map<SubRoute, SettingSpec> = buildMap { all.forEach { spec -> spec.opens?.let { put(it, spec) } } }

    /** The row that opens [page]. */
    internal fun opening(page: SubRoute): SettingSpec? = links[page]
}
