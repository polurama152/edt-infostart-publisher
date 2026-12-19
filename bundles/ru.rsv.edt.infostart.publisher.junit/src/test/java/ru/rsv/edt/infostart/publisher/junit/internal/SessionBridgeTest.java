package ru.rsv.edt.infostart.publisher.junit.internal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.IPath;
import org.eclipse.debug.core.ILaunch;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com._1c.g5.v8.dt.core.platform.IV8Project;

import ru.biatech.edt.junit.launcher.lifecycle.LifecycleEvent;
import ru.biatech.edt.junit.model.ITestElement;
import ru.biatech.edt.junit.model.ITestRunSession;
import ru.biatech.edt.junit.model.TestResult;
import ru.rsv.edt.infostart.publisher.core.GateResult;
import ru.rsv.edt.infostart.publisher.core.GateStatus;
import ru.rsv.edt.infostart.publisher.core.KeyValueStore;
import ru.rsv.edt.infostart.publisher.core.SourceFingerprint;
import ru.rsv.edt.infostart.publisher.core.TestGateService;
import ru.rsv.edt.infostart.publisher.core.TestRunRecord;
import ru.rsv.edt.infostart.publisher.core.TestRunRecorder;
import ru.rsv.edt.infostart.publisher.core.TestRunRepository;

/**
 * Тесты моста к edt-test-runner 25.1.0: события жизненного цикла (START/FINISHED/ERROR/CANCELED)
 * и добавление завершённой сессии в SessionsManager (ISessionListener.sessionAdded).
 * Вместо реальной EDT используются тестовые ITestRunSession, IV8Project и IProject.
 */
public class SessionBridgeTest {

    private static final String PROJECT_NAME = "УТ11.ТестовоеРасширение";
    private static final String LAUNCH_NAME = "YAxUnit: Расширение";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T12:00:00Z"), ZoneId.of("Europe/Moscow"));

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private KeyValueStore kv;
    private TestRunRepository runs;
    private SourceFingerprint fingerprints;
    private TestRunRecorder recorder;
    private SessionBridge bridge;
    private Path projectDir;
    private IProject project;
    private IV8Project v8Project;
    private Object launchKey;

    @Before
    public void setUp() throws Exception {
        kv = new MapKeyValueStore();
        runs = new TestRunRepository(kv);
        fingerprints = new SourceFingerprint();
        recorder = new TestRunRecorder(runs, fingerprints, CLOCK);
        bridge = new SessionBridge(recorder);
        launchKey = new Object();
        projectDir = tmp.newFolder("extension").toPath();
        Files.createDirectories(projectDir.resolve("src/Configuration"));
        Files.write(projectDir.resolve("src/Configuration/Configuration.mdo"),
                "<configuration><version>1.0.13.0</version></configuration>".getBytes(StandardCharsets.UTF_8));
        project = fakeProject(PROJECT_NAME, projectDir);
        v8Project = fakeV8Project(project);
    }

    private TestGateService gate(boolean runnerAvailable) {
        return new TestGateService(runs, fingerprints, () -> runnerAvailable);
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == double.class) {
            return 0d;
        }
        if (type == float.class) {
            return 0f;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        if (type == char.class) {
            return '\0';
        }
        return null;
    }

