package ru.rsv.edt.infostart.publisher.core;

/**
 * Счётчики тестов завершённого прогона YAxUnit (без ссылок на объекты сессии).
 */
public final class TestRunStatistics {

    public final int passed;
    public final int skipped;
    public final int failures;
    public final int errors;
    public final int notRun;

    public TestRunStatistics(int passed, int skipped, int failures, int errors, int notRun) {
        this.passed = Math.max(0, passed);
        this.skipped = Math.max(0, skipped);
        this.failures = Math.max(0, failures);
        this.errors = Math.max(0, errors);
        this.notRun = Math.max(0, notRun);
    }

    public static TestRunStatistics empty() {
        return new TestRunStatistics(0, 0, 0, 0, 0);
    }

    /** Всего тестовых случаев в дереве. */
    public int total() {
        return passed + skipped + failures + errors + notRun;
    }

    /** Выполненные (не SKIPPED) тесты: успешные, с падением или ошибкой. */
    public int executed() {
        return passed + failures + errors;
    }

    /** Условие зелёного прогона по счётчикам: нет падений/ошибок и есть хотя бы один успешный тест. */
    public boolean isSuccessful() {
        return failures == 0 && errors == 0 && passed > 0;
    }

    public String summary() {
        return "пройдено " + passed + ", пропущено " + skipped + ", падений " + failures + ", ошибок " + errors
                + (notRun > 0 ? ", не выполнено " + notRun : "");
    }
}
