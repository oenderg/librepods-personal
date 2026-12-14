package me.kavishdevar.librepods.services

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log

/**
 * Experimental: sends app-call audio (USAGE_VOICE_COMMUNICATION) to the AirPods' A2DP link.
 *
 * During a call (MODE_IN_COMMUNICATION counts as "in call") the default audio policy engine removes every A2DP
 * device from the phone strategy, and a preferred device for that strategy can't override it. Dynamic policy
 * mixes are matched before the engine, so a RENDER mix for the voice-communication usage, targeted at the A2DP
 * device, still reaches the AirPods. Needs MODIFY_AUDIO_ROUTING only (the mix isn't flagged as call redirection).
 * It only works while the call link (SCO) stays closed; otherwise A2DP is suspended.
 */
class VoipA2dpRoute(context: Context) {
    private companion object {
        const val TAG = "HiResMic"
        const val RULE_MATCH_ATTRIBUTE_USAGE = 0x1
        const val ROUTE_FLAG_RENDER = 0x1
    }

    private val ctx = context
    private val am = context.getSystemService(AudioManager::class.java)
    private var policy: Any? = null

    val active get() = policy != null

    @Synchronized
    fun start(): Boolean {
        if (policy != null) return true
        val a2dp = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        if (a2dp == null) {
            Log.w(TAG, "VoIP route: no A2DP output, can't route call audio to the AirPods")
            return false
        }
        return try {
            val ruleCls = Class.forName("android.media.audiopolicy.AudioMixingRule")
            val ruleBuilderCls = Class.forName("android.media.audiopolicy.AudioMixingRule\$Builder")
            val mixCls = Class.forName("android.media.audiopolicy.AudioMix")
            val mixBuilderCls = Class.forName("android.media.audiopolicy.AudioMix\$Builder")
            val policyCls = Class.forName("android.media.audiopolicy.AudioPolicy")
            val policyBuilderCls = Class.forName("android.media.audiopolicy.AudioPolicy\$Builder")

            val rb = ruleBuilderCls.getConstructor().newInstance()
            val addMixRule = ruleBuilderCls.getMethod("addMixRule", Int::class.javaPrimitiveType, Any::class.java)
            for (usage in intArrayOf(AudioAttributes.USAGE_VOICE_COMMUNICATION, AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING)) {
                addMixRule.invoke(rb, RULE_MATCH_ATTRIBUTE_USAGE, AudioAttributes.Builder().setUsage(usage).build())
            }
            val rule = ruleBuilderCls.getMethod("build").invoke(rb)
            val mb = mixBuilderCls.getConstructor(ruleCls).newInstance(rule)
            mixBuilderCls.getMethod("setRouteFlags", Int::class.javaPrimitiveType).invoke(mb, ROUTE_FLAG_RENDER)
            mixBuilderCls.getMethod("setDevice", AudioDeviceInfo::class.java).invoke(mb, a2dp)
            val mix = mixBuilderCls.getMethod("build").invoke(mb)
            val pb = policyBuilderCls.getConstructor(Context::class.java).newInstance(ctx)
            policyBuilderCls.getMethod("addMix", mixCls).invoke(pb, mix)
            val p = policyBuilderCls.getMethod("build").invoke(pb)
            val res = AudioManager::class.java.getMethod("registerAudioPolicy", policyCls).invoke(am, p) as Int
            if (res != 0) {
                Log.e(TAG, "VoIP route: registerAudioPolicy failed: $res")
                false
            } else {
                policy = p
                Log.i(TAG, "VoIP route: call audio now goes to the AirPods over A2DP (${a2dp.productName})")
                true
            }
        } catch (t: Throwable) {
            Log.e(TAG, "VoIP route: failed", t)
            false
        }
    }

    @Synchronized
    fun stop() {
        val p = policy ?: return
        runCatching {
            AudioManager::class.java.getMethod("unregisterAudioPolicy", Class.forName("android.media.audiopolicy.AudioPolicy"))
                .invoke(am, p)
        }.onFailure { Log.e(TAG, "VoIP route: unregister failed", it) }
        policy = null
        Log.i(TAG, "VoIP route: removed")
    }
}
