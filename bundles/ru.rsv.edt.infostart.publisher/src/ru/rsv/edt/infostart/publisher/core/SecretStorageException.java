package ru.rsv.edt.infostart.publisher.core;

/**
 * Защищённое хранилище Eclipse недоступно или операция с ним не удалась.
 * Текст сообщения никогда не содержит API-ссылку.
 */
public final class SecretStorageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SecretStorageException(String message) {
        super(message);
    }

    public SecretStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
