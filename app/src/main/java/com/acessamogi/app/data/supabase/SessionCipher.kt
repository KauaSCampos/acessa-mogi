package com.acessamogi.app.data.supabase

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class SessionCipher(private val key: SecretKey) {
    fun encrypt(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(AAD)
        require(cipher.iv.size == IV_SIZE)
        return byteArrayOf(VERSION) + cipher.iv + cipher.doFinal(plaintext)
    }

    fun decrypt(blob: ByteArray): ByteArray {
        if (blob.size < 1 + IV_SIZE + 16 || blob[0] != VERSION) {
            throw GeneralSecurityException("Formato de sessao invalido")
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, blob.copyOfRange(1, 1 + IV_SIZE)))
        cipher.updateAAD(AAD)
        return cipher.doFinal(blob, 1 + IV_SIZE, blob.size - 1 - IV_SIZE)
    }

    private companion object {
        const val VERSION: Byte = 1
        const val IV_SIZE = 12
        val AAD = "acessa-mogi:auth:v1:vqllpgthqkgzmfzsrkku".toByteArray(Charsets.UTF_8)
    }
}
