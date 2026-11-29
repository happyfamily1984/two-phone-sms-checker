package com.happyfamily.twophone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.PhoneNumberUtils

/**
 * 개인용 버전에서만 등록된다 (src/personal/AndroidManifest.xml).
 * 문자를 직접 받아, 시스템이 내용을 가린 문자 알림("민감한 알림 콘텐츠 숨김")을 원문으로 채운다.
 * 가려지지 않은 일반 문자는 알림으로 이미 전달되므로 여기서 따로 보내지 않는다.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val prefs = Prefs(context)
        prefs.bump("diagSms")
        ForwardListenerService.onStatusChange?.invoke()
        if (!ForwardListenerService.smsReadActive(context)) return
        if (prefs.role != ROLE_SENDER || !prefs.paired || !prefs.forwardEnabled) return
        val parts = try { Telephony.Sms.Intents.getMessagesFromIntent(intent) } catch (e: Exception) { null }
        if (parts.isNullOrEmpty()) return
        val raw = parts[0].displayOriginatingAddress ?: parts[0].originatingAddress ?: ""
        val from = PhoneNumberUtils.formatNumber(raw, "KR") ?: raw
        val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
        val now = System.currentTimeMillis()
        val filled = ForwardListenerService.bridge.onSms(SmsBridge.Sms(from, body, now), now) ?: return
        prefs.bump("diagFilled")
        ForwardListenerService.send(context, filled)
    }
}
