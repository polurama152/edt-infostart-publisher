package ru.rsv.edt.infostart.publisher.core;

/**
 * Результат проверки синхронизации привязанной информационной базы с проектом расширения.
 */
public final class InfobaseSyncInfo {

    public enum Status {
        SYNCHRONIZED,
        NOT_SYNCHRONIZED,
        UNKNOWN
    }

    public final Status status;
    public final String infobaseName;
    public final String stateText;
    public final String detail;

    private InfobaseSyncInfo(Status status, String infobaseName, String stateText, String detail) {
        this.status = status == null ? Status.UNKNOWN : status;
        this.infobaseName = infobaseName;
        this.stateText = stateText;
        this.detail = detail;
    }

    public static InfobaseSyncInfo synchronizedState(String infobaseName, String stateText) {
        return new InfobaseSyncInfo(Status.SYNCHRONIZED, infobaseName, stateText, null);
    }

    public static InfobaseSyncInfo notSynchronized(String infobaseName, String stateText) {
        return new InfobaseSyncInfo(Status.NOT_SYNCHRONIZED, infobaseName, stateText, null);
    }

    public static InfobaseSyncInfo unknown(String detail) {
        return new InfobaseSyncInfo(Status.UNKNOWN, null, null, detail);
    }

    public boolean isSynchronized() {
        return status == Status.SYNCHRONIZED;
    }

    public boolean isNotSynchronized() {
        return status == Status.NOT_SYNCHRONIZED;
    }

    /** Текст блокера для диалога публикации. */
    public String notSynchronizedMessage() {
        String base = infobaseName == null || infobaseName.trim().isEmpty()
                ? "Информационная база"
                : "Информационная база «" + infobaseName + "»";
        return base + " не синхронизирована с проектом (состояние: "
                + (stateText == null || stateText.trim().isEmpty() ? "неизвестно" : stateText) + "). "
                + "Нажмите «Синхронизировать ИБ» или «Прогнать YAxUnit» — он также обновляет "
                + "информационную базу из проекта.";
    }
}
