package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.core.runtime.IProgressMonitor;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import ru.rsv.edt.infostart.publisher.PublisherServices;

/**
 * Интеграционный тест сценария публикации с mock API (PublicationGateway):
 * успешный путь, отмена, закрытый гейт, неверный файл, ошибка сервера, повтор версии,
 * отсутствие секрета в сообщениях и неизменность файлов проекта.
 */
public class PublishFlowTest {

    private static final String PROJECT = "УТ11.ТестовоеРасширение";
    private static final String TARGET = "Тестовая публикация";
    private static final String SECOND_TARGET = "Вторая цель";
    private static final String LAUNCH = "YAxUnit: Расширение";
    private static final String VERSION = "1.0.13.0";
    private static final String SECRET_URL = "https://api.example.test/update/SECRET-TOKEN-123?token=TOP-SECRET-456";
    private static final String SECOND_SECRET_URL = "https://api.example.test/update/SECOND-TOKEN-789";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T12:00:00Z"), ZoneId.of("Europe/Moscow"));
    private static final long FIXED_TIME = 1_800_000_000_000L;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private Path projectDir;
    private Path cfeFile;
    private Path moduleFile;
    private InMemoryKeyValueStore kv;
    private InMemorySecretStore secrets;
    private RecordingGateway gateway;
    private PublisherServices services;
    private ExtensionProjectInfo info;

    @Before
    public void setUp() throws Exception {
        projectDir = tmp.newFolder("extension").toPath();
        Files.createDirectories(projectDir.resolve("src/Configuration"));
        Files.createDirectories(projectDir.resolve("src/CommonModules/МойМодуль"));
        Files.write(projectDir.resolve("src/Configuration/Configuration.mdo"),
                "<configuration><version>1.0.13.0</version></configuration>".getBytes(StandardCharsets.UTF_8));
        moduleFile = projectDir.resolve("src/CommonModules/МойМодуль/Module.bsl");
        Files.write(moduleFile, "Процедура Тест() КонецПроцедуры".getBytes(StandardCharsets.UTF_8));
        cfeFile = tmp.newFile("my-extension.cfe").toPath();
        Files.write(cfeFile, "CFE-BINARY-CONTENT-123".getBytes(StandardCharsets.UTF_8));
        // Искусственно сделаем .cfe новее исходников, чтобы проверка свежести не влияла на ready
        // в тестах, не посвящённых свежести.
        Files.setLastModifiedTime(cfeFile, FileTime.fromMillis(FIXED_TIME - 10_000));

        kv = new InMemoryKeyValueStore();
        secrets = new InMemorySecretStore();
        gateway = new RecordingGateway();
        services = PublisherServices.create(kv, secrets, CLOCK, gateway);
        info = new ExtensionProjectInfo(null, PROJECT, "Тест_Расширение", VERSION, projectDir);
    }

    private void configureProject() {
        services.settings().addTarget(PROJECT, TARGET, SECRET_URL);
        services.settings().setYaxunitFilter(PROJECT, "Тест_Расширение", LAUNCH);
        services.settings().setCfePath(PROJECT, cfeFile.toString());
        recordGreen();
    }

    private void recordGreen() {
        services.testRunRecorder().recordFinished(PROJECT, projectDir, LAUNCH,
                new TestRunStatistics(3, 1, 0, 0, 0));
    }

    private List<String> projectSnapshot() throws IOException {
        try (Stream<Path> walk = Files.walk(projectDir)) {
            return walk.filter(Files::isRegularFile).sorted(Comparator.naturalOrder())
                    .map(path -> projectDir.relativize(path).toString().replace('\\', '/') + "="
                            + sha256(path))
                    .collect(Collectors.toList());
        }
    }