    private static IProject fakeProject(String name, Path location) {
        IPath path = (IPath) Proxy.newProxyInstance(IPath.class.getClassLoader(), new Class<?>[] {IPath.class},
                (proxy, method, args) -> {
                    if ("toOSString".equals(method.getName()) || "toString".equals(method.getName())
                            || "toPortableString".equals(method.getName())) {
                        return location.toString();
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    return defaultValue(method.getReturnType());
                });
        return (IProject) Proxy.newProxyInstance(IProject.class.getClassLoader(), new Class<?>[] {IProject.class},
                (proxy, method, args) -> {
                    if ("getName".equals(method.getName())) {
                        return name;
                    }
                    if ("getLocation".equals(method.getName())) {
                        return path;
                    }
                    if ("toString".equals(method.getName())) {
                        return name;
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    return defaultValue(method.getReturnType());
                });
    }

    private static IV8Project fakeV8Project(IProject project) {
        return (IV8Project) Proxy.newProxyInstance(IV8Project.class.getClassLoader(),
                new Class<?>[] {IV8Project.class}, (proxy, method, args) -> {
                    if ("getProject".equals(method.getName())) {
                        return project;
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    return defaultValue(method.getReturnType());
                });
    }

    private static ITestRunSession greenSession(IV8Project v8) {
        return FakeTree.session(LAUNCH_NAME, v8,
                FakeTree.suite("suite",
                        FakeTree.testCase("ok1", TestResult.OK),
                        FakeTree.testCase("ok2", TestResult.OK),
                        FakeTree.testCase("skipped", TestResult.SKIPPED)));
    }

    private void start(IV8Project v8) {
        bridge.onLifecycle(LifecycleEvent.START, launchKey, LAUNCH_NAME, PROJECT_NAME);
    }

    @Test
    public void liveRunRecordsSuccessfulSessionAndOpensGate() {
        start(v8Project);
        bridge.recordSession(launchKey, greenSession(v8Project));

        TestRunRecord stored = runs.get(PROJECT_NAME, LAUNCH_NAME);
        assertNotNull("результат прогона должен быть сохранён", stored);
        assertEquals(2, stored.passed);
        assertEquals(1, stored.skipped);
        assertEquals(0, stored.failures);
        assertEquals(0, stored.errors);
        assertTrue(stored.completed);
        assertFalse(stored.terminated);
        assertEquals(CLOCK.millis(), stored.finishedAtEpochMillis);
        assertEquals(fingerprints.compute(projectDir), stored.sourceFingerprint);

        GateResult result = gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME);
        assertTrue(result.isOpen());
    }

    @Test
    public void finishedEventAfterRecordedSessionDoesNotOverwriteRealCounters() {
        start(v8Project);
        bridge.recordSession(launchKey, greenSession(v8Project));
        bridge.onLifecycle(LifecycleEvent.FINISHED, launchKey, LAUNCH_NAME, PROJECT_NAME);

        TestRunRecord stored = runs.get(PROJECT_NAME, LAUNCH_NAME);
        assertEquals(2, stored.passed);
        assertEquals(1, stored.skipped);
        assertTrue(gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME).isOpen());
    }

    @Test
    public void sessionAddedBeforeLaunchAssignmentIsResolvedByFinishedEvent() {
        // В 25.1.0 importSession(LifecycleItem) вызывает appendSession (sessionAdded) ДО setLaunch;
        // в этот момент session.getLaunch() == null. Мост откладывает сессию и подбирает её в FINISHED.
        start(v8Project);
        bridge.recordSession(null, greenSession(v8Project));
        assertNull("до FINISHED отложенная сессия ещё не должна учитываться", runs.get(PROJECT_NAME, LAUNCH_NAME));

        bridge.onLifecycle(LifecycleEvent.FINISHED, launchKey, LAUNCH_NAME, PROJECT_NAME);

        TestRunRecord stored = runs.get(PROJECT_NAME, LAUNCH_NAME);
        assertNotNull("отложенная сессия должна быть учтена в FINISHED", stored);
        assertEquals(2, stored.passed);
        assertEquals(1, stored.skipped);
        assertTrue(gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME).isOpen());
    }

