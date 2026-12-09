package com.stackbleedctrl.pollen.storm

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.FileOutputStream
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.ECGenParameterSpec

/** The app's UI and Nearby service share a process and must share one commit lock. */
fun StormStore.Companion.open(context: Context): StormStore = AndroidStorm.open(context.applicationContext)

private object AndroidStorm {
    private var instance: StormStore? = null

    @Synchronized fun open(context: Context): StormStore {
        instance?.let { return it }
        val storeFile = File(context.noBackupFilesDir, "storm-pilot-v1")
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val sign = pair(keyStore, "storm.ec.v1", storeFile.exists(), "EC",
            KeyGenParameterSpec.Builder("storm.ec.v1", KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256).build())
        val decrypt = pair(keyStore, "storm.rsa.v1", storeFile.exists(), "RSA",
            KeyGenParameterSpec.Builder("storm.rsa.v1", KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(2048).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1).build())
        return StormStore(StormKeys(sign, decrypt), FileStorage(storeFile)).also { instance = it }
    }

    private fun pair(store: KeyStore, alias: String, mustExist: Boolean, algorithm: String,
                     spec: KeyGenParameterSpec): KeyPair {
        if (store.containsAlias(alias)) {
            return KeyPair(store.getCertificate(alias).publicKey, store.getKey(alias, null) as PrivateKey)
        }
        check(!mustExist) { "Storm identity is unavailable. Existing records were preserved." }
        return KeyPairGenerator.getInstance(algorithm, "AndroidKeyStore").apply { initialize(spec) }.generateKeyPair()
    }
}

private class FileStorage(private val file: File) : StormStorage {
    override fun read(): String? = if (file.exists()) file.readText() else null

    override fun replace(data: String) {
        val directory = requireNotNull(file.parentFile)
        val staging = File(directory, "${file.name}.new")
        FileOutputStream(staging).use { stream ->
            stream.write(data.toByteArray(Charsets.UTF_8))
            stream.fd.sync()
        }
        Os.rename(staging.absolutePath, file.absolutePath)
        val fd = Os.open(directory.absolutePath, OsConstants.O_RDONLY, 0)
        try { Os.fsync(fd) } finally { Os.close(fd) }
    }
}
