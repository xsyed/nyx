package ca.scorptech.nyx.access

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class PhoneCredentials(context: Context, origin: String) : RefreshStore {
    private val file = AtomicFile(context.noBackupFilesDir.resolve("nyx.refresh"))
    private val binding = origin.toByteArray()
    private val keys by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }
    private val alias = if (context.packageName == "ca.scorptech.nyx") "nyx.release.refresh" else "nyx.staging.refresh"

    override val present: Boolean get() = file.baseFile.exists()

    override fun load(): String {
        val sealed = file.readFully()
        val key = keys.getKey(alias, null) as SecretKey
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, 12))
        cipher.updateAAD(binding)
        return cipher.doFinal(sealed, 12, sealed.size - 12).decodeToString()
    }

    override fun save(refresh: String) {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, generator.generateKey())
        cipher.updateAAD(binding)
        check(cipher.iv.size == 12)
        val sealed = cipher.iv + cipher.doFinal(refresh.toByteArray())
        val output = file.startWrite()
        try {
            output.write(sealed)
            file.finishWrite(output)
        } catch (failure: Exception) {
            file.failWrite(output)
            throw failure
        }
        check(file.readFully().contentEquals(sealed))
    }

    override fun clear() {
        file.delete()
        keys.deleteEntry(alias)
        check(!present)
    }
}
