package com.apexstudio.app.data.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthErrorMessagesTest {

    @Test
    fun operationNotAllowed_saysSetupPending_notFakeSuccess() {
        val message = AuthErrorMessages.messageForCode(
            "ERROR_OPERATION_NOT_ALLOWED", "Facebook"
        )
        assertTrue(message.contains("Facebook"))
        assertTrue(message.contains("still being set up"))
    }

    @Test
    fun emailAlreadyInUse_pointsToSignIn() {
        val message = AuthErrorMessages.messageForCode(
            "ERROR_EMAIL_ALREADY_IN_USE", "Email"
        )
        assertTrue(message.contains("already has"))
        assertTrue(message.contains("Sign in"))
    }

    @Test
    fun facebookConfig_emptyOrWrongScheme_notReady() {
        // The shipped placeholder config must never start the SDK.
        assertFalse(AuthValidation.facebookConfigReady("", "", "fb"))
        assertFalse(AuthValidation.facebookConfigReady(null, null, null))
        assertFalse(
            AuthValidation.facebookConfigReady(
                "1234567890", "token", "apexstudio-fb-login-pending"
            )
        )
        assertFalse(
            AuthValidation.facebookConfigReady("1234567890", "", "fb1234567890")
        )
        assertTrue(
            AuthValidation.facebookConfigReady(
                "1234567890", "token", "fb1234567890"
            )
        )
    }

    @Test
    fun emailValidation_failsVisiblyBeforeNetwork() {
        assertTrue(
            AuthValidation.emailPasswordError("", "secret1", true) != null
        )
        assertTrue(
            AuthValidation.emailPasswordError("not-an-email", "secret1", true)
                != null
        )
        assertTrue(
            AuthValidation.emailPasswordError("a@b.com", "123", true) != null
        )
        assertNull(
            AuthValidation.emailPasswordError("a@b.com", "secret1", true)
        )
        assertNull(AuthValidation.emailError("a@b.com"))
    }

    @Test
    fun wrongPasswordAndUnknownCode_havePlainMessages() {
        assertTrue(
            AuthErrorMessages.messageForCode("ERROR_WRONG_PASSWORD", "Email")
                .contains("wrong")
        )
        assertTrue(
            AuthErrorMessages.messageForCode(null, "Google")
                .contains("Google sign-in failed")
        )
    }
}
