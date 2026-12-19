package ru.rsv.edt.infostart.publisher.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;

/**
 * SHA-256-отпечаток исходников и метаданных проекта расширения.
 *
 * <p>В отпечаток входят относительный путь, длина и содержимое каждого учитываемого файла
 * (см. {@link SourceTree}). Служебные файлы Eclipse, каталоги сборки/вывода и .cfe исключены.
 * Отпечаток стабилен между запусками EDT и не зависит от порядка обхода файловой системы.</p>
 */
public final class SourceFingerprint {

    public String compute(Path projectRoot) {
        try {
            List<Path> files = SourceTree.sourceFiles(projectRoot);
            MessageDigest digest = Hashes.newSha256();
            byte[] buffer = new byte[64 * 1024];
            for (Path file : files) {
                String relative = SourceTree.portablePath(projectRoot.relativize(file));
                digest.update(relative.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(Long.toString(Files.size(file)).getBytes(StandardCharsets.US_ASCII));
                digest.update((byte) 0);
                try (InputStream in = Files.newInputStream(file)) {
                    int read;
                    while ((read = in.read(buffer)) >= 0) {
                        if (read > 0) {
                            digest.update(buffer, 0, read);
                        }
                    }
                }
                digest.update((byte) 0);
            }
            return Hashes.toHex(digest.digest());
        } catch (IOException e) {
            throw new FingerprintException("Не удалось вычислить SHA-256-отпечаток исходников проекта: " + e.getMessage(), e);
        }
    }
}
