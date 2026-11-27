package heading.ai.ztra.automation.safety

import heading.ai.ztra.security.DiagnosticRedactor
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Clean-room PII & Credential Firewall for HEADING AI screen perception, tool arguments,
 * task memory, and diagnostics.
 *
 * - Masks password fields (`isPassword == true`) unconditionally.
 * - Redacts Luhn-verified payment card numbers, US SSNs, inline CVV/PIN/password secrets, and API keys.
 * - Tracks recently observed OTP codes on screen and blocks outbound input/transmission.
 */
object PiiRedactor {

    const val REDACTED_PASSWORD = "[REDACTED_PASSWORD]"
    const val REDACTED_CARD = "[REDACTED_CARD]"
    const val REDACTED_SSN = "[REDACTED_SSN]"
    const val REDACTED_OTP = "[REDACTED_OTP]"
    const val REDACTED_SECRET = "[REDACTED_SECRET]"

    private val ssnRegex = Regex("""\b\d{3}-\d{2}-\d{4}\b""")
    private val cardCandidateRegex = Regex("""\b(?:\d[ -]*?){13,19}\b""")
    private val inlineSecretRegex = Regex(
        """(?i)\b(password|passcode|pin|upi\s*pin|cvv|cvc|secret)\s*(?:is|:|=)\s*([^\s,;]+)""",
        RegexOption.IGNORE_CASE
    )
    private val otpContextRegex = Regex(
        """(?i)(?:otp|one[- ]?time\s*(?:password|passcode|code)|verification\s*code|security\s*code|2fa|auth(?:entication)?\s*code)[^0-9]{0,28}(\d{4,8})\b""",
        RegexOption.IGNORE_CASE
    )

    fun maskPasswordNodeText(isPassword: Boolean, rawText: String): String {
        if (isPassword && rawText.isNotEmpty()) return REDACTED_PASSWORD
        return rawText
    }

    fun redact(raw: String, maskObservedOtps: Boolean = true): String {
        if (raw.isBlank()) return raw
        var out = ssnRegex.replace(raw, REDACTED_SSN)
        out = inlineSecretRegex.replace(out) { mr ->
            "${mr.groupValues[1]}=$REDACTED_SECRET"
        }
        out = cardCandidateRegex.replace(out) { mr ->
            val digitsOnly = mr.value.filter { it.isDigit() }
            if (digitsOnly.length in 13..19 && passesLuhnCheck(digitsOnly)) {
                REDACTED_CARD
            } else {
                mr.value
            }
        }
        if (maskObservedOtps) {
            out = otpContextRegex.replace(out) { mr ->
                val code = mr.groupValues[1]
                mr.value.replace(code, REDACTED_OTP)
            }
        }
        return DiagnosticRedactor.redact(out)
    }

    fun containsSensitiveData(text: String): Boolean {
        if (text.isBlank()) return false
        if (ssnRegex.containsMatchIn(text)) return true
        if (inlineSecretRegex.containsMatchIn(text)) return true
        val hasCard = cardCandidateRegex.findAll(text).any { mr ->
            val digits = mr.value.filter { it.isDigit() }
            digits.length in 13..19 && passesLuhnCheck(digits)
        }
        if (hasCard) return true
        return OtpTracker.containsObservedOtp(text)
    }

    fun passesLuhnCheck(digits: String): Boolean {
        if (digits.length < 13 || digits.length > 19 || digits.any { !it.isDigit() }) return false
        var sum = 0
        var doubleNext = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (doubleNext) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            doubleNext = !doubleNext
        }
        return sum % 10 == 0
    }
}

/**
 * Tracks verification OTP codes recently observed in Accessibility / Notification / SMS text
 * so automation tools are blocked from typing or forwarding them externally.
 */
object OtpTracker {

    private const val OTP_TTL_MS = 5 * 60 * 1000L
    private val observedCodes = ConcurrentHashMap<String, Long>()
    private val otpHintRegex = Regex(
        """(?i)(?:otp|one[- ]?time|verification\s*code|security\s*code|passcode|2fa|login\s*code)[^0-9]{0,32}(\d{4,8})\b"""
    )

    fun observeScreenText(text: String, nowMs: Long = System.currentTimeMillis()): List<String> {
        purgeExpired(nowMs)
        if (text.isBlank()) return emptyList()
        val captured = mutableListOf<String>()
        otpHintRegex.findAll(text).forEach { match ->
            val code = match.groupValues[1].trim()
            if (code.length in 4..8) {
                observedCodes[code] = nowMs + OTP_TTL_MS
                captured.add(code)
            }
        }
        return captured
    }

    fun registerObservedOtp(code: String, nowMs: Long = System.currentTimeMillis()) {
        val clean = code.trim()
        if (clean.length in 4..8 && clean.all { it.isDigit() }) {
            observedCodes[clean] = nowMs + OTP_TTL_MS
        }
    }

    fun containsObservedOtp(payload: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        purgeExpired(nowMs)
        if (payload.isBlank() || observedCodes.isEmpty()) return false
        val normalized = payload.lowercase(Locale.ROOT)
        return observedCodes.keys.any { code ->
            normalized.contains(code)
        }
    }

    fun purgeExpired(nowMs: Long = System.currentTimeMillis()) {
        val it = observedCodes.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (e.value <= nowMs) {
                it.remove()
            }
        }
    }

    fun clearAll() {
        observedCodes.clear()
    }
}
