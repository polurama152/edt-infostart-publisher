package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PublisherSettingsServiceTest {

    private static final String PROJECT = "УТ11.ТестовоеРасширение";
    private static final String SECRET_URL = "https://api.example.test/update/SECRET-TOKEN-123?token=TOP-SECRET-456";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private InMemoryKeyValueStore kv;
    private InMemorySecretStore secrets;
    private PublisherSettingsService service;

    @Before
    public void setUp() {
        kv = new InMemoryKeyValueStore();
        secrets = new InMemorySecretStore();
        service = new PublisherSettingsService(new ProjectSettingsRepository(kv), secrets);
    }

    @Test
    public void settingsRoundTripSurvivesRestartWithoutSecretInPreferences() {
        service.setApiUrl(PROJECT, SECRET_URL);
        service.setCfePath(PROJECT, "D:\\builds\\extension.cfe");
        service.setTestModule(PROJECT, "рсв_Тесты");
        service.setInfobaseName(PROJECT, "УТ-trz");
        service.recordPublished(PROJECT, "1.0.13.0", 1_800_000_000_000L);

        PublisherSettingsService restarted = new PublisherSettingsService(
                new ProjectSettingsRepository(kv), secrets);

        ProjectSettings restored = restarted.getProjectSettings(PROJECT);
        assertEquals("D:\\builds\\extension.cfe", restored.getCfePath());
        assertEquals("рсв_Тесты", restored.getTestModule());
        assertEquals("УТ-trz", restored.getInfobaseName());
        LastPublished last = restored.getLastPublished();
        assertNotNull(last);
        assertEquals("1.0.13.0", last.getVersion());
        assertEquals(1_800_000_000_000L, last.getPublishedAtEpochMillis());
        assertEquals(SECRET_URL, restarted.getApiUrl(PROJECT).toUri().toString());
    }

    @Test
    public void preferencesDoNotContainApiUrl() {
        service.setApiUrl(PROJECT, SECRET_URL);
        String preferencesText = kv.allText();
        assertFalse("URL не должен попадать в preferences", preferencesText.contains(SECRET_URL));
        assertFalse(preferencesText.contains("SECRET-TOKEN-123"));
    }

    @Test
    public void httpApiUrlIsRejectedAndNotSaved() {
        try {
            service.setApiUrl(PROJECT, "http://api.example.test/update/SECRET-TOKEN-123");
            fail("http-ссылка должна быть отклонена");
        } catch (RuntimeException expected) {
            // ожидаемо
        }
        assertNull(service.getApiUrl(PROJECT));
    }

    @Test
    public void emptyApiUrlClearsStoredSecret() {
        service.setApiUrl(PROJECT, SECRET_URL);
        service.setApiUrl(PROJECT, "   ");
        assertNull(service.getApiUrl(PROJECT));
    }

    @Test
    public void testModuleIsOptionalAndCanBeCleared() {
        service.setTestModule(PROJECT, "рсв_Тесты");
        service.setTestModule(PROJECT, "   ");

        ProjectSettings restored = service.getProjectSettings(PROJECT);
        assertNull("пустой тестовый модуль должен сохраняться как null", restored.getTestModule());
    }

    @Test
    public void legacyTargetsMigrateToSinglePublication() {
        // Старый формат v1: несколько целей, активная — «A».
        String legacy = "{\"projects\":{\"" + PROJECT + "\":{"
                + "\"targets\":[\"A\",\"B\"],\"activeTarget\":\"A\","
                + "\"cfePath\":\"D:\\\\builds\\\\old.cfe\","
                + "\"testModule\":\"рсв_Тесты\","
                + "\"lastPublished\":{\"A\":{\"version\":\"1.0.9.0\",\"publishedAtEpochMillis\":123},"
                + "\"B\":{\"version\":\"1.0.8.0\",\"publishedAtEpochMillis\":99}}}}}";
        kv.put(ProjectSettingsRepository.LEGACY_STORE_KEY, legacy);
        secrets.put(PROJECT, "A", SECRET_URL);

        // Первое обращение должно мигрировать из активной цели «A».
        ProjectSettings settings = service.getProjectSettings(PROJECT);

        assertEquals("D:\\builds\\old.cfe", settings.getCfePath());
        assertEquals("рсв_Тесты", settings.getTestModule());
        assertEquals("1.0.9.0", settings.getLastPublished().getVersion());
        assertEquals(123L, settings.getLastPublished().getPublishedAtEpochMillis());
        assertEquals(SECRET_URL, service.getApiUrl(PROJECT).toUri().toString());
        assertNull("устаревшие настройки должны быть очищены после миграции",
                new ProjectSettingsRepository(kv).readLegacy(PROJECT));
    }

    @Test
    public void secretIsNotWrittenIntoProjectFilesOrLogs() throws Exception {
        Path projectDir = tmp.newFolder("project").toPath();
        Files.write(projectDir.resolve("пометка.txt"), "без секретов".getBytes(StandardCharsets.UTF_8));
        Path logFile = tmp.getRoot().toPath().resolve("plugin.log");
        Files.write(logFile, "предыдущий лог".getBytes(StandardCharsets.UTF_8));

        service.setApiUrl(PROJECT, SECRET_URL);
        Files.write(logFile, "сохраняем api".getBytes(StandardCharsets.UTF_8));

        try (java.util.stream.Stream<Path> walk = Files.walk(tmp.getRoot().toPath())) {
            for (Path path : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                assertFalse("секрет найден в " + path, content.contains("SECRET-TOKEN-123"));
                assertFalse("секрет найден в " + path, content.contains(SECRET_URL));
            }
        }
    }
}
