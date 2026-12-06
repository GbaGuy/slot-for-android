package fyi.slot.konkr

import android.accessibilityservice.AccessibilityService
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * RG Rotate: sleeps the shut Rotate while another app (PokeDaisy, Azahar...)
 * is in front. slot.'s own LidCover only hears the lid while slot. has the
 * keys, and Android never times out a shut Rotate (the lid is a held key it
 * counts as activity). Reads keys only, consumes none: slot. in front keeps
 * its own cover.
 */
class LidSleepService : AccessibilityService() {
    private var lidHeld = false
    private var lastLock = 0L
    private var locks = 0

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!RgRotate.lidKey(event.keyCode, event)) return false
        if (event.action == KeyEvent.ACTION_UP) {
            lidHeld = false
            locks = 0
            return false
        }
        lidHeld = true
        if (MainActivity.inFront) return false
        val now = SystemClock.elapsedRealtime()
        // Some firmware wakes on the lid's repeats: lock again, bounded, as LidCover does.
        if (now - lastLock < LOCK_GAP_MS || locks >= MAX_LOCKS) return false
        if (getSystemService(PowerManager::class.java)?.isInteractive != true) return false
        val policy = getSystemService(DevicePolicyManager::class.java) ?: return false
        if (!policy.isAdminActive(ComponentName(this, SlotDeviceAdmin::class.java))) return false
        // LidCover found no lock screen: asleep, the lid's repeats would reach no window.
        if (getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE).getBoolean(NO_LOCK, false)) return false
        lastLock = now
        locks++
        SlotLog.i("SlotKonkr", "Rotate: lid shut over another app; lockNow ($locks)")
        runCatching { policy.lockNow() }.onFailure { SlotLog.w("SlotKonkr", "Rotate: lockNow refused", it) }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    private companion object {
        const val LOCK_GAP_MS = 2_000L
        const val MAX_LOCKS = 4
        /** LidCover.NO_LOCK. */
        const val NO_LOCK = "rotate_no_lock_screen"
    }
}
