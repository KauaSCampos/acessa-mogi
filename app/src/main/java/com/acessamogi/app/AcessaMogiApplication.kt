package com.acessamogi.app

import android.app.Application
import com.acessamogi.app.auth.AuthRepository
import com.acessamogi.app.data.supabase.DisposableSupabaseConfig
import com.acessamogi.app.data.supabase.SupabaseAuthRepository
import com.acessamogi.app.data.supabase.SupabaseClientFactory
import com.acessamogi.app.data.AppRepository
import com.acessamogi.app.data.supabase.AppDataHttp
import com.acessamogi.app.data.supabase.SupabaseAppRepository
import coil.ImageLoader
import okhttp3.OkHttpClient
import com.acessamogi.app.navigation.StartupPolicy
import com.acessamogi.app.navigation.AppDataMode
import com.acessamogi.app.auth.*
import com.acessamogi.app.data.supabase.KeystoreAuthFlowStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

class AcessaMogiApplication : Application() {
    val onboarding by lazy {
        com.acessamogi.app.navigation.OnboardingController(
            com.acessamogi.app.navigation.InstallationOnboardingStore(this))
    }
    // Public covers only: one shared loader, with no session headers or redirects.
    val publicCoverImages: ImageLoader by lazy {
        ImageLoader.Builder(this).okHttpClient(OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false).build()).build()
    }
    // Lazy: normal mock screens do not initialize Auth or issue HTTP requests.
    private val config by lazy {
        DisposableSupabaseConfig.create(
            BuildConfig.DEBUG && BuildConfig.SUPABASE_TEST_AUTH_ENABLED,
            BuildConfig.SUPABASE_TEST_PUBLISHABLE_KEY,
        )
    }
    private val authFlowStorage by lazy { KeystoreAuthFlowStorage(this) }
    private val client by lazy { config?.let { SupabaseClientFactory.create(this,it,authFlowStorage) } }
    val googleAuth by lazy { NativeGoogleAuth(BuildConfig.DEBUG && BuildConfig.SUPABASE_TEST_GOOGLE_ENABLED,BuildConfig.SUPABASE_TEST_GOOGLE_WEB_CLIENT_ID) }
    val authRepository: AuthRepository? by lazy { client?.let { c -> SupabaseAuthRepository(c,authFlowStorage) { googleAuth.clear(this) } } }
    val authFlow: AuthFlowController? by lazy {
        (authRepository as? AccountAuthRepository)?.let {
            val preferences=getSharedPreferences("auth-ui",MODE_PRIVATE)
            AuthFlowController(it,CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate),preferences.getBoolean("entered",false)) {
                preferences.edit().putBoolean("entered",true).apply()
            }
        }
    }
    val dataRepository: AppRepository? by lazy {
        if(StartupPolicy.dataMode(BuildConfig.DEBUG,BuildConfig.SUPABASE_TEST_AUTH_ENABLED,BuildConfig.SUPABASE_TEST_DATA_ENABLED)==AppDataMode.SUPABASE) {
            val c = client
            val cfg = config
            if(c!=null && cfg!=null) SupabaseAppRepository(AppDataHttp(c,cfg),includeLegacyCatalog=false) else null
        } else null
    }
}
