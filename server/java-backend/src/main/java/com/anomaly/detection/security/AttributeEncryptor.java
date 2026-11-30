package com.anomaly.detection.security;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

@Component
@Converter
public class AttributeEncryptor implements AttributeConverter<String, String> {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_LENGTH = 128;
    private static final String KEY_DERIVATION = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 65536;
    private static final int KEY_SIZE = 128;
    private static final String ENCRYPTION_PREFIX = "ENC:";
    private static final int SALT_LENGTH = 16;

    private static String encryptionKey;

    @Value("${app.security.encryption.key}")
    public void setEncryptionKey(String key) {
        configureEncryptionKey(key);
    }

    private static void configureEncryptionKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Encryption key must be configured via app.security.encryption.key");
        }
        if (key.length() < 24) {
            throw new IllegalArgumentException("Encryption key must be at least 24 characters long (got " + key.length() + ")");
        }
        int classes = characterClassCount(key);
        if (classes < 3) {
            throw new IllegalArgumentException("Encryption key must contain at least 3 of: uppercase, lowercase, digit, special character");
        }
        encryptionKey = key;
    }

    private static int characterClassCount(String key) {
        boolean upper = false;
        boolean lower = false;
        boolean digit = false;
        boolean special = false;
        for (int i = 0; i < key.length(); i++) {
            char ch = key.charAt(i);
            if (ch >= 'A' && ch <= 'Z') upper = true;
            else if (ch >= 'a' && ch <= 'z') lower = true;
            else if (ch >= '0' && ch <= '9') digit = true;
            else special = true;
        }
        int classes = 0;
        if (upper) classes++;
        if (lower) classes++;
        if (digit) classes++;
        if (special) classes++;
        return classes;
    }

    @Override
    public String convertToDatabaseColumn(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) return plaintext;
        if (plaintext.startsWith(ENCRYPTION_PREFIX)) return plaintext;
        try {
            SecureRandom random = SecureRandom.getInstanceStrong();
            byte[] salt = new byte[SALT_LENGTH];
            random.nextBytes(salt);
            byte[] iv = new byte[GCM_IV_LENGTH];
            random.nextBytes(iv);
            SecretKey key = deriveKey(salt);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            ByteBuffer buf = ByteBuffer.allocate(salt.length + iv.length + ciphertext.length);
            buf.put(salt);
            buf.put(iv);
            buf.put(ciphertext);
            return ENCRYPTION_PREFIX + Base64.getEncoder().encodeToString(buf.array());
        } catch (Exception e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    @Override
    public String convertToEntityAttribute(String dbValue) {
        if (dbValue == null || dbValue.isBlank()) return dbValue;
        if (!dbValue.startsWith(ENCRYPTION_PREFIX)) {
            throw new IllegalStateException("Found unencrypted value in database for encrypted column");
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(dbValue.substring(ENCRYPTION_PREFIX.length()));
            ByteBuffer buf = ByteBuffer.wrap(decoded);
            byte[] salt = new byte[SALT_LENGTH];
            buf.get(salt);
            byte[] iv = new byte[GCM_IV_LENGTH];
            buf.get(iv);
            byte[] ciphertext = new byte[buf.remaining()];
            buf.get(ciphertext);
            SecretKey key = deriveKey(salt);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Decryption failed", e);
        }
    }

    private static SecretKey deriveKey(byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(encryptionKey.toCharArray(), salt, ITERATIONS, KEY_SIZE);
            SecretKeyFactory factory = SecretKeyFactory.getInstance(KEY_DERIVATION);
            return new SecretKeySpec(factory.generateSecret(spec).getEncoded(), "AES");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to derive encryption key", e);
        }
    }
}
