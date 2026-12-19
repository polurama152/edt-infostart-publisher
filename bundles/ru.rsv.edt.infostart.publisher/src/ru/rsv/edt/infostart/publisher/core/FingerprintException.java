package ru.rsv.edt.infostart.publisher.core;

/**
 * Не удалось вычислить SHA-256-отпечаток исходников/метаданных проекта расширения.
 */
public final class FingerprintException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public FingerprintException(String message) {
        super(message);
    }

    public FingerprintException(String message, Throwable cause) {
        super(message, cause);
    }
}
