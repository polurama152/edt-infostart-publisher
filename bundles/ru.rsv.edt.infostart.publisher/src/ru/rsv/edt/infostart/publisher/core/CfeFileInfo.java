package ru.rsv.edt.infostart.publisher.core;

import java.nio.file.Path;

/**
 * Проверенный готовый файл .cfe: путь, размер, SHA-256 и время изменения.
 */
public final class CfeFileInfo {

    private final Path path;
    private final long size;
    private final String sha256;
    private final long lastModifiedEpochMillis;

    public CfeFileInfo(Path path, long size, String sha256, long lastModifiedEpochMillis) {
        this.path = path;
        this.size = size;
        this.sha256 = sha256;
        this.lastModifiedEpochMillis = lastModifiedEpochMillis;
    }

    public Path getPath() {
        return path;
    }

    public String getFileName() {
        return path.getFileName().toString();
    }

    public long getSize() {
        return size;
    }

    public String getSha256() {
        return sha256;
    }

    public long getLastModifiedEpochMillis() {
        return lastModifiedEpochMillis;
    }
}
