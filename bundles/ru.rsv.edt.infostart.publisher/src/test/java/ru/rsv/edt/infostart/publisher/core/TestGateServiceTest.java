package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class TestGateServiceTest {

    private static final String PROJECT = "УТ11.ТестовоеРасширение";
    private static final String LAUNCH = "YAxUnit: Расширение";
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-19T12:00:00Z"), ZoneId.of("Europe/Moscow"));

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private InMemoryKeyValueStore kv;
    private TestRunRepository runs;
    private SourceFingerprint fingerprints;
    private TestRunRecorder recorder;
    private AtomicBoolean runnerAvailable;
    private TestGateService gate;
    private Path projectDir;
    private Path moduleFile;

    @Before
    public void setUp() throws Exception {
        kv = new InMemoryKeyValueStore();
        runs = new TestRunRepository(kv);
        fingerprints = new SourceFingerprint();
        recorder = new TestRunRecorder(runs, fingerprints, FIXED_CLOCK);
        runnerAvailable = new AtomicBoolean(true);
        gate = new TestGateService(runs, fingerprints, runnerAvailable::get);
        projectDir = tmp.newFolder("extension").toPath();
        Files.createDirectories(projectDir.resolve("src/CommonModules/МойМодуль"));
        Files.createDirectories(projectDir.resolve("src/Configuration"));
        Files.write(projectDir.resolve("src/Configuration/Configuration.mdo"),
                "<configuration><version>1.0.13.0</version></configuration>".getBytes(StandardCharsets.UTF_8));
        moduleFile = projectDir.resolve("src/CommonModules/МойМодуль/Module.bsl");
        Files.write(moduleFile, "Процедура Тест() КонецПроцедуры".getBytes(StandardCharsets.UTF_8));
    }

    private static TestRunStatistics green() {
        return new TestRunStatistics(3, 1, 0, 0, 0);
    }

    private GateResult recordGreen() {
        recorder.recordFinished(PROJECT, projectDir, LAUNCH, green());
        return gate.evaluate(PROJECT, projectDir, LAUNCH);
    }

    @Test
    public void successfulRunOpensGate() {
        GateResult result = recordGreen();
        assertTrue(result.isOpen());
        assertEquals(GateStatus.OPEN, result.getStatus());
        assertTrue(result.getMessage().contains("пройдено 3"));
        assertTrue(result.getMessage().contains("пропущено 1"));
        assertTrue(result.getMessage().contains("Отпечаток исходников актуален"));
        assertTrue(result.getRun().isSuccessful());
    }

    @Test
    public void noRunClosesGateWithClearMessage() {
        GateResult result = gate.evaluate(PROJECT, projectDir, LAUNCH);
        assertEquals(GateStatus.NO_RUN, result.getStatus());
        assertFalse(result.isOpen());
        assertTrue(result.getMessage().contains("Нет завершённого прогона"));
        assertTrue(result.getMessage().contains(LAUNCH));
    }

    @Test
    public void missingLaunchConfigurationClosesGate() {
        for (String launch : new String[] {null, "", "   "}) {
            GateResult result = gate.evaluate(PROJECT, projectDir, launch);
            assertEquals(GateStatus.LAUNCH_CONFIG_NOT_SET, result.getStatus());
            assertTrue(result.getMessage().contains("Не задана конфигурация запуска YAxUnit"));
        }
    }

    @Test
    public void missingTestRunnerClosesGateEvenAfterSuccessfulRun() {
        recordGreen();
        runnerAvailable.set(false);
        GateResult result = gate.evaluate(PROJECT, projectDir, LAUNCH);
        assertEquals(GateStatus.RUNNER_MISSING, result.getStatus());
        assertFalse(result.isOpen());
        assertTrue(result.getMessage().contains("edt-test-runner"));
        assertTrue(result.getMessage().contains("ru.biatech.edt.junit.testRunListeners"));
    }

    @Test
    public void failedRunClosesGate() {
        recorder.recordFinished(PROJECT, projectDir, LAUNCH, new TestRunStatistics(2, 0, 1, 0, 0));
        GateResult result = gate.evaluate(PROJECT, projectDir, LAUNCH);
        assertEquals(GateStatus.TESTS_FAILED, result.getStatus());
        assertTrue(result.getMessage().contains("не пройдены"));
        assertTrue(result.getMessage().contains("падений 1"));
    }

    @Test
    public void errorRunClosesGate() {
        recorder.recordFinished(PROJECT, projectDir, LAUNCH, new TestRunStatistics(2, 0, 0, 1, 0));
        assertEquals(GateStatus.TESTS_FAILED, gate.evaluate(PROJECT, projectDir, LAUNCH).getStatus());
    }

    @Test
    public void runWithoutTestsClosesGate() {
        recorder.recordFinished(PROJECT, projectDir, LAUNCH, TestRunStatistics.empty());
        GateResult result = gate.evaluate(PROJECT, projectDir, LAUNCH);
        assertEquals(GateStatus.NO_EXECUTED_TESTS, result.getStatus());
        assertTrue(result.getMessage().contains("ни одного теста"));
    }

    @Test
    public void allSkippedRunClosesGate() {
        recorder.recordFinished(PROJECT, projectDir, LAUNCH, new TestRunStatistics(0, 4, 0, 0, 0));
        GateResult result = gate.evaluate(PROJECT, projectDir, LAUNCH);
        assertEquals(GateStatus.NO_EXECUTED_TESTS, result.getStatus());
        assertTrue(result.getMessage().contains("пропущено: 4"));
    }

    @Test
    public void terminatedSessionAlwaysClosesGate() {
        recordGreen();
        recorder.recordTerminated(PROJECT, projectDir, LAUNCH, green());
        GateResult result = gate.evaluate(PROJECT, projectDir, LAUNCH);
        assertEquals(GateStatus.RUN_TERMINATED, result.getStatus());
        assertTrue(result.getMessage().contains("отменён или прерван"));
        assertFalse(runs.get(PROJECT, LAUNCH).isSuccessful());
    }

    @Test
    public void terminatedAfterFailedRunStillClosed() {
        recorder.recordFinished(PROJECT, projectDir, LAUNCH, new TestRunStatistics(1, 0, 1, 0, 0));
        recorder.recordTerminated(PROJECT, projectDir, LAUNCH, new TestRunStatistics(1, 0, 0, 0, 0));
        assertEquals(GateStatus.RUN_TERMINATED, gate.evaluate(PROJECT, projectDir, LAUNCH).getStatus());
    }

    @Test
    public void incompleteRunClosesGate() {
        TestRunRecord record = new TestRunRecord();
        record.projectName = PROJECT;
        record.launchConfiguration = LAUNCH;
        record.completed = false;
        record.terminated = false;
        record.passed = 5;
        record.finishedAtEpochMillis = 1L;
        runs.put(record);
        assertEquals(GateStatus.RUN_INCOMPLETE, gate.evaluate(PROJECT, projectDir, LAUNCH).getStatus());
    }

    @Test
    public void sourceChangeAfterSuccessfulRunClosesGateUntilRerun() throws Exception {
        assertTrue(recordGreen().isOpen());

        Files.write(moduleFile, "Процедура Тест() Сообщить(1); КонецПроцедуры".getBytes(StandardCharsets.UTF_8));
        GateResult stale = gate.evaluate(PROJECT, projectDir, LAUNCH);
        assertEquals(GateStatus.SOURCES_CHANGED, stale.getStatus());
        assertTrue(stale.getMessage().contains("изменились"));
        assertTrue(stale.getMessage().contains("Повторите тесты"));
        assertFalse(stale.isOpen());

        // После повторного успешного прогона гейт снова открыт.
        assertTrue(recordGreen().isOpen());
    }

    @Test
    public void unchangedSourcesKeepGateOpenAcrossEvaluations() {
        assertTrue(recordGreen().isOpen());
        assertTrue(gate.evaluate(PROJECT, projectDir, LAUNCH).isOpen());
        assertTrue(gate.evaluate(PROJECT, projectDir, LAUNCH).isOpen());
    }

    @Test
    public void onlyLastRunOfRequiredConfigurationCounts() {
        recordGreen();
        recorder.recordFinished(PROJECT, projectDir, LAUNCH, new TestRunStatistics(1, 0, 1, 0, 0));
        assertEquals(GateStatus.TESTS_FAILED, gate.evaluate(PROJECT, projectDir, LAUNCH).getStatus());
        recordGreen();
        assertTrue(gate.evaluate(PROJECT, projectDir, LAUNCH).isOpen());
    }

    @Test
    public void launchConfigurationsAreIsolated() {
        recordGreen();
        recorder.recordFinished(PROJECT, projectDir, "Другая конфигурация", new TestRunStatistics(0, 2, 0, 0, 0));
        assertEquals(GateStatus.NO_EXECUTED_TESTS,
                gate.evaluate(PROJECT, projectDir, "Другая конфигурация").getStatus());
        assertEquals(GateStatus.NO_RUN, gate.evaluate(PROJECT, projectDir, "Третья конфигурация").getStatus());
        // Требуемая конфигурация остаётся открытой.
        assertTrue(gate.evaluate(PROJECT, projectDir, LAUNCH).isOpen());
    }

    @Test
    public void excludedFilesAndCfeDoNotInvalidateSuccessfulRun() throws Exception {
        assertTrue(recordGreen().isOpen());
        Files.write(projectDir.resolve(".project"), "<changed/>".getBytes(StandardCharsets.UTF_8));
        Files.write(projectDir.resolve(".classpath"), "<changed/>".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(projectDir.resolve(".settings"));
        Files.write(projectDir.resolve(".settings/x.prefs"), "changed".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(projectDir.resolve("target"));
        Files.write(projectDir.resolve("target/x.class"), "changed".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(projectDir.resolve("bin"));
        Files.write(projectDir.resolve("bin/x.class"), "changed".getBytes(StandardCharsets.UTF_8));
        Files.write(projectDir.resolve("dist.cfe"), "changed-cfe".getBytes(StandardCharsets.UTF_8));
        assertTrue("исключённые файлы не должны закрывать гейт",
                gate.evaluate(PROJECT, projectDir, LAUNCH).isOpen());
    }

    @Test
    public void missingFingerprintAfterSuccessfulRunClosesGate() {
        TestRunRecord record = new TestRunRecord();
        record.projectName = PROJECT;
        record.launchConfiguration = LAUNCH;
        record.completed = true;
        record.passed = 2;
        record.sourceFingerprint = null;
        runs.put(record);
        GateResult result = gate.evaluate(PROJECT, projectDir, LAUNCH);
        assertEquals(GateStatus.FINGERPRINT_ERROR, result.getStatus());
        assertTrue(result.getMessage().contains("отпечаток"));
    }

    @Test
    public void missingProjectDirectoryClosesGateAsFingerprintError() throws Exception {
        recordGreen();
        Path gone = tmp.getRoot().toPath().resolve("removed-project");
        GateResult result = gate.evaluate(PROJECT, gone, LAUNCH);
        assertEquals(GateStatus.FINGERPRINT_ERROR, result.getStatus());
    }

    @Test
    public void stateIsReReadAfterRestart() {
        assertTrue(recordGreen().isOpen());
        // «Перезапуск EDT»: новые объекты над тем же хранилищем preferences.
        TestRunRepository restartedRuns = new TestRunRepository(kv);
        TestGateService restartedGate = new TestGateService(restartedRuns, new SourceFingerprint(),
                runnerAvailable::get);
        assertTrue(restartedGate.evaluate(PROJECT, projectDir, LAUNCH).isOpen());
        TestRunRecord stored = restartedRuns.get(PROJECT, LAUNCH);
        assertEquals(3, stored.passed);
        assertEquals(1, stored.skipped);
        assertEquals(0, stored.failures);
        assertEquals(0, stored.errors);
        assertEquals(FIXED_CLOCK.millis(), stored.finishedAtEpochMillis);
        assertEquals(fingerprints.compute(projectDir), stored.sourceFingerprint);
    }

    @Test
    public void failedRunDoesNotStoreFingerprint() {
        TestRunRecord failed = recorder.recordFinished(PROJECT, projectDir, LAUNCH,
                new TestRunStatistics(1, 0, 1, 0, 0));
        assertFalse(failed.isSuccessful());
        assertEquals(null, failed.sourceFingerprint);
    }

    @Test
    public void testRunRepositoryOverwritesOnlySameProjectAndLaunch() {
        TestRunRepository repo = new TestRunRepository(kv);
        TestRunRecord first = new TestRunRecord();
        first.projectName = "P1";
        first.launchConfiguration = "A";
        first.completed = true;
        first.passed = 1;
        repo.put(first);
        TestRunRecord second = new TestRunRecord();
        second.projectName = "P1";
        second.launchConfiguration = "A";
        second.completed = true;
        second.passed = 2;
        repo.put(second);
        TestRunRecord other = new TestRunRecord();
        other.projectName = "P1";
        other.launchConfiguration = "B";
        other.completed = true;
        other.passed = 7;
        repo.put(other);
        assertEquals(2, repo.get("P1", "A").passed);
        assertEquals(7, repo.get("P1", "B").passed);
        assertEquals(null, repo.get("P2", "A"));
    }

    @Test
    public void corruptTestRunStoreTolerated() {
        kv.put(TestRunRepository.STORE_KEY, "not-json");
        assertEquals(null, new TestRunRepository(kv).get(PROJECT, LAUNCH));
        recorder.recordFinished(PROJECT, projectDir, LAUNCH, green());
        assertTrue(gate.evaluate(PROJECT, projectDir, LAUNCH).isOpen());
    }
}
