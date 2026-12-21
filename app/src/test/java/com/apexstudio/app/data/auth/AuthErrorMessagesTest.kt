package com.apexstudio.app.data.auth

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
