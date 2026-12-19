package ru.rsv.edt.infostart.publisher.core;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Objects;

/**
 * Сохранение результата завершённой сессии YAxUnit: счётчики, время и SHA-256-отпечаток
 * исходников проекта на момент успешного прогона.
 */
public final class TestRunRecorder {

    private final TestRunRepository repository;
    private final SourceFingerprint fingerprints;
    private final Clock clock;

    public TestRunRecorder(TestRunRepository repository, SourceFingerprint fingerprints, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.fingerprints = Objects.requireNonNull(fingerprints, "fingerprints");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Штатное завершение сессии. Если прогон зелёный, фиксируется отпечаток исходников;
     * при ошибке вычисления отпечатка результат сохраняется без него (гейт останется закрытым).
     */
    public TestRunRecord recordFinished(String projectName, Path projectPath, String launchConfiguration,
            TestRunStatistics statistics) {
        TestRunRecord record = new TestRunRecord();
        record.projectName = projectName;
        record.launchConfiguration = launchConfiguration;
        record.finishedAtEpochMillis = clock.millis();
        record.setStatistics(statistics == null ? TestRunStatistics.empty() : statistics);
        record.completed = true;
        record.terminated = false;
        if (record.isSuccessful()) {
            try {
                record.sourceFingerprint = fingerprints.compute(projectPath);
            } catch (FingerprintException e) {
                record.sourceFingerprint = null;
            }
        }
        repository.put(record);
        return record;
    }

    /**
     * Отмена/терминация сессии всегда закрывает гейт: сохраняется запись terminated,
     * перекрывающая предыдущий успешный результат этой конфигурации.
     */
    public TestRunRecord recordTerminated(String projectName, Path projectPath, String launchConfiguration,
            TestRunStatistics statistics) {
        TestRunRecord record = new TestRunRecord();
        record.projectName = projectName;
        record.launchConfiguration = launchConfiguration;
        record.finishedAtEpochMillis = clock.millis();
        record.setStatistics(statistics == null ? TestRunStatistics.empty() : statistics);
        record.completed = false;
        record.terminated = true;
        record.sourceFingerprint = null;
        repository.put(record);
        return record;
    }
}
