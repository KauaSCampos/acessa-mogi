package com.acessamogi.app.navigation

import com.acessamogi.app.auth.AuthState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

interface OnboardingStore {
    fun isComplete(): Boolean
    fun complete()
}

data class OnboardingState(val complete: Boolean, val slide: Int = 0, val saveFailed: Boolean = false)

// Installation-wide presentation state. It has no credentials or account/profile data.
class OnboardingController(private val store: OnboardingStore) {
    private val mutable = MutableStateFlow(OnboardingState(store.isComplete()))
    val state = mutable.asStateFlow()

    fun shouldPresent(auth: AuthState): Boolean = !mutable.value.complete &&
        (auth == AuthState.SignedOut || auth == AuthState.RefreshUnavailable)

    fun authenticated(auth: AuthState) {
        // Existing sessions bypass the presentation, including during an app update.
        if (auth is AuthState.SignedIn || auth is AuthState.PasswordRecovery) finish()
    }

    fun next() {
        if (mutable.value.complete) return
        if (mutable.value.slide < 2) mutable.value = mutable.value.copy(slide = mutable.value.slide + 1)
        else finish()
    }

    fun skip() = finish()

    private fun finish() {
        if (mutable.value.complete) return
        try {
            store.complete()
            mutable.value = mutable.value.copy(complete = true, saveFailed = false)
        } catch (_: Exception) {
            mutable.value = mutable.value.copy(saveFailed = true)
        }
    }
}
