package ru.rsv.edt.infostart.publisher.core;

/**
 * Сохранённый итог последнего прогона YAxUnit для пары «проект — конфигурация запуска».
 * Не содержит ссылок на сессию/модель тест-раннера и сериализуется в workspace preferences.
 */
public final class TestRunRecord {

    public String projectName;
    public String launchConfiguration;
    public long finishedAtEpochMillis;
    public int passed;
    public int skipped;
    public int failures;
    public int errors;
    public int notRun;
    /** true, если сессия завершилась штатно через sessionFinished. */
    public boolean completed;
    /** true, если сессия была отменена/терминирована (sessionTerminated). */
    public boolean terminated;
    /** SHA-256 исходников на момент успешного завершения; null, если не вычислялся/не удалось. */
    public String sourceFingerprint;

    public TestRunRecord() {
        // для Gson
    }

    public TestRunStatistics statistics() {
        return new TestRunStatistics(passed, skipped, failures, errors, notRun);
    }

    void setStatistics(TestRunStatistics statistics) {
        this.passed = statistics.passed;
        this.skipped = statistics.skipped;
        this.failures = statistics.failures;
        this.errors = statistics.errors;
        this.notRun = statistics.notRun;
    }

    /** Итог прогона успешен: завершён, не отменён, без FAILURE/ERROR и есть успешные тесты. */
    public boolean isSuccessful() {
        return completed && !terminated && failures == 0 && errors == 0 && passed > 0;
    }
}
