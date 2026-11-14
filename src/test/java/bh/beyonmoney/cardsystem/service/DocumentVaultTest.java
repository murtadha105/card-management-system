package bh.beyonmoney.cardsystem.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The vault keeps customer photos encrypted, under random names, and refuses anything it did not write. */
class DocumentVaultTest {

    private static final byte[] KEY = new byte[32];

    static {
        Arrays.fill(KEY, (byte) 7);
    }

    @Test
    @DisplayName("What is written can be read back, and the file on disk is not the photo")
    void roundTripAndEncryptedOnDisk(@TempDir Path folder) throws Exception {
        DocumentVault vault = new DocumentVault(folder, KEY);
        byte[] photo = "pretend this is a photo of an identity card".getBytes(StandardCharsets.UTF_8);

        DocumentVault.Stored stored = vault.save(photo);

        assertTrue(stored.fileName().matches("[0-9a-f-]{36}\\.bin"), "random name, no customer data in it");
        byte[] onDisk = Files.readAllBytes(folder.resolve(stored.fileName()));
        assertFalse(new String(onDisk, StandardCharsets.ISO_8859_1).contains("identity card"), "the file is encrypted");
        assertArrayEquals(photo, vault.read(stored.fileName(), stored.iv()));
    }

    @Test
    @DisplayName("A file that was changed on disk is refused, not opened")
    void changedFileIsRefused(@TempDir Path folder) throws Exception {
        DocumentVault vault = new DocumentVault(folder, KEY);
        DocumentVault.Stored stored = vault.save("photo".getBytes(StandardCharsets.UTF_8));
        byte[] onDisk = Files.readAllBytes(folder.resolve(stored.fileName()));
        onDisk[0] ^= 1;
        Files.write(folder.resolve(stored.fileName()), onDisk);

        assertThrows(IllegalStateException.class, () -> vault.read(stored.fileName(), stored.iv()));
    }

    @Test
    @DisplayName("Another key cannot open the file")
    void wrongKeyIsRefused(@TempDir Path folder) {
        DocumentVault vault = new DocumentVault(folder, KEY);
        DocumentVault.Stored stored = vault.save("photo".getBytes(StandardCharsets.UTF_8));
        byte[] other = new byte[32];
        Arrays.fill(other, (byte) 9);

        assertThrows(IllegalStateException.class,
                () -> new DocumentVault(folder, other).read(stored.fileName(), stored.iv()));
    }

    @Test
    @DisplayName("A name that is not one the vault made (for example a path going up) is refused")
    void unknownNamesAreRefused(@TempDir Path folder) {
        DocumentVault vault = new DocumentVault(folder, KEY);
        byte[] iv = new byte[12];

        assertThrows(IllegalArgumentException.class, () -> vault.read("../secret.txt", iv));
        assertThrows(IllegalArgumentException.class, () -> vault.read("photo.bin", iv));
        assertThrows(IllegalArgumentException.class, () -> vault.read(null, iv));
    }

    @Test
    @DisplayName("Two photos never share a name or an IV")
    void everyPhotoHasItsOwnNameAndIv(@TempDir Path folder) {
        DocumentVault vault = new DocumentVault(folder, KEY);
        byte[] photo = "same photo".getBytes(StandardCharsets.UTF_8);

        DocumentVault.Stored a = vault.save(photo);
        DocumentVault.Stored b = vault.save(photo);

        assertFalse(a.fileName().equals(b.fileName()));
        assertFalse(Arrays.equals(a.iv(), b.iv()));
    }
}
