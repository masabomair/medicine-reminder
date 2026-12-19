package com.masabomair.medicinereminder

import android.app.Application
import com.masabomair.medicinereminder.alarm.Notifier

class MedApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
    }
}
