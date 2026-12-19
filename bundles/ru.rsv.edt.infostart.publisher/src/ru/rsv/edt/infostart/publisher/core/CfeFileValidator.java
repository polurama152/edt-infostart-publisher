package ru.rsv.edt.infostart.publisher.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Проверка готового .cfe, выбранного пользователем. Сборка/экспорт не запускаются.
 */
public final class CfeFileValidator {

    /**
     * @throws CfeFileException если файл отсутствует, не является обычным файлом,
     *         не имеет расширения .cfe, пуст или не читается
     */
    public CfeFileInfo validate(Path rawPath) {
        if (rawPath == null) {
            throw new CfeFileException("Файл .cfe не выбран.");
        }
        Path path;
        try {
            path = rawPath.toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            throw new CfeFileException("Некорректный путь к файлу .cfe.");
        }
        String name = path.getFileName() == null ? "" : path.getFileName().toString();
        if (!Files.exists(path)) {
            throw new CfeFileException("Файл .cfe не найден: " + name);
        }
        if (!Files.isRegularFile(path)) {
            throw new CfeFileException("Указанный путь не является файлом: " + name);
        }
        if (!name.toLowerCase(Locale.ROOT).endsWith(".cfe")) {
            throw new CfeFileException("Файл должен иметь расширение .cfe: " + name);
        }
        long size;
        long lastModified;
        try {
            size = Files.size(path);
            lastModified = Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            throw new CfeFileException("Не удалось прочитать файл .cfe: " + name);
        }
        if (size <= 0) {
            throw new CfeFileException("Файл .cfe пуст: " + name);
        }
        String sha256;
        try {
            sha256 = Hashes.sha256Hex(path);
        } catch (IOException e) {
            throw new CfeFileException("Не удалось вычислить SHA-256 файла .cfe: " + name);
        }
        return new CfeFileInfo(path, size, sha256, lastModified);
    }

    /** Валидация пути, сохранённого в настройках в виде строки. */
    public CfeFileInfo validate(String pathText) {
        if (pathText == null || pathText.trim().isEmpty()) {
            throw new CfeFileException("Файл .cfe не выбран.");
        }
        try {
            return validate(Path.of(pathText.trim()));
        } catch (InvalidPathException e) {
            throw new CfeFileException("Некорректный путь к файлу .cfe.");
        }
    }
}
