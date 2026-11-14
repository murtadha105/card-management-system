package bh.beyonmoney.cardsystem.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Keeps the photos of customers: every file is encrypted (AES-256-GCM) and written with a random name to a private
 * folder outside the project, never to a folder the web site serves. GCM also detects a changed file.
 *
 * The key comes from the environment variable DOCUMENTS_KEY (32 random bytes in Base64). For a demo without it, a key
 * is made once and kept in a key file beside the folder, with a warning in the log; a real deployment must set the
 * variable (or use a secret manager) so the key never sits next to the files.
 */
@Component
public class DocumentVault {

    private static final Logger log = LoggerFactory.getLogger(DocumentVault.class);
    private static final Pattern FILE_NAME = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.bin");
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** What was written: the random file name and the IV needed to open it. */
    public record Stored(String fileName, byte[] iv) { }

    private final Path directory;
    private final SecretKey key;

    @Autowired
    public DocumentVault(@Value("${app.documents.dir:}") String directoryProperty,
                         @Value("${app.documents.key:}") String keyProperty) {
        this(resolveDirectory(directoryProperty), resolveKey(resolveDirectory(directoryProperty), keyProperty));
    }

    /** For tests and for code that already has the folder and the key. */
    public DocumentVault(Path directory, byte[] key) {
        this.directory = directory;
        this.key = new SecretKeySpec(key, "AES");
    }

    private static Path resolveDirectory(String property) {
        if (property != null && !property.isBlank()) {
            return Paths.get(property.trim());
        }
        return Paths.get(System.getProperty("user.home"), "card-management-docs");
    }

    private static byte[] resolveKey(Path directory, String property) {
        if (property != null && !property.isBlank()) {
            byte[] bytes = Base64.getDecoder().decode(property.trim());
            if (bytes.length != 32) {
                throw new IllegalStateException("DOCUMENTS_KEY must be 32 bytes in Base64");
            }
            return bytes;
        }
        Path keyFile = directory.resolveSibling(directory.getFileName() + ".key");
        try {
            if (Files.exists(keyFile)) {
                return Base64.getDecoder().decode(Files.readString(keyFile).trim());
            }
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            Files.createDirectories(keyFile.toAbsolutePath().getParent());
            Files.writeString(keyFile, Base64.getEncoder().encodeToString(bytes));
            log.warn("DOCUMENTS_KEY is not set: a key file was made at {}. Set DOCUMENTS_KEY for a real deployment.", keyFile);
            return bytes;
        } catch (IOException e) {
            throw new IllegalStateException("The key for the customer photos could not be read or made", e);
        }
    }

    public Path directory() {
        return directory;
    }

    /** Encrypts the bytes and writes them to a new random file. */
    public Stored save(byte[] plain) {
        try {
            Files.createDirectories(directory);
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain);
            String fileName = UUID.randomUUID() + ".bin";
            Files.write(directory.resolve(fileName), encrypted, StandardOpenOption.CREATE_NEW);
            return new Stored(fileName, iv);
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("The photo could not be saved", e);
        }
    }

    /** Reads and decrypts a file. A name that is not one this class made (for example "../x") is refused. */
    public byte[] read(String fileName, byte[] iv) {
        if (fileName == null || !FILE_NAME.matcher(fileName).matches()) {
            throw new IllegalArgumentException("Unknown file");
        }
        try {
            byte[] encrypted = Files.readAllBytes(directory.resolve(fileName));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return cipher.doFinal(encrypted);
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("The photo could not be opened", e);
        }
    }

    public void delete(String fileName) {
        if (fileName == null || !FILE_NAME.matcher(fileName).matches()) {
            return;
        }
        try {
            Files.deleteIfExists(directory.resolve(fileName));
        } catch (IOException e) {
            log.warn("A photo file could not be deleted: {}", fileName);
        }
    }
}
