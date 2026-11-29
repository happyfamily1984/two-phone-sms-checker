package com.happyfamily.twophone

import org.junit.Assert.*
import org.junit.Test

class SmsBridgeTest {
    private fun msg(id: String) = Msg(id, "메시지", "com.samsung.android.messaging", "메시지", "민감한 알림 콘텐츠 숨김", 0, "폰", "d1")

    @Test fun detectsRedaction() {
        assertTrue(SmsBridge.isRedacted("민감한 알림 콘텐츠 숨김"))
        assertTrue(SmsBridge.isRedacted("Sensitive notification content hidden"))
        assertFalse(SmsBridge.isRedacted("[Web발신] 인증번호 123456"))
        assertFalse(SmsBridge.isRedacted("민감한 얘기는 나중에"))
    }

    @Test fun smsFirstThenNotification() {
        val b = SmsBridge()
        assertNull(b.onSms(SmsBridge.Sms("1588-0000", "인증번호 [123456]", 1000), 1000))
        val out = b.onRedacted(msg("a"), 1500, 1500)!!
        assertEquals("1588-0000", out.title)
        assertEquals("인증번호 [123456]", out.text)
        assertEquals("a", out.id)
    }

    @Test fun notificationFirstThenSms() {
        val b = SmsBridge()
        assertNull(b.onRedacted(msg("a"), 1000, 1000))
        val out = b.onSms(SmsBridge.Sms("010-1111-2222", "코드 9999", 1200), 1200)!!
        assertEquals("코드 9999", out.text)
        assertFalse(b.takeUnmatched("a"))
    }

    @Test fun visibleSmsIsNotUsedForRedactedOne() {
        val b = SmsBridge()
        // 일반 문자: 알림이 그대로 보였으므로 짝짓기 후보에서 빠져야 한다
        b.onSms(SmsBridge.Sms("A", "저녁 먹자", 1000), 1000)
        b.onVisible("저녁 먹자")
        // 인증번호 문자
        b.onSms(SmsBridge.Sms("B", "인증번호 111", 3000), 3000)
        val out = b.onRedacted(msg("x"), 3100, 3100)!!
        assertEquals("B", out.title)
    }

    @Test fun picksClosestInTime() {
        val b = SmsBridge()
        b.onSms(SmsBridge.Sms("A", "첫 번째", 1000), 1000)
        b.onSms(SmsBridge.Sms("B", "두 번째", 9000), 9000)
        assertEquals("B", b.onRedacted(msg("x"), 9100, 9100)!!.title)
    }

    @Test fun oldEntriesExpireAndUnmatchedIsReleased() {
        val b = SmsBridge(windowMs = 5000)
        b.onSms(SmsBridge.Sms("A", "옛날 문자", 0), 0)
        assertNull(b.onRedacted(msg("x"), 10_000, 10_000))
        assertTrue(b.takeUnmatched("x"))
        assertFalse(b.takeUnmatched("x"))
    }
}
