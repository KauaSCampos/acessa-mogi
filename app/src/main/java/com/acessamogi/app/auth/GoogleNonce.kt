package com.acessamogi.app.auth

import java.security.MessageDigest

class GoogleCredential(val idToken: String,val rawNonce: String) {
    override fun toString() = "GoogleCredential(redacted)"
}
object GoogleNonce {
    fun raw(): String = AuthLinks.randomState()
    fun challenge(raw: String): String = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) }
}
sealed interface GoogleResult {
    data class Received(val credential: GoogleCredential): GoogleResult
    data class Failure(val reason: AuthFailure): GoogleResult
}