    @Test
    public void failedTestClosesGate() {
        start(v8Project);
        bridge.recordSession(launchKey, FakeTree.session(LAUNCH_NAME, v8Project,
                FakeTree.suite("suite",
                        FakeTree.testCase("ok", TestResult.OK),
                        FakeTree.testCase("bad", TestResult.FAILURE))));

        TestRunRecord stored = runs.get(PROJECT_NAME, LAUNCH_NAME);
        assertEquals(1, stored.passed);
        assertEquals(1, stored.failures);
        assertFalse(stored.isSuccessful());
        GateResult result = gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME);
        assertFalse(result.isOpen());
        assertEquals(GateStatus.TESTS_FAILED, result.getStatus());
    }

    @Test
    public void erroredTestClosesGate() {
        start(v8Project);
        bridge.recordSession(launchKey, FakeTree.session(LAUNCH_NAME, v8Project,
                FakeTree.testCase("boom", TestResult.ERROR)));
        GateResult result = gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME);
        assertEquals(GateStatus.TESTS_FAILED, result.getStatus());
    }

    @Test
    public void zeroTestsRunClosesGate() {
        start(v8Project);
        bridge.recordSession(launchKey, FakeTree.session(LAUNCH_NAME, v8Project));
        GateResult result = gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME);
        assertEquals(GateStatus.NO_EXECUTED_TESTS, result.getStatus());
    }

    @Test
    public void allTestsSkippedClosesGate() {
        start(v8Project);
        bridge.recordSession(launchKey, FakeTree.session(LAUNCH_NAME, v8Project,
                FakeTree.testCase("skipped1", TestResult.SKIPPED),
                FakeTree.testCase("skipped2", TestResult.SKIPPED)));
        GateResult result = gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME);
        assertEquals(GateStatus.NO_EXECUTED_TESTS, result.getStatus());
    }

    @Test
    public void canceledRunClosesGate() {
        start(v8Project);
        bridge.recordSession(launchKey, greenSession(v8Project));
        assertTrue(gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME).isOpen());

        bridge.onLifecycle(LifecycleEvent.CANCELED, launchKey, LAUNCH_NAME, PROJECT_NAME);
        GateResult result = gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME);
        assertEquals(GateStatus.RUN_TERMINATED, result.getStatus());
        assertTrue(runs.get(PROJECT_NAME, LAUNCH_NAME).terminated);
    }

    @Test
    public void canceledRunWithoutSessionClosesGate() {
        start(v8Project);
        bridge.onLifecycle(LifecycleEvent.CANCELED, launchKey, LAUNCH_NAME, PROJECT_NAME);
        GateResult result = gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME);
        assertEquals(GateStatus.RUN_TERMINATED, result.getStatus());
    }

    @Test
    public void finishWithErrorWithoutSessionClosesGate() {
        start(v8Project);
        bridge.onLifecycle(LifecycleEvent.FINISHED_WITH_ERROR, launchKey, LAUNCH_NAME, PROJECT_NAME);
        TestRunRecord stored = runs.get(PROJECT_NAME, LAUNCH_NAME);
        assertNotNull(stored);
        assertEquals(1, stored.errors);
        assertFalse(stored.isSuccessful());
        assertEquals(GateStatus.TESTS_FAILED, gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME).getStatus());
    }

    @Test
    public void finishWithoutSessionRecordsNoExecutedTests() {
        start(v8Project);
        bridge.onLifecycle(LifecycleEvent.FINISHED, launchKey, LAUNCH_NAME, PROJECT_NAME);
        GateResult result = gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME);
        assertEquals(GateStatus.NO_EXECUTED_TESTS, result.getStatus());
    }

    @Test
    public void sessionWithoutStartEventIsIgnored() {
        // Например, импорт старого отчёта: гейт не должен открываться по исторической сессии.
        bridge.recordSession(new Object(), greenSession(v8Project));
        assertNull(runs.get(PROJECT_NAME, LAUNCH_NAME));
    }

    @Test
    public void sourceChangeAfterRecordedSuccessClosesGate() throws Exception {
        start(v8Project);
        bridge.recordSession(launchKey, greenSession(v8Project));
        assertTrue(gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME).isOpen());

        Path module = projectDir.resolve("src/CommonModules/Module.bsl");
        Files.createDirectories(module.getParent());
        Files.write(module, "Процедура Изменено() КонецПроцедуры".getBytes(StandardCharsets.UTF_8));

        GateResult result = gate(true).evaluate(PROJECT_NAME, projectDir, LAUNCH_NAME);
        assertEquals(GateStatus.SOURCES_CHANGED, result.getStatus());
    }

    @Test
    public void nameFromLaunchConfigurationIsUsedWhenSessionNameIsGeneric() {
        // edt-test-runner 25.1.0: ITestRunSession.getName() возвращает "Test session";
        // реальное имя конфигурации запуска доступно через Session.getLaunch().
        Object launchConfig = Proxy.newProxyInstance(ILaunchConfiguration.class.getClassLoader(),
                new Class<?>[] {ILaunchConfiguration.class}, (proxy, method, args) -> {
                    if ("getName".equals(method.getName())) {
                        return "YAxUnit: реальная конфигурация";
                    }
                    return defaultValue(method.getReturnType());
                });
        Object launch = Proxy.newProxyInstance(ILaunch.class.getClassLoader(), new Class<?>[] {ILaunch.class},
                (proxy, method, args) -> {
                    if ("getLaunchConfiguration".equals(method.getName())) {
                        return launchConfig;
                    }
                    return defaultValue(method.getReturnType());
                });
        class SessionWithLaunch extends FakeTree.FakeSession {
            SessionWithLaunch() {
                super("Test session", v8Project, new ITestElement[] {FakeTree.testCase("ok", TestResult.OK)});
            }

            public Object getLaunch() {
                return launch;
            }
        }

        start(v8Project);
        bridge.recordSession(launchKey, new SessionWithLaunch());

        assertNull("обобщённое имя не должно использоваться как имя конфигурации",
                runs.get(PROJECT_NAME, "Test session"));
        assertNotNull(runs.get(PROJECT_NAME, "YAxUnit: реальная конфигурация"));
        assertEquals(1, runs.get(PROJECT_NAME, "YAxUnit: реальная конфигурация").passed);
    }
}
