package com.lexivact.app.data.local

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.InvalidAlgorithmParameterException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.IllegalBlockSizeException

class SecureKeyStoreTest {

    @Test
    fun shouldClearOnDecryptError_preservesKeyOnTransientProviderAndKeyStoreErrors() {
        assertFalse(
            "Transient ProviderException must NOT wipe saved API key",
            SecureKeyStore.shouldClearOnDecryptError(ProviderException("Keystore temporarily locked"))
        )
        assertFalse(
            "Transient KeyStoreException must NOT wipe saved API key",
            SecureKeyStore.shouldClearOnDecryptError(KeyStoreException("Keystore daemon unavailable"))
        )
        assertFalse(
            "ProviderException wrapping InvalidKeyException must NOT wipe saved API key",
            SecureKeyStore.shouldClearOnDecryptError(
                ProviderException("Keystore operation failed", InvalidKeyException("transient"))
            )
        )
        assertFalse(
            "Generic RuntimeException must NOT wipe saved API key",
            SecureKeyStore.shouldClearOnDecryptError(RuntimeException("Binder failure"))
        )
    }

    @Test
    fun shouldClearOnDecryptError_clearsKeyOnPermanentCiphertextOrKeyCorruption() {
        assertTrue(SecureKeyStore.shouldClearOnDecryptError(AEADBadTagException("Tag mismatch")))
        assertTrue(SecureKeyStore.shouldClearOnDecryptError(BadPaddingException("Bad padding")))
        assertTrue(SecureKeyStore.shouldClearOnDecryptError(IllegalBlockSizeException("Bad block")))
        assertTrue(SecureKeyStore.shouldClearOnDecryptError(InvalidKeyException("Permanently invalidated")))
        assertTrue(SecureKeyStore.shouldClearOnDecryptError(InvalidAlgorithmParameterException("Bad IV")))
        assertTrue(SecureKeyStore.shouldClearOnDecryptError(UnrecoverableKeyException("Lost key")))
        assertTrue(SecureKeyStore.shouldClearOnDecryptError(IllegalArgumentException("Malformed base64")))
    }
}
