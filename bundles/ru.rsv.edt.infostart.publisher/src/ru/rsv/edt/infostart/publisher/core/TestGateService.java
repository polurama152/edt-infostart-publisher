package ru.rsv.edt.infostart.publisher.core;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * Вычисление состояния YAxUnit-гейта перед публикацией.
 *
 * <p>Гейт открыт только при: заданном тестовом модуле YAxUnit, последнем завершённом
 * (не отменённом) прогоне этого модуля без FAILURE/ERROR, наличии хотя бы одного успешного
 * теста и совпадении SHA-256-отпечатка исходников проекта.</p>
 */
public final class TestGateService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(ZoneId.systemDefault());

    private final TestRunRepository runs;
    private final SourceFingerprint fingerprints;

    public TestGateService(TestRunRepository runs, SourceFingerprint fingerprints) {
        this.runs = Objects.requireNonNull(runs, "runs");
        this.fingerprints = Objects.requireNonNull(fingerprints, "fingerprints");
    }

    public GateResult evaluate(String projectName, Path projectPath, String requiredModule) {
        String module = requiredModule == null ? "" : requiredModule.trim();
        if (module.isEmpty()) {
            return GateResult.closed(GateStatus.LAUNCH_CONFIG_NOT_SET,
                    "Не задан тестовый модуль YAxUnit в настройках проекта «" + projectName
                            + "». Укажите его в свойствах проекта → Infostart Publisher.");
        }
        TestRunRecord run = runs.get(projectName, module);
        if (run == null) {
            return GateResult.closed(GateStatus.NO_RUN,
                    "Нет завершённого прогона YAxUnit для тестового модуля «" + module + "». Запустите тесты.");
        }
        if (run.terminated) {
            return GateResult.closed(GateStatus.RUN_TERMINATED,
                    "Последний прогон YAxUnit для модуля «" + module
                            + "» был отменён или прерван. Запустите тесты повторно.");
        }
        if (!run.completed) {
            return GateResult.closed(GateStatus.RUN_INCOMPLETE,
                    "Последний прогон YAxUnit для модуля «" + module
                            + "» не завершён. Дождитесь окончания тестов или запустите их повторно.");
        }
        if (run.failures > 0 || run.errors > 0) {
            return GateResult.closed(GateStatus.TESTS_FAILED,
                    "Тесты YAxUnit не пройдены: " + run.statistics().summary() + ". Публикация заблокирована.");
        }
        if (run.passed <= 0) {
            return GateResult.closed(GateStatus.NO_EXECUTED_TESTS,
                    "Последний прогон YAxUnit для модуля «" + module
                            + "» не выполнил ни одного теста (пропущено: " + run.skipped
                            + "). Публикация заблокирована.");
        }
        if (run.sourceFingerprint == null || run.sourceFingerprint.isEmpty()) {
            return GateResult.closed(GateStatus.FINGERPRINT_ERROR,
                    "Для успешного прогона не зафиксирован отпечаток исходников проекта. Повторите запуск YAxUnit.");
        }
        String currentFingerprint;
        try {
            currentFingerprint = fingerprints.compute(projectPath);
        } catch (FingerprintException e) {
            return GateResult.closed(GateStatus.FINGERPRINT_ERROR,
                    "Не удалось вычислить отпечаток исходников проекта: " + e.getMessage());
        }
        if (!run.sourceFingerprint.equals(currentFingerprint)) {
            return GateResult.closed(GateStatus.SOURCES_CHANGED,
                    "Исходники или метаданные проекта изменились после успешного прогона YAxUnit. Повторите тесты.");
        }
        String when = DATE_FORMAT.format(Instant.ofEpochMilli(run.finishedAtEpochMillis));
        return GateResult.open(
                "YAxUnit: успешно (" + run.statistics().summary() + "), " + when + ". Отпечаток исходников актуален.",
                run);
    }
}
