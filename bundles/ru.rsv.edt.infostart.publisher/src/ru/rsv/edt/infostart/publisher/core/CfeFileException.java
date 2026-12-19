package ru.rsv.edt.infostart.publisher.core;

/**
 * Выбранный файл не подходит для публикации: отсутствует, пуст, не .cfe и т. п.
 */
public final class CfeFileException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CfeFileException(String message) {
        super(message);
    }

    public CfeFileException(String message, Throwable cause) {
        super(message, cause);
    }
}
