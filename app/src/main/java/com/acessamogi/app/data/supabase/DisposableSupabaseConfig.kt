package com.acessamogi.app.data.supabase

class DisposableSupabaseConfig private constructor(internal val publishableKey: String) {
    companion object {
        const val PROJECT_REF = "vqllpgthqkgzmfzsrkku"
        const val HOST = "$PROJECT_REF.supabase.co"
        const val URL = "https://$HOST"

        fun create(enabled: Boolean, publicKey: String): DisposableSupabaseConfig? {
            if (!enabled) return null
            require(publicKey.matches(Regex("sb_publishable_[A-Za-z0-9_-]{20,}"))) {
                "Configure uma chave publishable publica do projeto descartavel."
            }
            return DisposableSupabaseConfig(publicKey)
        }

        fun permits(scheme: String, host: String, port: Int): Boolean =
            scheme == "https" && host == HOST && port == 443
    }
    override fun toString() = "DisposableSupabaseConfig(project=$PROJECT_REF)"
}
