package uz.himoyachi.guard

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import uz.himoyachi.core.CallAction
import uz.himoyachi.intel

/**
 * Notanish raqamlardan kelgan qoʻngʻiroqlarni tekshiradi.
 *
 * Android bu xizmatga saqlangan kontaktlardan kelgan qoʻngʻiroqlarni umuman bermaydi:
 * Himoyachi telefon kitobingizni koʻrmaydi. Raqamlar saqlanmaydi va hech qayerga yuborilmaydi.
 */
class CallGuardService : CallScreeningService() {

    override fun onScreenCall(details: Call.Details) {
        val incoming = Build.VERSION.SDK_INT < 29 || details.callDirection == Call.Details.DIRECTION_INCOMING
        if (!incoming) {
            respondToCall(details, CallResponse.Builder().build())
            return
        }

        val raw = details.handle?.schemeSpecificPart
        val spoofed = Build.VERSION.SDK_INT >= 30 &&
            details.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED
        val verdict = intel.callRules.evaluate(raw, spoofed)
        val block = verdict.action == CallAction.BLOCK

        respondToCall(
            details,
            CallResponse.Builder()
                .setDisallowCall(block)
                .setRejectCall(block)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build(),
        )

        CallContext.recordUnknownCall(this)
        if (verdict.action != CallAction.ALLOW) Alerts.callWarning(this, verdict)
    }
}
