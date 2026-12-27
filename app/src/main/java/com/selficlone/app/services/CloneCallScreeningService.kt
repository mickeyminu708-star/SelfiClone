package com.selficlone.app.services

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import androidx.annotation.RequiresApi
import com.selficlone.app.utils.CloneBrain
import com.selficlone.app.utils.Prefs
import com.selficlone.app.utils.SmsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@RequiresApi(Build.VERSION_CODES.N)
class CloneCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val number = callDetails.handle?.schemeSpecificPart ?: "Unknown"
        val auto = Prefs.isAutoReplyEnabled(applicationContext)
        val driving = Prefs.isDrivingMode(applicationContext)

        if (!auto && !driving) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }

        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSilenceCall(true)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        respondToCall(callDetails, response)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                Prefs.loadIntoBrain(applicationContext)
                val situation = if (driving)
                    CloneBrain.Situation.DRIVING_CALL
                else
                    CloneBrain.Situation.BUSY_CALL

                val reply = CloneBrain.generateReply(
                    situation = situation,
                    userOrCallerText = "Incoming call from $number",
                    callerInfo = number
                )
                if (number != "Unknown" && number.any { it.isDigit() }) {
                    SmsHelper.sendSms(applicationContext, number, reply)
                }
                Prefs.addReplyLog(applicationContext, number, reply)
                Log.d("CloneScreen", "Replied to $number: $reply")
            } catch (e: Exception) {
                Log.e("CloneScreen", "Reply failed", e)
            }
        }
    }
}
