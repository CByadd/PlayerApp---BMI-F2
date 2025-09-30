package com.example.playerapp.f2.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.playerapp.f2.MainActivity

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Intent.ACTION_BOOT_COMPLETED == intent.action) {
            val i = Intent(context, MainActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) // must be set when starting Activity outside Activity context
            context.startActivity(i)
        }
    }
}
