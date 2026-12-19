package ru.rsv.edt.infostart.publisher.core;

/**
 * Последняя успешно опубликованная версия для цели публикации.
 * Несекретные данные: хранятся в workspace preferences.
 */
public final class LastPublished {

    private String version;
    private long publishedAtEpochMillis;

    public LastPublished() {
        // для Gson
    }

    public LastPublished(String version, long publishedAtEpochMillis) {
        this.version = version;
        this.publishedAtEpochMillis = publishedAtEpochMillis;
    }

    public String getVersion() {
        return version;
    }

    public long getPublishedAtEpochMillis() {
        return publishedAtEpochMillis;
    }

    public LastPublished copy() {
        return new LastPublished(version, publishedAtEpochMillis);
    }
}
