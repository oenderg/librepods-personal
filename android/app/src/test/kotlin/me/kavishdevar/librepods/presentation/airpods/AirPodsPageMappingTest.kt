package me.kavishdevar.librepods.presentation.airpods

import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.AACPPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.AACPPacketLog
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.ControlCommandPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.packet.CustomEqPacket
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommand
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.bluetooth.aacp.types.CustomEq
import me.kavishdevar.librepods.core.devices.AirPodsModel
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleMetadata
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatterySource
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.core.devices.PacketDestination
import me.kavishdevar.librepods.ui.BatteryCharge
import me.kavishdevar.librepods.ui.BatteryReading
import me.kavishdevar.librepods.ui.DeviceBattery
import me.kavishdevar.librepods.ui.DeviceConnectionState
import me.kavishdevar.librepods.ui.EqualizerState
import me.kavishdevar.librepods.ui.ListeningMode
import me.kavishdevar.librepods.ui.MainTab
import me.kavishdevar.librepods.ui.Page
import me.kavishdevar.librepods.ui.SettingSpecs
import me.kavishdevar.librepods.ui.SubRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirPodsPageMappingTest {
    private val flatEq = CustomEq(state = 1, low = 50, mid = 50, high = 50)

    private fun battery(component: BatteryComponent, level: Int, status: BatteryStatus) =
        Battery(component, level, status, BatterySource.AACP, 0L)

    private fun controls(vararg values: Pair<ControlCommandIdentifier, Int>): ControlValues =
        values.associate { (identifier, value) -> identifier to byteArrayOf(value.toByte()) }

    private fun page(
        model: AirPodsModel = AirPodsModel.AIRPODS_PRO_3,
        firmware: String = "9B47",
        connection: ConnectionState = ConnectionState.CONNECTED,
        battery: Set<Battery> = emptySet(),
        controls: ControlValues = emptyMap(),
        customEq: CustomEq? = flatEq,
        reportedMode: ListeningMode? = ListeningMode.Transparency,
        pending: PendingChanges = PendingChanges(),
        isPremium: Boolean = true,
    ) = airPodsPageState(
        macAddress = MacAddress("00:00:00:00:00:01"),
        connection = connection,
        metadata = AppleMetadata(name = "Test AirPods", model = model, version3 = firmware),
        battery = battery,
        controls = controls,
        customEq = customEq,
        reportedMode = reportedMode,
        pending = pending,
        isPremium = isPremium,
    )

    private fun packet(mode: Int, destination: PacketDestination) = ControlCommandPacket(
        ControlCommand(ControlCommandIdentifier.LISTENING_MODE, byteArrayOf(mode.toByte())),
        destination,
    )

    // Battery

    private fun log(vararg packets: AACPPacket) = packets.fold(AACPPacketLog()) { log, packet -> log + packet }

    @Test
    fun chargingAndOptimizedChargingStayApart() {
        val battery = setOf(
            battery(BatteryComponent.LEFT, 76, BatteryStatus.OPTIMIZED_CHARGING),
            battery(BatteryComponent.RIGHT, 45, BatteryStatus.NOT_CHARGING),
            battery(BatteryComponent.CASE, 5, BatteryStatus.CHARGING),
        ).toDeviceBattery()
        assertEquals(
            DeviceBattery(
                left = BatteryReading(76, BatteryCharge.Optimized),
                right = BatteryReading(45),
                case = BatteryReading(5, BatteryCharge.Charging),
            ),
            battery,
        )
    }

    @Test
    fun partsThatAreAwayShowTheirLastLevel() {
        val battery = setOf(battery(BatteryComponent.CASE, 80, BatteryStatus.DISCONNECTED)).toDeviceBattery()
        assertEquals(BatteryReading(80, stale = true), battery.case)
    }

    @Test
    fun unknownLevelsAreNotShownAsNumbers() {
        val battery = setOf(
            battery(BatteryComponent.LEFT, 0, BatteryStatus.DISCONNECTED),
            battery(BatteryComponent.RIGHT, -1, BatteryStatus.NOT_CHARGING),
            battery(BatteryComponent.CASE, 127, BatteryStatus.UNKNOWN),
        ).toDeviceBattery()
        assertEquals(DeviceBattery(), battery)
    }

    @Test
    fun onePodOnly() {
        val battery = setOf(battery(BatteryComponent.LEFT, 64, BatteryStatus.NOT_CHARGING)).toDeviceBattery()
        assertEquals(DeviceBattery(left = BatteryReading(64)), battery)
    }

    @Test
    fun overEarModelsHaveOneBattery() {
        val page = page(
            model = AirPodsModel.AIRPODS_MAX_USBC,
            battery = setOf(battery(BatteryComponent.HEADSET, 52, BatteryStatus.NOT_CHARGING)),
        )
        assertTrue(page.info.overEar)
        assertEquals(DeviceBattery(headset = BatteryReading(52)), page.battery)
    }

    // Capabilities

    @Test
    fun modelsWithoutListeningModesHaveNoSelector() {
        assertNull(page(model = AirPodsModel.AIRPODS_4).listeningMode)
        assertNull(page(model = AirPodsModel.AIRPODS_4).conversationAwareness)
    }

    @Test
    fun theFirstProHasNoAdaptiveAndNoOffSetting() {
        val listening = page(model = AirPodsModel.AIRPODS_PRO_1, firmware = "7A305").listeningMode!!
        assertEquals(listOf(ListeningMode.Transparency, ListeningMode.NoiseCancellation), listening.modes)
        assertFalse(listening.offSettingSupported)
    }

    @Test
    fun theEqualizerNeedsFirmware9() {
        assertNull(page(firmware = "8B39").equalizer)
        assertNull(page(firmware = "").equalizer)
        // Not reported yet
        assertNull(page(customEq = null).equalizer)
        assertEquals(
            EqualizerState(custom = true, low = 0.7f, mid = 0.5f, high = 0.2f),
            page(customEq = CustomEq(state = 2, low = 70, mid = 50, high = 20)).equalizer,
        )
    }

    @Test
    fun valuesNobodyReportedAreLeftOut() {
        assertNull(page(reportedMode = null).listeningMode)
        assertNull(page().conversationAwareness)
        val known = controls(ControlCommandIdentifier.CONVERSATION_DETECT_CONFIG to 2)
        assertEquals(false, page(controls = known).conversationAwareness)
        assertNull(page(controls = known, isPremium = false).conversationAwareness)
    }

    @Test
    fun controlValues() {
        val listening = page(
            controls = controls(
                ControlCommandIdentifier.ALLOW_OFF_OPTION to 1,
                ControlCommandIdentifier.AUTO_ANC_STRENGTH to 95,
            ),
        ).listeningMode!!
        assertTrue(listening.offAllowed)
        assertEquals(0.95f, listening.adaptiveLevel)
        assertFalse(
            page(controls = controls(ControlCommandIdentifier.ALLOW_OFF_OPTION to 2)).listeningMode!!.offAllowed,
        )
    }

    @Test
    fun connectionStates() {
        assertEquals(DeviceConnectionState.Connected, page(connection = ConnectionState.CONNECTED).connection)
        assertEquals(DeviceConnectionState.Nearby, page(connection = ConnectionState.AVAILABLE).connection)
        assertEquals(DeviceConnectionState.Nearby, page(connection = ConnectionState.CONNECTING).connection)
        for (away in listOf(ConnectionState.DISCONNECTING, ConnectionState.DISCONNECTED)) {
            assertEquals(DeviceConnectionState.Offline, page(connection = away).connection)
        }
    }

    // Changes the AirPods haven't confirmed

    private fun KeptControls.byte(identifier: ControlCommandIdentifier) = values[identifier]?.firstOrNull()?.toInt()

    @Test
    fun aChangeDuringADropLeavesTheOtherValuesAlone() {
        val kept = KeptControls()
        kept.update(true, controls(ControlCommandIdentifier.CLICK_HOLD_INTERVAL to 1, ControlCommandIdentifier.VOLUME_SWIPE_MODE to 1))
        kept.update(true, emptyMap())
        kept.update(false, controls(ControlCommandIdentifier.VOLUME_SWIPE_MODE to 2))
        kept.update(false, emptyMap())
        assertEquals(1, kept.byte(ControlCommandIdentifier.CLICK_HOLD_INTERVAL))
        assertEquals(1, kept.byte(ControlCommandIdentifier.VOLUME_SWIPE_MODE))
    }

    @Test
    fun valuesStayUntilTheNextConnectionReportsThem() {
        val kept = KeptControls()
        kept.update(false, controls(ControlCommandIdentifier.CLICK_HOLD_INTERVAL to 1))
        assertEquals(1, kept.byte(ControlCommandIdentifier.CLICK_HOLD_INTERVAL))
        kept.update(true, controls(ControlCommandIdentifier.VOLUME_SWIPE_MODE to 1))
        assertEquals(1, kept.byte(ControlCommandIdentifier.CLICK_HOLD_INTERVAL))
        kept.update(true, controls(ControlCommandIdentifier.VOLUME_SWIPE_MODE to 1, ControlCommandIdentifier.CLICK_HOLD_INTERVAL to 2))
        assertEquals(2, kept.byte(ControlCommandIdentifier.CLICK_HOLD_INTERVAL))
    }

    @Test
    fun earDetectionStartsOverWithEveryConnection() {
        val kept = KeptControls()
        kept.update(true, controls(ControlCommandIdentifier.EAR_DETECTION_CONFIG to 2))
        kept.update(false, emptyMap())
        assertEquals(2, kept.byte(ControlCommandIdentifier.EAR_DETECTION_CONFIG))
        kept.update(true, controls(ControlCommandIdentifier.VOLUME_SWIPE_MODE to 1))
        assertEquals(null, kept.byte(ControlCommandIdentifier.EAR_DETECTION_CONFIG))
    }

    @Test
    fun aSentModeIsNotAReport() {
        val reported = AirPodsReports()
        val sent = log(packet(2, PacketDestination.HOST), packet(4, PacketDestination.DEVICE))
        // LibrePods writes the new mode into its control values as soon as it sends it
        reported.update(
            AppleState(
                controlStates = controls(ControlCommandIdentifier.LISTENING_MODE to 4),
                aacpPackets = sent,
            ),
        )
        assertEquals(ListeningMode.NoiseCancellation, reported.mode)
        reported.update(AppleState(aacpPackets = sent + packet(4, PacketDestination.HOST)))
        assertEquals(ListeningMode.Adaptive, reported.mode)
        assertEquals(2, reported.modeReports)
    }

    @Test
    fun theSavedModeCountsUntilTheFirstReportAndTheLastOneSurvivesADisconnect() {
        val reported = AirPodsReports()
        reported.update(AppleState(controlStates = controls(ControlCommandIdentifier.LISTENING_MODE to 3)))
        assertEquals(ListeningMode.Transparency, reported.mode)
        reported.update(AppleState(aacpPackets = log(packet(2, PacketDestination.HOST))))
        reported.update(AppleState())
        assertEquals(ListeningMode.NoiseCancellation, reported.mode)
        // Same length as before, but a new connection
        reported.update(AppleState(aacpPackets = log(packet(4, PacketDestination.HOST))))
        assertEquals(ListeningMode.Adaptive, reported.mode)
    }

    @Test
    fun theOffThatStartsEveryConnectionIsNotTheMode() {
        val reported = AirPodsReports()
        reported.update(AppleState(aacpPackets = log(packet(4, PacketDestination.HOST))))
        reported.update(AppleState())
        val connection = log(packet(1, PacketDestination.HOST))
        reported.update(AppleState(aacpPackets = connection))
        assertEquals(ListeningMode.Adaptive, reported.mode)
        reported.update(AppleState(aacpPackets = connection + packet(3, PacketDestination.HOST)))
        assertEquals(ListeningMode.Transparency, reported.mode)

        // Really in Off: it's reported again
        val next = log(packet(1, PacketDestination.HOST))
        reported.update(AppleState())
        reported.update(AppleState(aacpPackets = next))
        assertEquals(ListeningMode.Transparency, reported.mode)
        reported.update(AppleState(aacpPackets = next + packet(1, PacketDestination.HOST)))
        assertEquals(ListeningMode.Off, reported.mode)
    }

    @Test
    fun theEqualizerIsKnownOnceTheAirPodsReportIt() {
        val reported = AirPodsReports()
        val eq = CustomEq(state = 2, low = 20, mid = 40, high = 60)
        reported.update(AppleState(aacpPackets = log(CustomEqPacket(eq, PacketDestination.DEVICE))))
        assertFalse(reported.hasEqualizer)
        reported.update(AppleState(aacpPackets = log(CustomEqPacket(eq, PacketDestination.HOST))))
        assertTrue(reported.hasEqualizer)
    }

    /** More than the log keeps, and nothing the page wants to know. */
    private fun AACPPacketLog.withManyMore(): AACPPacketLog = (0..AACPPacketLog.MAX_PACKETS).fold(this) { log, _ ->
        log + ControlCommandPacket(ControlCommand(ControlCommandIdentifier.OWNS_CONNECTION, byteArrayOf(1)), PacketDestination.HOST)
    }

    @Test
    fun aLongConnectionIsReadLikeAShortOne() {
        val reported = AirPodsReports()
        var log = log(packet(1, PacketDestination.HOST), packet(4, PacketDestination.HOST))
        reported.update(AppleState(aacpPackets = log))
        assertEquals(1, reported.modeReports)
        log = log.withManyMore()
        reported.update(AppleState(aacpPackets = log))
        log += packet(3, PacketDestination.HOST)
        reported.update(AppleState(aacpPackets = log))
        assertEquals(ListeningMode.Transparency, reported.mode)
        assertEquals("Nothing counts twice", 2, reported.modeReports)
        // A real Off, long after the one that started the connection
        log += packet(1, PacketDestination.HOST)
        reported.update(AppleState(aacpPackets = log))
        assertEquals(ListeningMode.Off, reported.mode)
    }

    @Test
    fun aPageOpenedLateKnowsWhatWasReportedLongAgo() {
        val eq = CustomEqPacket(CustomEq(state = 2, low = 20, mid = 40, high = 60), PacketDestination.HOST)
        val mic = ControlCommandPacket(ControlCommand(ControlCommandIdentifier.MIC_MODE, byteArrayOf(2)), PacketDestination.DEVICE)
        fun late(vararg modes: Int) = AirPodsReports().apply {
            val packets = modes.map { packet(it, PacketDestination.HOST) } + eq + mic
            update(AppleState(aacpPackets = log(*packets.toTypedArray()).withManyMore()))
        }
        assertEquals(ListeningMode.Adaptive, late(1, 3, 2, 4).mode)
        assertEquals("Reported twice, so it's real", ListeningMode.Off, late(1, 1).mode)
        assertEquals("Only the start of the connection", null, late(1).mode)
        assertTrue(late(1, 4).hasEqualizer)
        assertEquals(2.toByte(), late(1, 4).unreported[ControlCommandIdentifier.MIC_MODE]?.single())
    }

    @Test
    fun aPickedModeIsShownUntilAReportThatCameAfterIt() {
        val reported = AirPodsReports()
        val first = log(packet(2, PacketDestination.HOST))
        reported.update(AppleState(aacpPackets = first))
        // Adaptive, then right back to Noise Cancellation, which the old report already says
        val pending = PendingChanges(mode = PickedMode(ListeningMode.NoiseCancellation, reported.modeReports))
        assertEquals(pending, pending.settle(reported, emptyMap(), flatEq))

        val adaptive = first + packet(4, PacketDestination.HOST)
        reported.update(AppleState(aacpPackets = adaptive))
        assertEquals(pending, pending.settle(reported, emptyMap(), flatEq))
        assertEquals(
            ListeningMode.NoiseCancellation,
            page(reportedMode = reported.mode, pending = pending).listeningMode?.mode,
        )

        reported.update(AppleState(aacpPackets = adaptive + packet(2, PacketDestination.HOST)))
        assertEquals(PendingChanges(), pending.settle(reported, emptyMap(), flatEq))
    }

    @Test
    fun aDraggedLevelStaysUntilItWasSent() {
        val pending = PendingChanges(adaptiveLevel = 0.634f)
        val before = controls(ControlCommandIdentifier.AUTO_ANC_STRENGTH to 20)
        assertEquals(pending, pending.settle(AirPodsReports(), before, flatEq))
        assertEquals(0.634f, page(controls = before, pending = pending).listeningMode?.adaptiveLevel)
        val after = controls(ControlCommandIdentifier.AUTO_ANC_STRENGTH to 63)
        assertEquals(PendingChanges(), pending.settle(AirPodsReports(), after, flatEq))
    }

    @Test
    fun aDraggedToneVolumeStaysUntilItWasSent() {
        val pending = PendingChanges(toneVolume = 63.4f)
        val before = controls(ControlCommandIdentifier.CHIME_VOLUME to 20)
        assertEquals(pending, pending.settle(AirPodsReports(), before, flatEq))
        assertEquals(63.4f, page(controls = before, pending = pending).settings.toneVolume)
        val after = controls(ControlCommandIdentifier.CHIME_VOLUME to 63)
        assertEquals(PendingChanges(), pending.settle(AirPodsReports(), after, flatEq))
    }

    @Test
    fun holdModesStayWhileTheUserIsChoosing() {
        val first = PendingChanges(holdModes = setOf(ListeningMode.Adaptive))
        assertEquals(first, first.settle(AirPodsReports(), emptyMap(), flatEq))
        assertEquals(setOf(ListeningMode.Adaptive), page(pending = first).settings.holdModes)
        // Meanwhile a full selection came from somewhere else, such as the old page
        val known = controls(ControlCommandIdentifier.LISTENING_MODE_CONFIGS to 0x06)
        assertEquals(PendingChanges(), first.settle(AirPodsReports(), known, flatEq))

        val both = PendingChanges(holdModes = setOf(ListeningMode.Adaptive, ListeningMode.Transparency))
        assertEquals(both, both.settle(AirPodsReports(), known, flatEq))
        val sent = controls(ControlCommandIdentifier.LISTENING_MODE_CONFIGS to 0x0C)
        assertEquals(PendingChanges(), both.settle(AirPodsReports(), sent, flatEq))
    }

    @Test
    fun aDraggedBandStaysUntilItWasSent() {
        val dragged = EqualizerState(custom = true, low = 0.81f)
        val pending = PendingChanges(equalizer = dragged)
        val before = CustomEq(state = 2, low = 50, mid = 50, high = 50)
        assertEquals(pending, pending.settle(AirPodsReports(), emptyMap(), before))
        assertEquals(dragged, page(customEq = before, pending = pending).equalizer)
        assertEquals(PendingChanges(), pending.settle(AirPodsReports(), emptyMap(), before.copy(low = 81)))
    }

    @Test
    fun modesKeepTheirProtocolValues() {
        for (mode in ListeningMode.entries) assertEquals(mode, listeningModeOf(mode.controlValue.toByte()))
        assertNull(listeningModeOf(0))
        assertNull(listeningModeOf(null))
    }

    // Rows that lead to the old pages

    private fun oldPages(route: Page, model: AirPodsModel, hearingAid: Boolean = true) =
        oldPagesFor(route, AirPodsSpecs.getSpec(model).baseCapabilities, hearingAid).flatMap { it.pages }

    @Test
    fun rowsFitTheModel() {
        val pro3 = AirPodsModel.AIRPODS_PRO_3
        val max = AirPodsModel.AIRPODS_MAX_USBC
        assertEquals(listOf(OldPage.HearingAid), oldPages(SubRoute.HearingHealth, pro3))
        assertEquals(emptyList<OldPage>(), oldPages(SubRoute.HearingHealth, pro3, hearingAid = false))
        assertEquals(emptyList<OldPage>(), oldPages(SubRoute.HearingHealth, max))
        for (route in listOf(SubRoute.AudioAndRouting, SubRoute.AutomaticConnections, SubRoute.Microphone, SubRoute.HiResMicrophone)) {
            assertEquals(emptyList<OldPage>(), oldPages(route, pro3))
        }
        assertEquals(listOf(OldPage.Everything), oldPages(MainTab.AirPods, pro3))
        assertEquals(listOf(OldPage.HeadGestureTest), oldPages(SubRoute.ControlsAndGestures, pro3))
        assertEquals(emptyList<OldPage>(), oldPages(SubRoute.ControlsAndGestures, max))
    }

    @Test
    fun aPageThatIsNotConnectedHasOneOldPage() {
        val pages = SettingSpecs.all.filter { !it.demoOnly && !it.notReady }.mapNotNull { it.opens }
            .filter { route -> generateSequence<Page>(route) { it.parent }.last() == MainTab.AirPods }
        assertEquals(listOf(SubRoute.PrivacyAndSensors), pages.filter { it !in ConnectedPages })
        assertEquals(listOf(OldPage.HeartRate), oldPages(SubRoute.PrivacyAndSensors, AirPodsModel.AIRPODS_PRO_3))
    }

    @Test
    fun loudSoundReductionNeedsTheModel() {
        assertTrue(page(model = AirPodsModel.AIRPODS_PRO_2_USBC).info.supportsLoudSoundReduction)
        assertFalse(page(model = AirPodsModel.AIRPODS_4_ANC).info.supportsLoudSoundReduction)
    }

    @Test
    fun appPagesOfTheDemoLeadNowhere() {
        for (route in listOf(SubRoute.AppUiExperiments, SubRoute.AppAppearance, SubRoute.Search, SubRoute.Equalizer)) {
            assertEquals(emptyList<OldPage>(), oldPages(route, AirPodsModel.AIRPODS_PRO_3))
        }
        assertTrue(BaseCapability.HRM in AirPodsSpecs.getSpec(AirPodsModel.AIRPODS_PRO_3).baseCapabilities)
    }
}
