package psgtech.cse.linkedindataextractor.core.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * AES-256-GCM encryption service using versioned payloads (v1:&lt;iv&gt;:&lt;ciphertext+tag&gt;)
 * with a fresh 96-bit SecureRandom IV per encryption and row-bound AAD.
 */
@Service
public class AesGcmCryptoService {

    private static final String VERSION_PREFIX = "v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final int KEY_LENGTH_BYTES = 32;

    private final SecretKey masterKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public AesGcmCryptoService(@Value("${app.security.aes-master-key}") String base64MasterKey) {
        if (base64MasterKey == null || base64MasterKey.isBlank()) {
            throw new IllegalStateException("app.security.aes-master-key must be configured");
        }
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64MasterKey.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("app.security.aes-master-key must be valid Base64", ex);
        }
        if (keyBytes.length != KEY_LENGTH_BYTES) {
            throw new IllegalStateException("app.security.aes-master-key must decode to 32 bytes (256 bits)");
        }
        this.masterKey = new SecretKeySpec(keyBytes, "AES");
    }

    public String encrypt(String plaintext, String aad) {
        if (plaintext == null || aad == null || aad.isBlank()) {
            throw new IllegalArgumentException("Plaintext and non-blank AAD are required");
        }
        byte[] iv = new byte[IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            return VERSION_PREFIX + ":"
                    + Base64.getEncoder().encodeToString(iv) + ":"
                    + Base64.getEncoder().encodeToString(ciphertext);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Encryption failed", ex);
        }
    }

    public String decrypt(String encryptedPayload, String aad) {
        if (encryptedPayload == null || aad == null || aad.isBlank()) {
            throw new IllegalArgumentException("Encrypted payload and non-blank AAD are required");
        }
        String[] parts = encryptedPayload.split(":", 3);
        if (parts.length != 3 || !VERSION_PREFIX.equals(parts[0])) {
            throw new IllegalArgumentException("Unsupported ciphertext format or key version");
        }
        try {
            byte[] iv = Base64.getDecoder().decode(parts[1]);
            byte[] ciphertext = Base64.getDecoder().decode(parts[2]);
            if (iv.length != IV_LENGTH_BYTES) {
                throw new IllegalArgumentException("Invalid IV length");
            }
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] plaintextBytes = cipher.doFinal(ciphertext);
            return StandardCharsets.UTF_8.decode(ByteBuffer.wrap(plaintextBytes)).toString();
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Decryption failed", ex);
        }
    }
}
