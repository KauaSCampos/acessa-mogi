package com.acessamogi.app.data.supabase

import android.content.Context
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.CodeVerifierCache
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.logging.LogLevel
import io.ktor.client.engine.okhttp.OkHttp
import java.io.IOException

internal object SupabaseClientFactory {
    @OptIn(SupabaseInternal::class)
    fun create(context: Context, config: DisposableSupabaseConfig, verifierCache: CodeVerifierCache): SupabaseClient =
        createSupabaseClient(DisposableSupabaseConfig.URL, config.publishableKey) {
            defaultLogLevel = LogLevel.NONE
            httpConfig { followRedirects = false }
            httpEngine = OkHttp.create {
                config {
                    followRedirects(false)
                    followSslRedirects(false)
                    retryOnConnectionFailure(false)
                    addInterceptor { chain ->
                        val url = chain.request().url
                        if (!DisposableSupabaseConfig.permits(url.scheme, url.host, url.port)) {
                            throw IOException("Destino de conexao bloqueado")
                        }
                        chain.proceed(chain.request())
                    }
                }
            }
            install(Auth) {
                sessionManager = KeystoreSessionManager(context.applicationContext)
                flowType = FlowType.PKCE
                codeVerifierCache = verifierCache
                autoLoadFromStorage = true
                autoSaveToStorage = true
                alwaysAutoRefresh = true
                enableLifecycleCallbacks = true
            }
        }
}
