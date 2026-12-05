package com.acessamogi.app.data.supabase

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.acessamogi.app.auth.*
import io.github.jan.supabase.auth.CodeVerifierCache
import java.io.File
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal class KeystoreAuthFlowStorage(context: Context) : AuthFlowStorage, CodeVerifierCache {
    private val file=AtomicFile(File(context.noBackupFilesDir,"supabase-test-auth-flow.enc"))
    private val mutex=Mutex()
    override suspend fun read(): AuthFlowRecord = withContext(Dispatchers.IO) { mutex.withLock { load() } }
    override suspend fun update(change: (AuthFlowRecord)->AuthFlowRecord): AuthFlowRecord = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next=change(load())
            val bytes=SessionCipher(key()).encrypt(AuthFlowCodec.encode(next).toByteArray(Charsets.UTF_8))
            val stream=file.startWrite()
            try { stream.write(bytes); file.finishWrite(stream) } catch(e: Exception) { file.failWrite(stream); throw e }
            next
        }
    }
    override suspend fun saveCodeVerifier(codeVerifier: String) { update { it.copy(verifier=codeVerifier) } }
    override suspend fun loadCodeVerifier(): String? = read().verifier
    override suspend fun deleteCodeVerifier() { update { it.copy(verifier=null) } }
    override suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            file.delete()
            if(file.baseFile.exists()) throw java.io.IOException("Nao foi possivel limpar o fluxo de autenticacao")
        }
    }

    private fun load(): AuthFlowRecord {
        if(!file.baseFile.exists()) return AuthFlowRecord()
        return AuthFlowCodec.decode(SessionCipher(key()).decrypt(file.readFully()).toString(Charsets.UTF_8))
    }
    private fun key(): SecretKey {
        val alias="acessa-mogi.supabase-test.auth-flow.v1"
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias,null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
}
