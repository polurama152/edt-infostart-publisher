package ru.rsv.edt.infostart.publisher.core;

/**
 * Некорректная API-ссылка цели публикации. Текст сообщения не содержит саму ссылку.
 */
public final class InvalidApiUrlException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidApiUrlException(String message) {
        super(message);
    }
}
