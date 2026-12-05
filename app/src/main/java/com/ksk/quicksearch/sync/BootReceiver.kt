package com.ksk.quicksearch.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 재부팅 후 주기 동기화를 다시 예약합니다. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            SyncScheduler.schedulePeriodic(context)
        }
    }
}
