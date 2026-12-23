package ru.rsv.edt.infostart.publisher.core;

/**
 * Взаимодействие с пользователем для {@link PublishCommand}. В EDT реализуется диалогом на SWT,
 * в интеграционных тестах — управляемой заглушкой.
 */
public interface PublishPrompter {

    /** Первое подтверждение отправки файла. false — отмена без запроса к API. */
    boolean confirmPublish(PublishPreparation preparation);

    /**
     * Отдельное подтверждение отправки без открытого YAxUnit-гейта (прогона не было,
     * он устарел или завершился с ошибками). false — отмена без запроса к API.
     */
    boolean confirmWithoutTests(PublishPreparation preparation);

    /** Отдельное подтверждение при совпадении версии с последней успешно опубликованной. */
    boolean confirmRepeatVersion(PublishPreparation preparation);

    /** Показать, почему публикация заблокирована (проверки не пройдены). */
    void showBlocked(PublishPreparation preparation);

    void showSuccess(PublishOutcome outcome);

    void showFailure(PublishOutcome outcome);
}
