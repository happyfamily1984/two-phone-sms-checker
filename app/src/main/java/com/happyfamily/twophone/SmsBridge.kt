package com.happyfamily.twophone

/**
 * Android 15부터 인증번호 같은 민감한 알림은 알림 접근 앱에 내용이 가려져 전달된다
 * ("민감한 알림 콘텐츠 숨김"). 개인용 버전은 문자를 직접 받아(SMS_RECEIVED) 가려진 알림과 짝지어
 * 원래 내용으로 채워 보낸다.
 *
 * 문자 수신 방송과 알림 중 어느 쪽이 먼저 올지 모르므로 양쪽을 잠깐 줄 세워 두고,
 * 시간이 가장 가까운 것끼리 짝짓는다. 화면·안드로이드에 의존하지 않아 단위 테스트할 수 있다.
 */
class SmsBridge(private val windowMs: Long = 20_000L) {
    data class Sms(val from: String, val body: String, val at: Long)
    data class Pending(val msg: Msg, val at: Long)

    private val sms = ArrayList<Sms>()
    private val redacted = ArrayList<Pending>()

    private fun purge(now: Long) {
        sms.removeAll { now - it.at > windowMs }
        redacted.removeAll { now - it.at > windowMs }
    }

    /** 문자가 왔다. 기다리던 가려진 알림이 있으면 채워 넣은 알림을 돌려준다. */
    @Synchronized
    fun onSms(s: Sms, now: Long): Msg? {
        purge(now)
        val p = redacted.minByOrNull { kotlin.math.abs(it.at - s.at) }
        if (p != null) {
            redacted.remove(p)
            return fill(p.msg, s)
        }
        sms.add(s)
        return null
    }

    /** 가려진 알림이 왔다. 짝이 될 문자가 이미 있으면 채워 넣은 알림을, 없으면 null(대기). */
    @Synchronized
    fun onRedacted(m: Msg, at: Long, now: Long): Msg? {
        purge(now)
        val s = sms.minByOrNull { kotlin.math.abs(it.at - at) }
        if (s != null) {
            sms.remove(s)
            return fill(m, s)
        }
        redacted.add(Pending(m, at))
        return null
    }

    /** 내용이 그대로 보이는 문자 알림이 왔다. 같은 내용의 문자는 짝짓기 대상에서 뺀다. */
    @Synchronized
    fun onVisible(text: String) {
        val t = squash(text)
        if (t.isEmpty()) return
        sms.removeAll { val b = squash(it.body); b.isNotEmpty() && (t.contains(b) || b.contains(t)) }
    }

    /** 끝내 짝을 못 찾은 가려진 알림이면 꺼내서 true (그대로라도 보내기 위해). */
    @Synchronized
    fun takeUnmatched(id: String): Boolean = redacted.removeAll { it.msg.id == id }

    private fun fill(m: Msg, s: Sms) = m.copy(title = s.from.take(100), text = s.body.take(700))

    companion object {
        private fun squash(s: String) = s.filterNot { it.isWhitespace() }

        /** 시스템이 내용을 가린 알림인지 (언어별 문구) */
        fun isRedacted(text: String): Boolean {
            val t = text.trim()
            return (t.contains("민감한") && t.contains("숨김")) ||
                t.equals("Sensitive notification content hidden", ignoreCase = true) ||
                (t.contains("Sensitive", ignoreCase = true) && t.contains("hidden", ignoreCase = true) && t.length < 60)
        }
    }
}
