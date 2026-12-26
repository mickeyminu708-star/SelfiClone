package com.selficlone.app.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.widget.Toast
import androidx.core.content.ContextCompat

object SmsHelper {

    fun sendSms(context: Context, phone: String, message: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(context, "SMS permission nahi hai", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val sms = SmsManager.getDefault()
            val parts = sms.divideMessage(message)
            if (parts.size == 1) {
                sms.sendTextMessage(phone, null, message, null, null)
            } else {
                sms.sendMultipartTextMessage(phone, null, parts, null, null)
            }
            Toast.makeText(context, "SMS bhej diya", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "SMS fail: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
