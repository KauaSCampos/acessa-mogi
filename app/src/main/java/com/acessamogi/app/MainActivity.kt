package com.acessamogi.app

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.acessamogi.app.ui.setup.SetupRoute
import com.acessamogi.app.ui.setup.SetupViewModel
import com.acessamogi.app.ui.theme.AcessaMogiTheme
import com.acessamogi.app.ui.main.ConnectedRoute
import com.acessamogi.app.navigation.StartupPolicy
import com.acessamogi.app.navigation.AppDataMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_AcessaMogi)
        super.onCreate(savedInstanceState)
        consumeAuthLink(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.WHITE, android.graphics.Color.WHITE),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.WHITE, android.graphics.Color.WHITE),
        )
        val viewModel = ViewModelProvider(this)[SetupViewModel::class.java]
        setContent {
            AcessaMogiTheme {
                when(StartupPolicy.dataMode(BuildConfig.DEBUG,BuildConfig.SUPABASE_TEST_AUTH_ENABLED,BuildConfig.SUPABASE_TEST_DATA_ENABLED)) {
                    AppDataMode.MOCK -> SetupRoute(viewModel)
                    AppDataMode.SUPABASE, AppDataMode.CONFIGURATION_ERROR -> ConnectedRoute()
                }
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeAuthLink(intent)
    }
    private fun consumeAuthLink(incoming: Intent) {
        val link=incoming.data?.toString() ?: return
        incoming.data=null // Never keep OAuth codes in Activity state or pass them to UI/SavedState.
        if(StartupPolicy.dataMode(BuildConfig.DEBUG,BuildConfig.SUPABASE_TEST_AUTH_ENABLED,BuildConfig.SUPABASE_TEST_DATA_ENABLED)==AppDataMode.SUPABASE) {
            (application as AcessaMogiApplication).authFlow?.handleCallback(link)
        }
    }
}
