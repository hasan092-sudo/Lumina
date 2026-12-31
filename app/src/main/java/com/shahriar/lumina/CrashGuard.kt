package com.shahriar.lumina

import android.content.Context

/**
 * Crash breadcrumb + safe mode (v2.5.4).
 *
 * Shahriar: first launch OK, second launch cannot enter the app at all.
 * Whatever poisoned state a previous run left (corrupt picture/mask,
 * sticky foreground service crash-looping the process, wallpaper engine
 * dying on saved media), the next launch must still open.
 *
 * - An uncaught-exception handler writes a breadcrumb synchronously
 *   (commit, not apply) before delegating to the system handler.
 * - MainActivity marks "launch started"; the shell marks "launch OK"
 *   once the first screen is up. A launch that never reached OK
 *   (crash / kill during startup) also counts as crashed.
 * - If either breadcrumb is present, the next launch starts SAFE:
 *   default settings in memory, no saved custom picture/mask loaded,
 *   trigger service stopped, breadcrumbs consumed. Files are kept —
 *   picking a picture again overwrites them; nothing is deleted.
 * - The wallpaper engine checks (without consuming) the breadcrumb and
 *   renders built-in art instead of saved media, breaking engine
 *   crash loops in the same process.
 */
object CrashGuard {
    private const val PREFS = "lumina_crash_guard"
    private const val KEY_CRASHED = "crashed"
    private const val KEY_LAUNCHING = "launching"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Install once from Application.onCreate. Never throws. */
    fun install(context: Context) {
        runCatching {
            val app = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching {
                    prefs(app).edit().putBoolean(KEY_CRASHED, true).commit()
                }
                if (previous != null) previous.uncaughtException(thread, error)
                else {
                    android.os.Process.killProcess(android.os.Process.myPid())
                    kotlin.system.exitProcess(10)
                }
            }
        }
    }

    /** True if the previous run crashed or died during launch. */
    fun previousRunCrashed(context: Context): Boolean = runCatching {
        val p = prefs(context)
        p.getBoolean(KEY_CRASHED, false) || p.getBoolean(KEY_LAUNCHING, false)
    }.getOrDefault(false)

    /** Consume breadcrumbs at app launch; returns safe-mode decision. */
    fun consumeAtLaunch(context: Context): Boolean {
        val safe = previousRunCrashed(context)
        runCatching {
            prefs(context).edit()
                .putBoolean(KEY_CRASHED, false)
                .putBoolean(KEY_LAUNCHING, true)
                .commit()
        }
        return safe
    }

    /** First screen is up: this launch is healthy. Synchronous commit:
     *  recents-kill right after opening must not leave a stale
     *  "launching" breadcrumb that forces safe mode next time. */
    fun markLaunchOk(context: Context) {
        runCatching {
            prefs(context).edit().putBoolean(KEY_LAUNCHING, false).commit()
        }
    }

    /** Test/manual reset. */
    fun clear(context: Context) {
        runCatching { prefs(context).edit().clear().commit() }
    }
}
