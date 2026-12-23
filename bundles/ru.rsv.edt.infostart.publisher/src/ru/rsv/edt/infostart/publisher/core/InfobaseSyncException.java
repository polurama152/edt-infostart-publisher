package ru.rsv.edt.infostart.publisher.core;

/** Ошибка обновления информационной базы из проекта. */
public class InfobaseSyncException extends Exception {

    private static final long serialVersionUID = 1L;

    public InfobaseSyncException(String message) {
        super(message);
    }

    public InfobaseSyncException(String message, Throwable cause) {
        super(message, cause);
    }
}
