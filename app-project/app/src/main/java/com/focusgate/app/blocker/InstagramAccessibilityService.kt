package com.focusgate.app.blocker

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.focusgate.app.FocusGateApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Watches which app is in the foreground (via window-state-changed accessibility events,
 * which the system delivers the instant a new window takes focus — no polling involved) and
 * opens FocusGate's own challenge screen on top the moment Instagram is *opened* while the
 * gate is locked.
 *
 * Inside Instagram, plenty of windows that belong to other packages come and go: the keyboard
 * when typing a DM, the system bars when a story goes full screen, share sheets, permission
 * dialogs, Google Play services pop-ups. Those must not count as "leaving" Instagram, or the
 * challenge would pop up again mid-session. So the gate only re-locks when the user really
 * leaves: going to the home screen re-locks immediately; switching to another real app
 * re-locks only if they stay away longer than [RETURN_GRACE_MILLIS].
 *
 * Android gives no API to literally prevent another app's window from drawing, so Instagram
 * can be visible for a brief instant before the challenge screen covers it — see the README.
 */
class InstagramAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var lastRealForegroundPackage: String? = null
    private var leftInstagramAtMillis: Long? = null
    private var launcherPackages: Set<String> = emptySet()
    private var inputMethodPackages: Set<String> = emptySet()

    override fun onServiceConnected() {
        super.onServiceConnected()
        refreshSystemPackageSets()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (isTransientOverlay(packageName)) return
        if (packageName == lastRealForegroundPackage) return

        val previousPackage = lastRealForegroundPackage
        lastRealForegroundPackage = packageName

        when {
            packageName == INSTAGRAM_PACKAGE -> {
                val leftAt = leftInstagramAtMillis
                leftInstagramAtMillis = null
                if (leftAt != null && SystemClock.elapsedRealtime() - leftAt > RETURN_GRACE_MILLIS) {
                    UnlockManager.consumeUnlock()
                }
                handleInstagramForeground()
            }
            previousPackage == INSTAGRAM_PACKAGE && packageName != OWN_PACKAGE -> {
                if (packageName in launcherPackages) {
                    UnlockManager.consumeUnlock()
                    leftInstagramAtMillis = null
                } else {
                    leftInstagramAtMillis = SystemClock.elapsedRealtime()
                }
            }
            packageName in launcherPackages && leftInstagramAtMillis != null -> {
                // Instagram -> other app -> home: the session is clearly over.
                UnlockManager.consumeUnlock()
                leftInstagramAtMillis = null
            }
        }
    }

    /** Windows that float over the current app without the user actually switching apps. */
    private fun isTransientOverlay(packageName: String): Boolean {
        if (packageName in inputMethodPackages) return true
        if (packageName in TRANSIENT_SYSTEM_PACKAGES) return true
        val lower = packageName.lowercase()
        return "inputmethod" in lower || "keyboard" in lower
    }

    private fun refreshSystemPackageSets() {
        launcherPackages = runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.queryIntentActivities(homeIntent, 0)
                .map { it.activityInfo.packageName }
                .toSet()
        }.getOrDefault(emptySet())

        inputMethodPackages = runCatching {
            val imm = getSystemService(InputMethodManager::class.java)
            imm.enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun handleInstagramForeground() {
        if (UnlockManager.isUnlocked()) return

        serviceScope.launch {
            val app = applicationContext as? FocusGateApplication ?: return@launch
            val settings = app.container.settingsDataStore.settingsFlow.first()
            if (!settings.blockingEnabled) return@launch

            val intent = Intent(this@InstagramAccessibilityService, BlockOverlayActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            runCatching { startActivity(intent) }
                .onFailure { Log.w(TAG, "Could not launch BlockOverlayActivity", it) }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        serviceScope.cancel()
        lastRealForegroundPackage = null
        leftInstagramAtMillis = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusGateA11y"
        const val INSTAGRAM_PACKAGE = "com.instagram.android"
        const val OWN_PACKAGE = "com.focusgate.app"

        /** Switching briefly to another app (e.g. to copy a link) and coming back within this
         *  window doesn't cost a new challenge; staying away longer does. */
        private const val RETURN_GRACE_MILLIS = 60_000L

        private val TRANSIENT_SYSTEM_PACKAGES = setOf(
            "com.android.systemui",
            "android",
            "com.android.intentresolver",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.google.android.gms",
            "com.android.vending",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller"
        )
    }
}
