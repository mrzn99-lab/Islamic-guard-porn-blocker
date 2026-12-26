package com.mrzn.blocker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Notifications disabled by user request.
 * All methods kept as no-ops so callers don't crash.
 */
object VerseNotifier {
    fun scheduleAll(context: Context) { /* disabled */ }
    fun showNow(context: Context) { /* disabled */ }
    fun notifyOnBlock(context: Context) { /* disabled */ }
}

class VerseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { /* disabled */ }
}
