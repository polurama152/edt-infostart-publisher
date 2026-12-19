package ru.rsv.edt.infostart.publisher.core;

/**
 * Итог команды публикации: успех, ошибка API, блокировка проверками или отмена пользователем.
 */
public final class PublishOutcome {

    public enum Status {
        SUCCESS,
        FAILURE,
        BLOCKED,
        CANCELLED,
        REPEAT_CONFIRMATION_REQUIRED
    }

    private final Status status;
    private final String message;
    private final PublishPreparation preparation;
    private final PublishResult apiResult;

    private PublishOutcome(Status status, String message, PublishPreparation preparation, PublishResult apiResult) {
        this.status = status;
        this.message = message == null ? "" : message;
        this.preparation = preparation;
        this.apiResult = apiResult;
    }

    public static PublishOutcome success(PublishPreparation preparation, PublishResult apiResult, String message) {
        return new PublishOutcome(Status.SUCCESS, message, preparation, apiResult);
    }

    public static PublishOutcome failure(PublishPreparation preparation, PublishResult apiResult, String message) {
        return new PublishOutcome(Status.FAILURE, message, preparation, apiResult);
    }

    public static PublishOutcome blocked(PublishPreparation preparation) {
        return new PublishOutcome(Status.BLOCKED,
                preparation == null ? "Публикация заблокирована проверками." : preparation.blockersText(),
                preparation, null);
    }

    public static PublishOutcome cancelled(PublishPreparation preparation, String message) {
        return new PublishOutcome(Status.CANCELLED, message, preparation, null);
    }

    public static PublishOutcome repeatConfirmationRequired(PublishPreparation preparation) {
        return new PublishOutcome(Status.REPEAT_CONFIRMATION_REQUIRED,
                "Версия " + (preparation == null ? "" : preparation.version)
                        + " уже успешно публиковалась для этой цели. Требуется отдельное подтверждение повторной публикации.",
                preparation, null);
    }

    public Status getStatus() {
        return status;
    }

    public boolean isSuccess() {
        return status == Status.SUCCESS;
    }

    public String getMessage() {
        return message;
    }

    public PublishPreparation getPreparation() {
        return preparation;
    }

    public PublishResult getApiResult() {
        return apiResult;
    }
}
