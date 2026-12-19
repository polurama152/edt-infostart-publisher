package ru.rsv.edt.infostart.publisher.core;

/**
 * Причина состояния YAxUnit-гейта публикации.
 */
public enum GateStatus {
    /** Публикация разрешена: есть свежий успешный прогон требуемой конфигурации. */
    OPEN,
    /** edt-test-runner или наш интеграционный fragment недоступны. */
    RUNNER_MISSING,
    /** В настройках проекта не указана конфигурация запуска YAxUnit. */
    LAUNCH_CONFIG_NOT_SET,
    /** Для требуемой конфигурации ещё нет сохранённого результата. */
    NO_RUN,
    /** Последний прогон был отменён/терминирован. */
    RUN_TERMINATED,
    /** Сессия не завершилась штатно (нет sessionFinished). */
    RUN_INCOMPLETE,
    /** В последнем прогоне есть FAILURE/ERROR. */
    TESTS_FAILED,
    /** В последнем прогоне нет ни одного успешно выполненного теста. */
    NO_EXECUTED_TESTS,
    /** Исходники/метаданные проекта изменились после успешного прогона. */
    SOURCES_CHANGED,
    /** Не удалось вычислить отпечаток исходников. */
    FINGERPRINT_ERROR
}
