package dev.oenderg.librepods.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.os.Build
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Runtime Predictive Back Gesture toggle (same HiddenApiBypass + ApplicationInfo reflection
 * pattern as LuckyTool). Must run in Application.onCreate() before any Activity.attach()
 * creates its Window; toggling live recreates the current Activity (and flags MainActivity
 * to recreate on resume) so every Window re-reads the updated flag.
 */
internal object PredictiveBackUtils {
    private const val TAG = "PredBack"
    private const val KEY_PREDICTIVE_BACK = "predictive_back"

    @Volatile
    var mainNeedsRecreate: Boolean = false

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    fun applyFromPrefs(context: Context) {
        if (!isSupported()) return
        val enabled = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PREDICTIVE_BACK, true)
        apply(context, enabled)
    }

    fun apply(context: Context, enable: Boolean): Result<Unit> {
        if (!isSupported()) return Result.failure(IllegalStateException("SDK ${Build.VERSION.SDK_INT} unsupported"))
        return runCatching {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/content/pm/ApplicationInfo;")
            val method = ApplicationInfo::class.java.getDeclaredMethod(
                "setEnableOnBackInvokedCallback",
                Boolean::class.javaPrimitiveType,
            )
            method.isAccessible = true
            method.invoke(context.applicationInfo, enable)
            Log.d(TAG, "setEnableOnBackInvokedCallback($enable) OK")
            Unit
        }.onFailure { err ->
            Log.e(TAG, "setEnableOnBackInvokedCallback($enable) FAILED", err)
        }
    }

    fun applyImmediately(context: Context, enable: Boolean) {
        if (!isSupported()) return
        apply(context, enable)
        val act = context.findActivity()
        if (act is SubPageActivity) {
            mainNeedsRecreate = true
        }
        act?.recreate()
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
