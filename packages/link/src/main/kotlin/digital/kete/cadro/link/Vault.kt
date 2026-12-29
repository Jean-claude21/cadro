package digital.kete.cadro.link

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keeps a few words on the phone, locked with a key that never leaves its secure part. */
internal class Vault(context: Context, private val name: String) {
    private val kept = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun read(key: String): String? = kept.getString(key, null)?.let { locked ->
        try {
            val bytes = Base64.decode(locked, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(HOW).apply { init(Cipher.DECRYPT_MODE, own(), GCMParameterSpec(128, bytes, 0, IV)) }
            String(cipher.doFinal(bytes, IV, bytes.size - IV))
        } catch (e: Exception) { Log.w("CadroLink", "a kept word cannot be read any more", e); null }
    }

    fun write(key: String, value: String?) {
        if (value == null) return kept.edit().remove(key).commit().let { }
        val cipher = Cipher.getInstance(HOW).apply { init(Cipher.ENCRYPT_MODE, own()) }
        kept.edit().putString(key, Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)).commit()
    }

    fun clear() { kept.edit().clear().commit() }

    private fun own(): SecretKey {
        val keys = KeyStore.getInstance(STORE).apply { load(null) }
        (keys.getKey(name, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
            init(KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private companion object { const val STORE = "AndroidKeyStore"; const val HOW = "AES/GCM/NoPadding"; const val IV = 12 }
}