    private static String sha256(Path path) {
        try {
            return Hashes.sha256Hex(path);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------- prepare / dialog state

    @Test
    public void preparationContainsEverythingForDialog() {
        configureProject();
        PublishPreparation prep = services.coordinator().prepare(info);

        assertTrue(prep.ready);
        assertTrue(prep.blockers.isEmpty());
        assertEquals(PROJECT, prep.projectName);
        assertEquals("Тест_Расширение", prep.extensionName);
        assertEquals(VERSION, prep.version);
        assertEquals(TARGET, prep.targetName);
        assertEquals(List.of(TARGET), prep.targetNames);
        assertEquals(LAUNCH, prep.launchConfiguration);
        assertNotNull(prep.cfeFile);
        assertEquals(cfeFile.toAbsolutePath().normalize(), prep.cfeFile.getPath().toAbsolutePath().normalize());
        assertEquals(22L, prep.cfeFile.getSize());
        assertEquals("https://api.example.test/…", prep.apiUrlMasked);
        assertTrue(prep.gate.isOpen());
        assertFalse(prep.repeatVersion);
        assertNull(prep.staleCfeWarning);
        assertNotNull(prep.gate.getMessage());
    }

    @Test
    public void withoutTargetPreparationIsBlockedWithClearMessage() {
        services.settings().setYaxunitFilter(PROJECT, "Тест_Расширение", LAUNCH);
        services.settings().setCfePath(PROJECT, cfeFile.toString());
        recordGreen();
        PublishPreparation prep = services.coordinator().prepare(info);

        assertFalse(prep.ready);
        assertTrue(prep.blockersText().contains("Не настроена цель публикации"));
        Prompter prompter = new Prompter();
        PublishOutcome outcome = services.publishCommand().run(info, prompter);
        assertEquals(PublishOutcome.Status.BLOCKED, outcome.getStatus());
        assertEquals(1, prompter.blockedCalls);
        assertEquals(0, prompter.confirmPublishCalls);
        assertEquals(0, gateway.calls.size());
    }

    @Test
    public void blockedPreparationListsAllReasons() {
        // Ни цели, ни файла — это блокирующие проверки. Закрытый YAxUnit-гейт блокером не является.
        PublishPreparation prep = services.coordinator().prepare(info);
        assertFalse(prep.ready);
        String text = prep.blockersText();
        assertTrue(text, text.contains("Не настроена цель публикации"));
        assertTrue(text, text.contains("Файл .cfe не выбран"));
        assertFalse(text, text.contains("YAxUnit"));
        assertFalse(prep.gate.isOpen());
    }

    @Test
    public void invalidFileBlocksPublicationWithClearMessage() throws Exception {
        configureProject();
        Files.delete(cfeFile);
        PublishPreparation prep = services.coordinator().prepare(info);
        assertFalse(prep.ready);
        assertTrue(prep.blockersText(), prep.blockersText().contains("не найден"));

        Prompter prompter = new Prompter();
        PublishOutcome outcome = services.publishCommand().run(info, prompter);
        assertEquals(PublishOutcome.Status.BLOCKED, outcome.getStatus());
        assertEquals(0, prompter.confirmPublishCalls);
        assertEquals(0, gateway.calls.size());
    }

    @Test
    public void wrongExtensionBlocksPublication() throws Exception {
        Path wrong = tmp.newFile("not-a-cfe.zip").toPath();
        Files.write(wrong, "zip".getBytes(StandardCharsets.UTF_8));
        configureProject();
        services.settings().setCfePath(PROJECT, wrong.toString());
        PublishPreparation prep = services.coordinator().prepare(info);
        assertFalse(prep.ready);
        assertTrue(prep.blockersText().contains(".cfe"));
        assertEquals(PublishOutcome.Status.BLOCKED, services.publishCommand().run(info, new Prompter()).getStatus());
        assertEquals(0, gateway.calls.size());
    }

    @Test
    public void staleCfeBlocksPublicationUntilRebuiltAfterSources() throws Exception {
        configureProject();
        long newestSource = SourceTree.newestModifiedEpochMillis(projectDir);
        // .cfe старше самого свежего исходника/метаданных.
        Files.setLastModifiedTime(cfeFile, FileTime.fromMillis(newestSource - 10_000));
        PublishPreparation stalePrep = services.coordinator().prepare(info);
        assertFalse("старый .cfe должен блокировать публикацию, а не только предупреждать", stalePrep.ready);
        assertNotNull("старый .cfe должен давать предупреждение", stalePrep.staleCfeWarning);
        assertTrue(stalePrep.staleCfeWarning.contains("старше"));
        assertTrue(stalePrep.blockersText().contains("старше"));
        assertEquals(PublishOutcome.Status.BLOCKED, services.publishCommand().run(info, new Prompter()).getStatus());
        assertEquals("заблокированная публикация не должна обращаться к API", 0, gateway.calls.size());

        // Делаем .cfe новее исходников — предупреждения нет, публикация разрешена.
        Files.setLastModifiedTime(cfeFile, FileTime.fromMillis(newestSource + 10_000));
        PublishPreparation freshPrep = services.coordinator().prepare(info);
        assertTrue(freshPrep.ready);
        assertNull("свежий .cfe не должен давать предупреждение", freshPrep.staleCfeWarning);
    }

    @Test
    public void oldVersionInCfeFileNameBlocksPublicationEvenIfFileIsFreshByMtime() throws Exception {
        configureProject();
        Path oldNamed = tmp.newFile("RSV_Маркетплейсы_1.0.9.0.cfe").toPath();
        Files.write(oldNamed, "OLD-VERSION-CFE".getBytes(StandardCharsets.UTF_8));
        long newestSource = SourceTree.newestModifiedEpochMillis(projectDir);
        Files.setLastModifiedTime(oldNamed, FileTime.fromMillis(newestSource + 10_000));
        services.settings().setCfePath(PROJECT, oldNamed.toString());

        PublishPreparation prep = services.coordinator().prepare(info);
        assertFalse("имя файла с чужой версией должно блокировать публикацию", prep.ready);
        assertTrue(prep.blockersText().contains("1.0.9.0"));
        assertTrue(prep.blockersText().contains("1.0.13.0"));
        assertEquals("к API нельзя обращаться при несовпадении версии файла и проекта", 0, gateway.calls.size());
        assertEquals(PublishOutcome.Status.BLOCKED, services.publishCommand().run(info, new Prompter()).getStatus());
        assertEquals(0, gateway.calls.size());
    }

    @Test
    public void currentVersionInCfeFileNameIsAccepted() throws Exception {
        configureProject();
        Path currentNamed = tmp.newFile("RSV_Маркетплейсы_1.0.13.0.cfe").toPath();
        Files.write(currentNamed, "CURRENT-VERSION-CFE".getBytes(StandardCharsets.UTF_8));
        long newestSource = SourceTree.newestModifiedEpochMillis(projectDir);
        Files.setLastModifiedTime(currentNamed, FileTime.fromMillis(newestSource + 10_000));
        services.settings().setCfePath(PROJECT, currentNamed.toString());

        PublishPreparation prep = services.coordinator().prepare(info);
        assertTrue(prep.ready);
        assertTrue(prep.blockers.isEmpty());
        assertNull(prep.staleCfeWarning);
    }

    @Test
    public void versionFromCfeFileNameIsExtractedOnlyForVersionLikeNames() {
        assertEquals("1.0.13.0", PublishCoordinator.versionFromFileName("RSV_Маркетплейсы_1.0.13.0.cfe"));
        assertEquals("1.0.9.0", PublishCoordinator.versionFromFileName("RSV_Маркетплейсы_1.0.9.0.cfe"));
        assertEquals("1.0.13.0", PublishCoordinator.versionFromFileName("RSV_Маркетплейсы_1.0.13.0 (2).cfe"));
        assertNull(PublishCoordinator.versionFromFileName("my-extension.cfe"));
        assertNull(PublishCoordinator.versionFromFileName("extension-2026-12-20.cfe"));
    }

    @Test
    public void activeTargetIsUsedAndRemovedTargetIsUnavailable() {
        configureProject();
        services.settings().addTarget(PROJECT, SECOND_TARGET, SECOND_SECRET_URL);
        services.settings().setActiveTarget(PROJECT, SECOND_TARGET);
        PublishPreparation prep = services.coordinator().prepare(info);
        assertEquals(SECOND_TARGET, prep.targetName);
        assertEquals("https://api.example.test/…", prep.apiUrlMasked);

        gateway.defaultResponse = PublishResult.success(200, "ok");
        assertEquals(PublishOutcome.Status.SUCCESS, services.publishCommand().run(info, new Prompter()).getStatus());
        assertEquals(SECOND_SECRET_URL, gateway.calls.get(0).apiUrl.toUri().toString());

        services.settings().removeTarget(PROJECT, SECOND_TARGET);
        PublishPreparation afterRemoval = services.coordinator().prepare(info);
        assertEquals(TARGET, afterRemoval.targetName);
        assertEquals(1, afterRemoval.targetNames.size());
        assertFalse(afterRemoval.targetNames.contains(SECOND_TARGET));
    }

    @Test
    public void sourceChangeClosesGateButPublishRequiresConfirmation() throws Exception {
        configureProject();
        Files.write(moduleFile, "Процедура Тест() Сообщить(1); КонецПроцедуры".getBytes(StandardCharsets.UTF_8));

        PublishPreparation prep = services.coordinator().prepare(info);
        assertTrue("закрытый гейт не должен блокировать публикацию", prep.ready);
        assertFalse(prep.gate.isOpen());

        gateway.defaultResponse = PublishResult.success(200, "ok");
        Prompter decline = new Prompter();
        decline.confirmWithoutTests = false;
        PublishOutcome declined = services.publishCommand().run(info, decline);
        assertEquals(PublishOutcome.Status.CANCELLED, declined.getStatus());
        assertEquals(1, decline.confirmPublishCalls);
        assertEquals(1, decline.confirmWithoutTestsCalls);
        assertEquals(0, gateway.calls.size());

        Prompter accept = new Prompter();
        PublishOutcome accepted = services.publishCommand().run(info, accept);
        assertEquals(PublishOutcome.Status.SUCCESS, accepted.getStatus());
        assertEquals(1, accept.confirmWithoutTestsCalls);
        assertEquals(1, gateway.calls.size());
    }

    @Test
    public void publishWithoutConfiguredTestsRequiresConfirmation() {
        services.settings().addTarget(PROJECT, TARGET, SECRET_URL);
        services.settings().setCfePath(PROJECT, cfeFile.toString());
        // Тестовый модуль не задан, прогона нет: гейт закрыт, но публикация не заблокирована.
        gateway.defaultResponse = PublishResult.success(200, "ok");
        PublishPreparation prep = services.coordinator().prepare(info);
        assertTrue(prep.ready);
        assertFalse(prep.gate.isOpen());

        Prompter decline = new Prompter();
        decline.confirmWithoutTests = false;
        assertEquals(PublishOutcome.Status.CANCELLED,
                services.publishCommand().run(info, decline).getStatus());
        assertEquals(0, gateway.calls.size());

        Prompter accept = new Prompter();
        PublishOutcome outcome = services.publishCommand().run(info, accept);
        assertEquals(PublishOutcome.Status.SUCCESS, outcome.getStatus());
        assertEquals(1, accept.confirmWithoutTestsCalls);
        assertEquals(1, gateway.calls.size());
    }

    @Test
    public void notSynchronizedInfobaseBlocksPublishAndMentionsSyncButtonAndYAxUnit() throws Exception {
        StubSyncService sync = new StubSyncService();
        sync.info = InfobaseSyncInfo.notSynchronized("УТ11", "NOT_EQUAL");
        services = PublisherServices.create(kv, secrets, CLOCK, gateway, sync);
        configureProject();

        PublishPreparation prep = services.coordinator().prepare(info);
        assertFalse(prep.ready);
        assertTrue(prep.infobaseSync.isNotSynchronized());
        String text = prep.blockersText();
        assertTrue(text, text.contains("УТ11"));
        assertTrue(text, text.contains("не синхронизирована"));
        assertTrue(text, text.contains("Синхронизировать ИБ"));
        assertTrue(text, text.contains("Прогнать YAxUnit"));
        assertEquals(PublishOutcome.Status.BLOCKED,
                services.publishCommand().run(info, new Prompter()).getStatus());
        assertEquals(0, gateway.calls.size());

        // Синхронизация снимает блокер, после чего публикация снова доступна.
        services.infobaseSyncService().synchronize(info, null);
        assertEquals(1, sync.syncCalls);
        assertTrue(services.coordinator().prepare(info).ready);
    }

    // ---------------------------------------------------------------- successful path / cancel

    @Test
    public void successfulPathPostsSelectedFileOnceAndStoresVersion() throws Exception {
        configureProject();
        List<String> before = projectSnapshot();
        String cfeBefore = sha256(cfeFile);
        gateway.defaultResponse = PublishResult.success(200, "Файл принят");

        Prompter prompter = new Prompter();
        PublishOutcome outcome = services.publishCommand().run(info, prompter);

        assertEquals(PublishOutcome.Status.SUCCESS, outcome.getStatus());
        assertEquals(1, prompter.confirmPublishCalls);
        assertEquals("новая версия не требует повторного подтверждения", 0, prompter.confirmRepeatCalls);
        assertEquals(1, prompter.successCalls);
        assertEquals(0, prompter.failureCalls);
        assertEquals(0, prompter.blockedCalls);
        assertEquals(1, gateway.calls.size());
        RecordingGateway.Call call = gateway.calls.get(0);
        assertEquals(VERSION, call.version);
        assertEquals(cfeFile.toAbsolutePath().normalize(), call.file.toAbsolutePath().normalize());
        assertEquals(SECRET_URL, call.apiUrl.toUri().toString());

        LastPublished last = services.settings().getLastPublished(PROJECT, TARGET);
        assertNotNull(last);
        assertEquals(VERSION, last.getVersion());
        assertEquals(CLOCK.millis(), last.getPublishedAtEpochMillis());
        assertTrue(outcome.getMessage().contains(VERSION));
        assertTrue(outcome.getMessage().contains(TARGET));

        // Плагин отправляет только выбранный файл и не меняет исходники/.cfe.
        assertEquals("файл .cfe не должен изменяться", cfeBefore, sha256(cfeFile));
        assertEquals("исходники проекта не должны изменяться", before, projectSnapshot());
        assertFalse(outcome.getMessage().contains("SECRET-TOKEN-123"));
        assertFalse(outcome.getMessage().contains("TOP-SECRET-456"));
    }

    @Test
    public void cancelAtFirstConfirmationSendsNothing() {
        configureProject();
        Prompter prompter = new Prompter();
        prompter.confirmPublish = false;

        PublishOutcome outcome = services.publishCommand().run(info, prompter);

        assertEquals(PublishOutcome.Status.CANCELLED, outcome.getStatus());
        assertEquals(1, prompter.confirmPublishCalls);
        assertEquals(0, prompter.confirmRepeatCalls);
        assertEquals(0, prompter.successCalls);
        assertEquals(0, prompter.failureCalls);
        assertEquals(0, gateway.calls.size());
        assertNull(services.settings().getLastPublished(PROJECT, TARGET));
    }

    // ---------------------------------------------------------------- repeat version

    @Test
    public void repeatVersionRequiresSeparateConfirmation() {
        configureProject();
        gateway.defaultResponse = PublishResult.success(200, "ok");
        PublishOutcome first = services.publishCommand().run(info, new Prompter());
        assertEquals(PublishOutcome.Status.SUCCESS, first.getStatus());
        assertEquals(1, gateway.calls.size());
        LastPublished afterFirst = services.settings().getLastPublished(PROJECT, TARGET);

        // Повтор той же версии: подготовка видит совпадение.
        PublishPreparation prep = services.coordinator().prepare(info);
        assertTrue(prep.repeatVersion);
        assertNotNull(prep.lastPublished);

        // Отмена отдельного подтверждения — запроса нет, отметка не меняется.
        Prompter decline = new Prompter();
        decline.confirmRepeat = false;
        PublishOutcome cancelled = services.publishCommand().run(info, decline);
        assertEquals(PublishOutcome.Status.CANCELLED, cancelled.getStatus());
        assertEquals(1, decline.confirmPublishCalls);
        assertEquals(1, decline.confirmRepeatCalls);
        assertEquals("повторного запроса при отказе быть не должно", 1, gateway.calls.size());
        assertEquals(afterFirst.getPublishedAtEpochMillis(),
                services.settings().getLastPublished(PROJECT, TARGET).getPublishedAtEpochMillis());

        // Согласие на повтор — второй запрос и обновление времени.
        Prompter confirm = new Prompter();
        confirm.confirmRepeat = true;
        gateway.defaultResponse = PublishResult.success(200, "ok-repeat");
        PublishOutcome repeated = services.publishCommand().run(info, confirm);
        assertEquals(PublishOutcome.Status.SUCCESS, repeated.getStatus());
        assertEquals(1, confirm.confirmRepeatCalls);
        assertEquals(2, gateway.calls.size());
        assertEquals(1, confirm.successCalls);
    }

    @Test
    public void directPublishWithoutRepeatConfirmationDoesNotSend() {
        configureProject();
        gateway.defaultResponse = PublishResult.success(200, "ok");
        services.coordinator().publish(info, true);
        assertEquals(1, gateway.calls.size());

        PublishOutcome outcome = services.coordinator().publish(info, false);
        assertEquals(PublishOutcome.Status.REPEAT_CONFIRMATION_REQUIRED, outcome.getStatus());
        assertEquals(1, gateway.calls.size());
    }

    @Test
    public void newVersionDoesNotRequireRepeatConfirmation() {
        configureProject();
        services.settings().recordPublished(PROJECT, TARGET, "1.0.12.0", 123L);
        PublishPreparation prep = services.coordinator().prepare(info);
        assertFalse(prep.repeatVersion);
        assertEquals("1.0.12.0", prep.lastPublished.getVersion());

        Prompter prompter = new Prompter();
        gateway.defaultResponse = PublishResult.success(200, "ok");
        PublishOutcome outcome = services.publishCommand().run(info, prompter);
        assertEquals(PublishOutcome.Status.SUCCESS, outcome.getStatus());
        assertEquals(0, prompter.confirmRepeatCalls);
        assertEquals(1, gateway.calls.size());
    }

    // ---------------------------------------------------------------- API failures

    @Test
    public void serverErrorShowsFailureAndDoesNotStoreVersion() {
        configureProject();
        gateway.defaultResponse = PublishResult.failure(500, "API Инфостарта вернул HTTP 500. Внутренняя ошибка");

        Prompter prompter = new Prompter();
        PublishOutcome outcome = services.publishCommand().run(info, prompter);

        assertEquals(PublishOutcome.Status.FAILURE, outcome.getStatus());
        assertEquals(1, gateway.calls.size());
        assertEquals(1, prompter.failureCalls);
        assertEquals(0, prompter.successCalls);
        assertTrue(prompter.lastFailure.contains("HTTP 500"));
        assertNull("версия не должна считаться опубликованной", services.settings().getLastPublished(PROJECT, TARGET));
    }

    @Test
    public void falseSuccessIsFailureAndVersionIsNotStored() {
        configureProject();
        gateway.defaultResponse = PublishResult.failure(200, "API Инфостарта сообщил об ошибке публикации (SUCCESS не равен true).");
        Prompter prompter = new Prompter();
        PublishOutcome outcome = services.publishCommand().run(info, prompter);
        assertEquals(PublishOutcome.Status.FAILURE, outcome.getStatus());
        assertEquals(1, prompter.failureCalls);
        assertNull(services.settings().getLastPublished(PROJECT, TARGET));
        assertEquals(1, gateway.calls.size());
    }

    @Test
    public void failureAfterEarlierSuccessKeepsPreviousLastVersion() {
        configureProject();
        gateway.defaultResponse = PublishResult.success(200, "ok");
        services.coordinator().publish(info, true);
        LastPublished previous = services.settings().getLastPublished(PROJECT, TARGET);

        // Меняем версию проекта на новую, но API отвечает ошибкой.
        ExtensionProjectInfo newer = new ExtensionProjectInfo(null, PROJECT, "Тест_Расширение", "1.0.14.0", projectDir);
        gateway.defaultResponse = PublishResult.failure(502, "HTTP 502");
        PublishOutcome outcome = services.coordinator().publish(newer, true);

        assertEquals(PublishOutcome.Status.FAILURE, outcome.getStatus());
        LastPublished after = services.settings().getLastPublished(PROJECT, TARGET);
        assertEquals("ошибочная публикация не должна затирать последнюю успешную версию", previous.getVersion(), after.getVersion());
        assertEquals(previous.getPublishedAtEpochMillis(), after.getPublishedAtEpochMillis());
    }

    // ---------------------------------------------------------------- secret leaks

    @Test
    public void secretIsRedactedFromApiErrorMessageShownToUser() {
        configureProject();
        gateway.defaultResponse = PublishResult.failure(500,
                "Ошибка сервера: " + SECRET_URL + " и токен TOP-SECRET-456 отклонены");

        Prompter prompter = new Prompter();
        PublishOutcome outcome = services.publishCommand().run(info, prompter);

        assertEquals(PublishOutcome.Status.FAILURE, outcome.getStatus());
        for (String text : new String[] {outcome.getMessage(), prompter.lastFailure,
                outcome.getApiResult().getMessage()}) {
            assertFalse(text, text.contains(SECRET_URL));
            assertFalse(text, text.contains("SECRET-TOKEN-123"));
            assertFalse(text, text.contains("TOP-SECRET-456"));
        }
        String preferences = kv.allText();
        assertFalse(preferences.contains("SECRET-TOKEN-123"));
        assertFalse(preferences.contains("TOP-SECRET-456"));
        assertFalse(preferences.contains("api.example.test"));
    }

    @Test
    public void successfulFlowLeavesNoSecretInPreferencesOrMessages() {
        configureProject();
        gateway.defaultResponse = PublishResult.success(200, "ok");
        Prompter prompter = new Prompter();
        services.publishCommand().run(info, prompter);
        String preferences = kv.allText();
        assertFalse(preferences.contains("SECRET-TOKEN-123"));
        assertFalse(preferences.contains("TOP-SECRET-456"));
        assertFalse(preferences.contains("api.example.test"));
        assertFalse(preferences.contains(SECRET_URL));
        assertFalse(prompter.lastSuccess.contains("SECRET"));
        assertTrue(secrets.contains(PROJECT, TARGET));
    }

    // ---------------------------------------------------------------- helpers

    private static final class RecordingGateway implements PublicationGateway {
        final List<Call> calls = new ArrayList<>();
        final Deque<PublishResult> responses = new ArrayDeque<>();
        PublishResult defaultResponse = PublishResult.success(200, "ok");

        @Override
        public PublishResult publish(ApiUrl apiUrl, String version, Path cfeFile) {
            calls.add(new Call(apiUrl, version, cfeFile));
            return responses.isEmpty() ? defaultResponse : responses.poll();
        }

        static final class Call {
            final ApiUrl apiUrl;
            final String version;
            final Path file;

            Call(ApiUrl apiUrl, String version, Path file) {
                this.apiUrl = apiUrl;
                this.version = version;
                this.file = file;
            }
        }
    }

    private static final class StubSyncService implements InfobaseSyncService {
        InfobaseSyncInfo info = InfobaseSyncInfo.unknown("тест");
        int syncCalls;

        @Override
        public InfobaseSyncInfo check(ExtensionProjectInfo projectInfo) {
            return info;
        }

        @Override
        public void synchronize(ExtensionProjectInfo projectInfo, IProgressMonitor monitor) {
            syncCalls++;
            info = InfobaseSyncInfo.synchronizedState(info.infobaseName, "EQUAL");
        }
    }

    private static final class Prompter implements PublishPrompter {
        boolean confirmPublish = true;
        boolean confirmWithoutTests = true;
        boolean confirmRepeat = true;
        int confirmPublishCalls;
        int confirmWithoutTestsCalls;
        int confirmRepeatCalls;
        int blockedCalls;
        int successCalls;
        int failureCalls;
        String lastBlocked = "";
        String lastSuccess = "";
        String lastFailure = "";

        @Override
        public boolean confirmPublish(PublishPreparation preparation) {
            confirmPublishCalls++;
            return confirmPublish;
        }

        @Override
        public boolean confirmWithoutTests(PublishPreparation preparation) {
            confirmWithoutTestsCalls++;
            return confirmWithoutTests;
        }

        @Override
        public boolean confirmRepeatVersion(PublishPreparation preparation) {
            confirmRepeatCalls++;
            return confirmRepeat;
        }

        @Override
        public void showBlocked(PublishPreparation preparation) {
            blockedCalls++;
            lastBlocked = preparation.blockersText();
        }

        @Override
        public void showSuccess(PublishOutcome outcome) {
            successCalls++;
            lastSuccess = outcome.getMessage();
        }

        @Override
        public void showFailure(PublishOutcome outcome) {
            failureCalls++;
            lastFailure = outcome.getMessage();
        }
    }
}
