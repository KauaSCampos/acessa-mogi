package com.acessamogi.app

import com.acessamogi.app.auth.AuthFailure
import com.acessamogi.app.auth.AuthRepository
import com.acessamogi.app.auth.AuthResult
import com.acessamogi.app.auth.AuthState
import com.acessamogi.app.data.supabase.DisposableSupabaseConfig
import com.acessamogi.app.data.supabase.SessionCipher
import com.acessamogi.app.data.supabase.classifyAuthError
import androidx.lifecycle.ViewModelStore
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test

// Debug variant only: exercises its diagnostic adapter without shipping it in release.
// Offline only: no real key, account, HTTP client, Android Keystore or Supabase.
@OptIn(ExperimentalCoroutinesApi::class, kotlin.time.ExperimentalTime::class)
class SupabaseAuthInfrastructureTest {
    private val publicKey = "sb_publishable_" + "x".repeat(32)

    @Test fun disabledAuthDoesNotRequireOrUseAKey() {
        assertNull(DisposableSupabaseConfig.create(false, ""))
    }

    @Test fun rejectsMissingSecretAndLegacyCredentials() {
        for (key in listOf("", "sb_secret_" + "x".repeat(32), "service_role", "eyJ.synthetic.jwt", "$publicKey\n")) {
            assertThrows(IllegalArgumentException::class.java) { DisposableSupabaseConfig.create(true, key) }
        }
    }

    @Test fun allowsOnlyFixedDisposableHttpsOrigin() {
        assertTrue(DisposableSupabaseConfig.permits("https", "vqllpgthqkgzmfzsrkku.supabase.co", 443))
        for (host in listOf("nfkdgqwurafuxdsfwsge.supabase.co", "example.com",
            "vqllpgthqkgzmfzsrkku.supabase.co.example.com")) {
            assertFalse(DisposableSupabaseConfig.permits("https", host, 443))
        }
        assertFalse(DisposableSupabaseConfig.permits("http", DisposableSupabaseConfig.HOST, 80))
        assertFalse(DisposableSupabaseConfig.permits("https", DisposableSupabaseConfig.HOST, 8443))
    }

    @Test fun configDescriptionDoesNotExposeKey() {
        assertFalse(DisposableSupabaseConfig.create(true, publicKey).toString().contains(publicKey))
    }

    private fun newCipher() = SessionCipher(KeyGenerator.getInstance("AES").apply { init(256) }.generateKey())

    @Test fun encryptedSessionRoundTripsWithoutPlaintextAndUsesFreshIv() {
        val cipher = newCipher()
        val plaintext = "synthetic-access-token-and-refresh-token".toByteArray()
        val first = cipher.encrypt(plaintext)
        assertArrayEquals(plaintext, cipher.decrypt(first))
        assertFalse(first.contentEquals(cipher.encrypt(plaintext)))
        assertFalse(first.toString(Charsets.UTF_8).contains("synthetic-access-token"))
    }

    @Test fun tamperedCiphertextAndWrongKeyAreRejected() {
        val cipher = newCipher()
        val blob = cipher.encrypt("synthetic-session".toByteArray())
        assertThrows(GeneralSecurityException::class.java) { newCipher().decrypt(blob) }
        blob[blob.lastIndex] = (blob.last().toInt() xor 1).toByte()
        assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(blob) }
    }

    @Test fun truncatedOrUnsupportedSessionIsRejected() {
        val cipher = newCipher()
        for (blob in listOf(byteArrayOf(), byteArrayOf(1), ByteArray(64) { 2 })) {
            assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(blob) }
        }
    }

    @Test fun sdkSessionSerializationAndEncryptionPreserveRefreshCredentials() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val session = UserSession(accessToken = "synthetic-access-token", refreshToken = "synthetic-refresh-token",
            expiresIn = 3600, tokenType = "bearer", user = null,
            expiresAt = kotlin.time.Instant.fromEpochSeconds(2_000_000_000))
        val cipher = newCipher()
        val encrypted = cipher.encrypt(json.encodeToString(UserSession.serializer(), session).toByteArray(Charsets.UTF_8))
        val restored = json.decodeFromString(UserSession.serializer(), cipher.decrypt(encrypted).toString(Charsets.UTF_8))
        assertEquals(session.accessToken, restored.accessToken)
        assertEquals(session.refreshToken, restored.refreshToken)
        assertEquals(session.expiresAt, restored.expiresAt)
        assertEquals(session.tokenType, restored.tokenType)
    }

    @Test fun authErrorsBecomeSafeCategoriesWithoutServerText() {
        assertEquals(AuthFailure.INVALID_CREDENTIALS, classifyAuthError(400, "invalid_credentials"))
        assertEquals(AuthFailure.EMAIL_NOT_CONFIRMED, classifyAuthError(400, "email_not_confirmed"))
        assertEquals(AuthFailure.SESSION_REQUIRED, classifyAuthError(401, "bad_jwt"))
        assertEquals(AuthFailure.SESSION_REQUIRED, classifyAuthError(403, "bad_jwt"))
        assertEquals(AuthFailure.RATE_LIMITED, classifyAuthError(429, "synthetic-private-text"))
        assertEquals(AuthFailure.SERVER, classifyAuthError(503, "synthetic-private-text"))
        assertEquals(AuthFailure.STORAGE_OR_UNEXPECTED, classifyAuthError(400, "synthetic-private-text"))
    }

    private class FakeAuth : AuthRepository {
        override val state = MutableStateFlow<AuthState>(AuthState.SignedOut)
        var calls = 0
        override suspend fun signIn(email: String, password: String): AuthResult {
            calls++; delay(10); state.value = AuthState.SignedIn("synthetic-id")
            return AuthResult.Success
        }
        override suspend fun verifyCurrentUser() = AuthResult.Success
        override suspend fun refreshSession() = AuthResult.Failure(AuthFailure.NETWORK)
        override suspend fun signOut(): AuthResult { state.value = AuthState.SignedOut; return AuthResult.Success }
    }

    @Test fun debugAdapterBlocksDoubleSubmissionAndPublishesSafeState() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val repo = FakeAuth(); val vm = AuthTestViewModel(repo)
            store.put("auth", vm)
            advanceUntilIdle()
            vm.signIn("synthetic@example.invalid", "synthetic-password")
            vm.signIn("synthetic@example.invalid", "synthetic-password")
            advanceUntilIdle()
            assertEquals(1, repo.calls)
            assertEquals(AuthState.SignedIn("synthetic-id"), vm.state)
            assertEquals(AuthResult.Success, vm.result)
            assertFalse(vm.busy)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun debugAdapterReportsRefreshFailureAndLogoutState() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val vm = AuthTestViewModel(FakeAuth()); advanceUntilIdle()
            store.put("auth", vm)
            vm.refresh(); advanceUntilIdle()
            assertEquals(AuthResult.Failure(AuthFailure.NETWORK), vm.result)
            vm.signOut(); advanceUntilIdle()
            assertEquals(AuthState.SignedOut, vm.state)
            assertEquals(AuthResult.Success, vm.result)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
}
