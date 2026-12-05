package com.acessamogi.app.auth

import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class PendingEmail(val purpose: EmailPurpose, val state: String, val consuming: Boolean = false) {
    override fun toString() = "PendingEmail(purpose=$purpose, redacted)"
}
data class AuthFlowRecord(val pending: PendingEmail? = null, val verifier: String? = null, val recovery: Boolean = false) {
    override fun toString() = "AuthFlowRecord(redacted)"
}
interface AuthFlowStorage {
    suspend fun read(): AuthFlowRecord
    suspend fun update(change: (AuthFlowRecord) -> AuthFlowRecord): AuthFlowRecord
    suspend fun clear() { update { AuthFlowRecord() } }
}
class EmailCallback(val purpose: EmailPurpose, val code: String) {
    override fun toString() = "EmailCallback(purpose=$purpose, redacted)"
}
object AuthLinks {
    const val SCHEME = "com.acessamogi.app"
    const val HOST = "auth"
    fun randomState(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
    fun redirect(pending: PendingEmail): String = "$SCHEME://$HOST/${pending.purpose.path}?state=${pending.state}"
    fun parse(raw: String, pending: PendingEmail?): EmailCallback? = try {
        if(raw.length>8192 || pending==null || pending.consuming) null else {
            val uri=URI(raw)
            if(uri.scheme!=SCHEME || uri.host!=HOST || uri.port!=-1 || uri.userInfo!=null || uri.fragment!=null || uri.path!="/${pending.purpose.path}") null
            else {
                val pairs=uri.rawQuery.orEmpty().split('&').map { part ->
                    val p=part.split('=',limit=2)
                    URLDecoder.decode(p[0],"UTF-8") to URLDecoder.decode(p.getOrElse(1){""},"UTF-8")
                }
                val query=pairs.toMap()
                val expected=setOf("state","code")
                if(pairs.size!=query.size || query.keys!=expected || !MessageDigest.isEqual(query["state"].orEmpty().toByteArray(),pending.state.toByteArray()) || query["code"].isNullOrBlank()) null
                else EmailCallback(pending.purpose,query.getValue("code"))
            }
        }
    } catch (_: Exception) { null }
}
