package me.kavishdevar.librepods.presentation.main

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.util.Log
import java.util.WeakHashMap

/**
 * Turns Android's back preview on or off for the whole app. Android only reads this when it opens a window, so it has
 * to be set before the first one, and windows that are already open have to be made again. The hiddenapi library, which
 * the app loads first, makes the call possible.
 */
internal object PredictiveBack {
    /** Has to run before the first activity opens. The old design always has it. */
    fun applySaved(context: Context) {
        val on = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).getBoolean("predictive_back", true)
        if (!on && context.lpPreferences.newDesign) set(context, false)
    }

    private fun set(context: Context, on: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        try {
            ApplicationInfo::class.java
                .getDeclaredMethod("setEnableOnBackInvokedCallback", Boolean::class.javaPrimitiveType)
                .apply { isAccessible = true }
                .invoke(context.applicationInfo, on)
        } catch (e: Exception) {
            Log.w("PredictiveBack", "Couldn't turn it ${if (on) "on" else "off"}", e)
        }
    }

    /** Activities opened with the other setting. Each is made again once it's in front. */
    private var generation = 0
    private val made = WeakHashMap<Activity, Int>()

    fun onCreated(activity: Activity) {
        made[activity] = generation
    }

    fun change(context: Context, on: Boolean, front: Activity?) {
        set(context, on)
        generation++
        front?.let(::onResumed)
    }

    fun onResumed(activity: Activity) {
        val madeIn = made.put(activity, generation)
        if (madeIn != null && madeIn != generation) activity.recreate()
    }
}
