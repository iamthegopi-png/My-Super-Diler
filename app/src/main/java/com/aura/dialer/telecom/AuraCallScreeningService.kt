package com.aura.dialer.telecom

import android.telecom.Call
import android.telecom.CallScreeningService
import com.aura.dialer.data.AuraPreferences
import com.aura.dialer.data.DialerRepository

class AuraCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        AuraPreferences.init(applicationContext)
        val number = callDetails.handle?.schemeSpecificPart.orEmpty()
        val blocked = AuraPreferences.isBlocked(applicationContext, number)
        val screenUnknown = AuraPreferences.settings.value.screenUnknownCallers
        val (knownName, _) = DialerRepository.lookupCallerSync(applicationContext, number)

        val response = when {
            blocked -> CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(true)
                .build()

            screenUnknown && knownName == null -> CallResponse.Builder()
                .setSilenceCall(true)
                .setDisallowCall(false)
                .build()

            else -> CallResponse.Builder().build()
        }
        respondToCall(callDetails, response)
    }
}
