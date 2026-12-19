package ru.rsv.edt.infostart.publisher.core;

/**
 * Результат одного POST-запроса к API Инфостарта. Текст сообщения уже прошёл редактирование
 * секретной ссылки и пригоден для показа пользователю.
 */
public final class PublishResult {

    private final boolean success;
    private final int httpStatus;
    private final String message;

    private PublishResult(boolean success, int httpStatus, String message) {
        this.success = success;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public static PublishResult success(int httpStatus, String message) {
        return new PublishResult(true, httpStatus, message);
    }

    public static PublishResult failure(int httpStatus, String message) {
        return new PublishResult(false, httpStatus, message);
    }

    public boolean isSuccess() {
        return success;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }

    @Override
    public String toString() {
        return "PublishResult[success=" + success + ", http=" + httpStatus + ", message=" + message + "]";
    }
}
