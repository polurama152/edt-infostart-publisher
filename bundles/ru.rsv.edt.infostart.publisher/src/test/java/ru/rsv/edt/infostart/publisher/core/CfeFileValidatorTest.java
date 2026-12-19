package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class CfeFileValidatorTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private final CfeFileValidator validator = new CfeFileValidator();

    @Test
    public void validFileReturnsSizeAndControlSha256() throws Exception {
        Path file = tmp.newFile("Расширение.cfe").toPath();
        Files.write(file, "abc".getBytes(StandardCharsets.UTF_8));

        CfeFileInfo info = validator.validate(file);

        assertEquals(3L, info.getSize());
        // Контрольное значение SHA-256 для строки "abc" (FIPS 180-4).
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", info.getSha256());
        assertEquals("Расширение.cfe", info.getFileName());
        assertTrue(info.getPath().isAbsolute());
    }

    @Test
    public void extensionIsCaseInsensitiveAndPathAccepted() throws Exception {
        Path file = tmp.newFile("BUILD.CFE").toPath();
        Files.write(file, new byte[] {1, 2, 3});
        CfeFileInfo info = validator.validate(file.toAbsolutePath().toString());
        assertEquals(3L, info.getSize());
    }

    @Test
    public void missingFileRejected() throws Exception {
        Path file = tmp.getRoot().toPath().resolve("нет.cfe");
        try {
            validator.validate(file);
            fail();
        } catch (CfeFileException e) {
            assertTrue(e.getMessage().contains("не найден"));
        }
    }

    @Test
    public void emptyFileRejected() throws Exception {
        Path file = tmp.newFile("пустой.cfe").toPath();
        try {
            validator.validate(file);
            fail();
        } catch (CfeFileException e) {
            assertTrue(e.getMessage().contains("пуст"));
        }
    }

    @Test
    public void wrongExtensionRejected() throws Exception {
        Path file = tmp.newFile("файл.zip").toPath();
        Files.write(file, new byte[] {1});
        try {
            validator.validate(file);
            fail();
        } catch (CfeFileException e) {
            assertTrue(e.getMessage().contains(".cfe"));
        }
    }

    @Test
    public void directoryRejected() throws Exception {
        Path dir = tmp.newFolder("папка.cfe").toPath();
        try {
            validator.validate(dir);
            fail();
        } catch (CfeFileException e) {
            assertTrue(e.getMessage().contains("не является файлом"));
        }
    }

    @Test
    public void blankOrMissingPathRejected() {
        for (String path : new String[] {null, "", "   "}) {
            try {
                validator.validate(path);
                fail();
            } catch (CfeFileException e) {
                assertTrue(e.getMessage().contains("не выбран"));
            }
        }
        try {
            validator.validate((Path) null);
            fail();
        } catch (CfeFileException e) {
            assertTrue(e.getMessage().contains("не выбран"));
        }
    }

    @Test
    public void sha256DiffersForDifferentContent() throws Exception {
        Path first = tmp.newFile("first.cfe").toPath();
        Path second = tmp.newFile("second.cfe").toPath();
        Files.write(first, "one".getBytes(StandardCharsets.UTF_8));
        Files.write(second, "two".getBytes(StandardCharsets.UTF_8));
        CfeFileInfo a = validator.validate(first);
        CfeFileInfo b = validator.validate(second);
        assertEquals(64, a.getSha256().length());
        assertFalse(a.getSha256().equals(b.getSha256()));
    }

    @Test
    public void lastModifiedIsReported() throws Exception {
        Path file = tmp.newFile("time.cfe").toPath();
        Files.write(file, new byte[] {5});
        long time = 1_600_000_000_000L;
        Files.setLastModifiedTime(file, FileTime.fromMillis(time));
        assertEquals(time, validator.validate(file).getLastModifiedEpochMillis());
    }
}
