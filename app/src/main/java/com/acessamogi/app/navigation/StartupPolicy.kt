package com.acessamogi.app.navigation

import com.acessamogi.app.auth.AuthState
import com.acessamogi.app.data.DataProblem

enum class AppDataMode { MOCK, SUPABASE, CONFIGURATION_ERROR }
enum class StartupDestination { SESSION_LOADING, LOGIN, DATA_LOADING, DATA_ERROR, PROFILE_SETUP, MAIN }

// Pure decisions shared by Activities, composition root and regression tests.
object StartupPolicy {
    fun dataMode(debug: Boolean, authEnabled: Boolean, dataEnabled: Boolean): AppDataMode = when {
        !debug || !dataEnabled -> AppDataMode.MOCK
        !authEnabled -> AppDataMode.CONFIGURATION_ERROR
        else -> AppDataMode.SUPABASE
    }

    fun forwardDiagnosticToMain(debug: Boolean, dataEnabled: Boolean) = debug && dataEnabled

    fun destination(auth: AuthState, hasSnapshot: Boolean, loadingData: Boolean,
                    needsProfileSetup: Boolean?, problem: DataProblem?): StartupDestination = when {
        auth == AuthState.Initializing -> StartupDestination.SESSION_LOADING
        auth !is AuthState.SignedIn || problem == DataProblem.SESSION -> StartupDestination.LOGIN
        !hasSnapshot -> if(loadingData) StartupDestination.DATA_LOADING else StartupDestination.DATA_ERROR
        needsProfileSetup == true -> StartupDestination.PROFILE_SETUP
        else -> StartupDestination.MAIN
    }
}
