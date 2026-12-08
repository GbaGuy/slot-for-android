package fyi.slot.konkr

import android.accessibilityservice.AccessibilityService
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * RG Rotate: closing the lid locks it at once, shows the lock screen's clock
 * for a moment, then turns the screen off, whichever app is in front. Android
 * never times out a shut Rotate itself (the lid is a held key it counts as
 * activity). Reads keys only and consumes none. While it runs, slot.'s own
 * LidCover stands aside (see [running]).
 */
class LidSleepService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lidHeld = false
    /** The clock's look is over: from now on the screen stays off. */
    private var settled = false
    private var lastLock = 0L
    private var relocks = 0

    private val policy get() = getSystemService(DevicePolicyManager::class.java)
    private val power get() = getSystemService(PowerManager::class.java)

    override fun onServiceConnected() { running = true }
    override fun onDestroy() { running = false; handler.removeCallbacksAndMessages(null); super.onDestroy() }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!RgRotate.lidKey(event.keyCode, event)) return false
        if (event.action == KeyEvent.ACTION_UP) {
            lidHeld = false
            handler.removeCallbacksAndMessages(null)
            return false
        }
        if (!lidHeld) {
            lidHeld = true
            settled = false
            relocks = 0
            if (power?.isInteractive != true || !canLock()) return false
            SlotLog.i("SlotKonkr", "Rotate: lid shut; lock, clock, then off")
            lock()
            // The lock screen's clock, a moment, then off.
            handler.postDelayed(::showClock, WAKE_AFTER_MS)
            handler.postDelayed({ settled = true; lock() }, WAKE_AFTER_MS + CLOCK_MS)
            return false
        }
        // Some firmware wakes on the lid's repeats: off again, bounded, as LidCover does.
        val now = SystemClock.elapsedRealtime()
        if (settled && power?.isInteractive == true && relocks < MAX_RELOCKS
            && now - lastLock >= RELOCK_GAP_MS && canLock()) {
            relocks++
            SlotLog.i("SlotKonkr", "Rotate: woke shut; lock again ($relocks)")
            lock()
        }
        return false
    }

    private fun canLock(): Boolean =
        policy?.isAdminActive(ComponentName(this, SlotDeviceAdmin::class.java)) == true
            // LidCover found no lock screen: asleep, the lid's repeats would reach no window.
            && !getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE).getBoolean(NO_LOCK, false)

    private fun lock() {
        lastLock = SystemClock.elapsedRealtime()
        runCatching { policy?.lockNow() }.onFailure { SlotLog.w("SlotKonkr", "Rotate: lockNow refused", it) }
    }

    private fun showClock() {
        runCatching {
            @Suppress("DEPRECATION")
            power?.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "slot:lid-clock")?.acquire(CLOCK_MS)
        }.onFailure { SlotLog.w("SlotKonkr", "Rotate: could not show the clock", it) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        /** The service is on: it, not LidCover, puts the shut Rotate to sleep. */
        @Volatile var running = false
            private set
        private const val WAKE_AFTER_MS = 600L
        private const val CLOCK_MS = 5_000L
        private const val RELOCK_GAP_MS = 2_000L
        private const val MAX_RELOCKS = 4
        /** LidCover.NO_LOCK. */
        private const val NO_LOCK = "rotate_no_lock_screen"
    }
}
