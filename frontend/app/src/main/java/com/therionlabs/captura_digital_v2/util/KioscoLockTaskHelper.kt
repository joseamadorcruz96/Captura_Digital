package com.therionlabs.captura_digital_v2.util

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper

/**
 * Wrapper seguro sobre Android Screen Pinning ([Activity.startLockTask] / [Activity.stopLockTask]).
 * Protege contra excepciones en emuladores o dispositivos donde el usuario rechaza fijar la app.
 */
object KioscoLockTaskHelper {

    fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    fun isInLockTaskMode(context: Context): Boolean {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return false
            am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        }.getOrDefault(false)
    }

    /**
     * Solicita fijar la pantalla actual. Retorna `true` si la solicitud fue enviada sin error.
     */
    fun startLockTaskSafely(context: Context): Boolean {
        val activity = findActivity(context) ?: return false
        return runCatching {
            activity.startLockTask()
            true
        }.getOrDefault(false)
    }

    /**
     * Detiene Screen Pinning de forma segura solo si el dispositivo está en modo LockTask.
     */
    fun stopLockTaskSafely(context: Context): Boolean {
        val activity = findActivity(context) ?: return false
        return runCatching {
            if (isInLockTaskMode(context)) {
                activity.stopLockTask()
            }
            true
        }.getOrDefault(false)
    }
}
