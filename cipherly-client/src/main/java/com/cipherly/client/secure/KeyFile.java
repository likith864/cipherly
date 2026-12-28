package com.cipherly.client.secure;

import com.cipherly.client.crypto.AesGcm;
import com.cipherly.client.crypto.CryptoException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import tools.jackson.databind.json.JsonMapper;

/**
 * This device's keys and sessions, in one file encrypted with AES-GCM under a key made from the
 * user's password with PBKDF2. PBKDF2 is slow on purpose (hundreds of thousands of HMAC rounds),
 * so someone who copies the file can't quickly try millions of passwords.
 */
public final class KeyFile implements KeyStorage {

    /** OWASP's current advice for PBKDF2-HMAC-SHA256. */
    public static final int DEFAULT_ITERATIONS = 600_000;
    private static final int VERSION = 1;
    private static final int SALT_BYTES = 16;
    private static final byte[] ASSOCIATED_DATA = "cipherly key file v1".getBytes(StandardCharsets.UTF_8);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path path;
    private final JsonMapper json;
    private final byte[] salt;
    private final int iterations;
    private final byte[] key;
    private final KeyStoreContents loaded;

    private KeyFile(Path path, JsonMapper json, byte[] salt, int iterations, byte[] key, KeyStoreContents loaded) {
        this.path = path;
        this.json = json;
        this.salt = salt;
        this.iterations = iterations;
        this.key = key;
        this.loaded = loaded;
    }

    /**
     * Opens the file with the password, or gets ready to create it if there is none yet.
     *
     * @param iterationsForNewFile PBKDF2 rounds for a new file; an existing one keeps its own
     * @throws CryptoException if the file exists but the password doesn't open it
     */
    public static KeyFile unlock(Path path, String password, int iterationsForNewFile, JsonMapper json) {
        if (!Files.exists(path)) {
            byte[] salt = new byte[SALT_BYTES];
            RANDOM.nextBytes(salt);
            return new KeyFile(path, json, salt, iterationsForNewFile,
                    deriveKey(password, salt, iterationsForNewFile), null);
        }
        Stored stored = json.readValue(read(path), Stored.class);
        byte[] salt = Base64.getDecoder().decode(stored.salt());
        byte[] key = deriveKey(password, salt, stored.iterations());
        byte[] plaintext;
        try {
            plaintext = AesGcm.decrypt(key, Base64.getDecoder().decode(stored.data()), ASSOCIATED_DATA);
        } catch (CryptoException e) {
            throw new CryptoException("Could not unlock " + path + ". Was it made with a different password?", e);
        }
        return new KeyFile(path, json, salt, stored.iterations(), key,
                json.readValue(plaintext, KeyStoreContents.class));
    }

    /** What was in the file when it was unlocked; empty for a new one. */
    public Optional<KeyStoreContents> contents() {
        return Optional.ofNullable(loaded);
    }

    /** Writes to a temporary file, then swaps it in, so a crash halfway never leaves a broken file. */
    @Override
    public void save(KeyStoreContents contents) {
        byte[] sealed = AesGcm.encrypt(key, json.writeValueAsBytes(contents), ASSOCIATED_DATA);
        Stored stored = new Stored(VERSION, Base64.getEncoder().encodeToString(salt), iterations,
                Base64.getEncoder().encodeToString(sealed));
        try {
            Files.createDirectories(path.toAbsolutePath().getParent());
            Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
            Files.write(temporary, json.writeValueAsBytes(stored));
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save the keys file " + path, e);
        }
    }

    private static byte[] deriveKey(String password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, AesGcm.KEY_BYTES * 8);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new CryptoException("PBKDF2 is not available", e);
        } finally {
            spec.clearPassword(); // don't leave a copy of the password lying around in memory
        }
    }

    private static byte[] read(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the keys file " + path, e);
        }
    }

    /** The file as stored: only the salt and round count are readable, everything else is sealed. */
    record Stored(int version, String salt, int iterations, String data) {
    }
}
