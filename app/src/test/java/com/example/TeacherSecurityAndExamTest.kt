package apps.subhanh.com

import apps.subhanh.com.security.AllowedExamMode
import apps.subhanh.com.security.ExamConfiguration
import apps.subhanh.com.security.ExamProtectionMode
import apps.subhanh.com.security.PassThroughTestCipher
import apps.subhanh.com.security.PinVerificationResult
import apps.subhanh.com.security.TeacherPinManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeacherSecurityAndExamTest {

    private val pinManager = TeacherPinManager(PassThroughTestCipher())

    @Test
    fun `temporary teacher PIN strictly requires exactly 6 numeric digits`() {
        assertTrue(pinManager.isValidPinFormat("482915"))
        assertTrue(pinManager.isValidPinFormat("000000"))
        assertFalse(pinManager.isValidPinFormat(""))
        assertFalse(pinManager.isValidPinFormat("1234"))
        assertFalse(pinManager.isValidPinFormat("12345"))
        assertFalse(pinManager.isValidPinFormat("1234567"))
        assertFalse(pinManager.isValidPinFormat("12a456"))
    }

    @Test
    fun `temporary teacher PIN is salted PBKDF2 hashed and never stored in plaintext`() {
        val pin = "482915"
        val hash1 = pinManager.hashSecret(pin)
        val hash2 = pinManager.hashSecret(pin)

        assertFalse(hash1.wrappedHash.contains(pin))
        assertFalse(hash1.wrappedSalt.contains(pin))
        assertNotEquals(hash1.wrappedHash, hash2.wrappedHash)
        assertNotEquals(hash1.wrappedSalt, hash2.wrappedSalt)

        assertTrue(pinManager.verifySecret(pin, hash1))
        assertTrue(pinManager.verifySecret(pin, hash2))
        assertFalse(pinManager.verifySecret("482916", hash1))
    }

    @Test
    fun `rate limiting enforces progressive lockout on repeated wrong PIN attempts`() {
        val stored = pinManager.hashSecret("246810")
        var fails = 0
        var lockoutUntil = 0L
        val baseTime = 1_000_000L

        // First 4 failures -> INVALID_PIN with decreasing remaining count
        for (attempt in 1..4) {
            val (outcome, nextFails, nextLock) = pinManager.evaluatePinAttempt("000000", stored, fails, lockoutUntil, baseTime)
            assertEquals(PinVerificationResult.INVALID_PIN, outcome.result)
            assertEquals(5 - attempt, outcome.remainingAttemptsBeforeLockout)
            assertEquals(0L, nextLock)
            fails = nextFails
            lockoutUntil = nextLock
        }

        // 5th failure triggers 30s lockout
        val (lockOutcome, f5, l5) = pinManager.evaluatePinAttempt("000000", stored, fails, lockoutUntil, baseTime)
        assertEquals(PinVerificationResult.LOCKED_OUT, lockOutcome.result)
        assertEquals(30L, lockOutcome.lockoutRemainingSeconds)
        assertEquals(5, f5)
        assertEquals(baseTime + 30_000L, l5)

        // Even correct PIN is rejected while locked out
        val (duringLock, _, _) = pinManager.evaluatePinAttempt("246810", stored, f5, l5, baseTime + 10_000L)
        assertEquals(PinVerificationResult.LOCKED_OUT, duringLock.result)

        // After lockout expires, correct PIN succeeds and resets failure count
        val (afterLock, fReset, lReset) = pinManager.evaluatePinAttempt("246810", stored, f5, l5, baseTime + 31_000L)
        assertEquals(PinVerificationResult.SUCCESS, afterLock.result)
        assertEquals(0, fReset)
        assertEquals(0L, lReset)
    }

    @Test
    fun `one-time emergency recovery code verifies regardless of hyphens or lowercase`() {
        val code = pinManager.generateEmergencyRecoveryCode()
        assertEquals(14, code.length) // XXXX-XXXX-XXXX
        val hashed = pinManager.hashRecoveryCode(code)
        assertFalse(hashed.wrappedHash.contains(code))

        assertTrue(pinManager.verifyRecoveryCode(code, hashed))
        assertTrue(pinManager.verifyRecoveryCode(code.lowercase().replace("-", ""), hashed))
        assertFalse(pinManager.verifyRecoveryCode("AAAA-BBBB-CCCC", hashed))
    }

    @Test
    fun `exam configuration JSON round-trips cleanly and never contains secrets`() {
        val config = ExamConfiguration(
            allowedMode = AllowedExamMode.ADVANCED_ONLY,
            allowAmortization = true,
            allowCalculationSettings = false,
            durationMinutes = 90,
            protectionMode = ExamProtectionMode.SCHOOL_LOCK_TASK
        )
        val json = config.toNonSecretJson()
        assertFalse(json.contains("pin", ignoreCase = true))
        assertFalse(json.contains("hash", ignoreCase = true))
        assertFalse(json.contains("salt", ignoreCase = true))
        assertFalse(json.contains("recovery", ignoreCase = true))

        val parsed = ExamConfiguration.fromJson(json)
        assertNotNull(parsed)
        assertEquals(AllowedExamMode.ADVANCED_ONLY, parsed!!.allowedMode)
        assertFalse(parsed.allowBasicMode)
        assertTrue(parsed.allowAdvancedMode)
        assertTrue(parsed.allowAmortization)
        assertFalse(parsed.allowCalculationSettings)
        assertEquals(90, parsed.durationMinutes)
        assertEquals(ExamProtectionMode.SCHOOL_LOCK_TASK, parsed.protectionMode)
    }
}
