package dev.muzhaffar.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Menyalakan dan melepas penonaktifan panel lewat adb: am broadcast -a ...UJI_KUASA --ez on true */
class KuasaUjiReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val on = intent.getBooleanExtra("on", false)
        Kuasa.apply(context, panelFlags(panelOn = on, notifOn = on, locked = false))
        resultData = Kuasa.state(context).name
    }
}
