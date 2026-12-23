package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PublisherSettingsServiceTest {

    private static final String PROJECT = "УТ11.ТестовоеРасширение";
    private static final String TARGET = "Тестовая публикация";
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
        service.addTarget(PROJECT, TARGET, SECRET_URL);
        service.setCfePath(PROJECT, "D:\\builds\\extension.cfe");
        service.setYaxunitFilter(PROJECT, "Тест_Расширение", "рсв_Тесты");
        service.recordPublished(PROJECT, TARGET, "1.0.13.0", 1_800_000_000_000L);

        // «Перезапуск EDT»: новые экземпляры репозитория и сервиса над теми же хранилищами.
        PublisherSettingsService restarted = new PublisherSettingsService(
                new ProjectSettingsRepository(kv), secrets);

        ProjectSettings restored = restarted.getProjectSettings(PROJECT);
        assertEquals(List.of(TARGET), restored.getTargets());
        assertEquals(TARGET, restored.getActiveTarget());
        assertEquals("D:\\builds\\extension.cfe", restored.getCfePath());
        assertEquals("Тест_Расширение", restored.getTestExtension());
        assertEquals("рсв_Тесты", restored.getTestModule());
        LastPublished last = restored.getLastPublished(TARGET);
        assertNotNull(last);
        assertEquals("1.0.13.0", last.getVersion());
        assertEquals(1_800_000_000_000L, last.getPublishedAtEpochMillis());
        assertEquals(SECRET_URL, restarted.getApiUrl(PROJECT, TARGET).toUri().toString());
    }

    @Test
    public void preferencesDoNotContainApiUrl() {
        service.addTarget(PROJECT, TARGET, SECRET_URL);
        service.updateTarget(PROJECT, TARGET, "Другая цель", SECRET_URL + "&x=1");
        String preferencesText = kv.allText();
        assertFalse("URL не должен попадать в preferences", preferencesText.contains(SECRET_URL));
        assertFalse(preferencesText.contains("SECRET-TOKEN-123"));
        assertFalse(preferencesText.contains("TOP-SECRET-456"));
        assertTrue(preferencesText.contains("Другая цель"));
    }

    @Test
    public void httpUrlIsRejectedAndNothingIsSaved() {
        try {
            service.addTarget(PROJECT, TARGET, "http://api.example.test/update/SECRET-TOKEN-123");
            fail("http-ссылка должна отклоняться");
        } catch (InvalidApiUrlException expected) {
            assertFalse(expected.getMessage().contains("SECRET-TOKEN-123"));
            assertFalse(expected.getMessage().contains("http://"));
        }
        assertTrue("цель не должна сохраниться", service.getTargets(PROJECT).isEmpty());
        assertFalse("секрет не должен сохраниться", secrets.contains(PROJECT, TARGET));
        assertEquals(0, kv.getFlushCount());
    }

    @Test
    public void addTargetFailsWhenSecureStorageUnavailableWithoutWritingPreferences() {
        secrets.setThrowOnAccess(true);
        try {
            service.addTarget(PROJECT, TARGET, SECRET_URL);
            fail("без защищённого хранилища цель не должна сохраняться");
        } catch (SecretStorageException expected) {
            assertFalse(expected.getMessage().contains("SECRET-TOKEN-123"));
            assertFalse(expected.getMessage().contains("TOP-SECRET-456"));
        }
        assertTrue(service.getTargets(PROJECT).isEmpty());
        assertFalse(kv.allText().contains("SECRET-TOKEN-123"));
        assertEquals(0, kv.getFlushCount());
    }

    @Test
    public void renameTargetMovesSecretActiveAndLastPublished() {
        service.addTarget(PROJECT, TARGET, SECRET_URL);
        service.recordPublished(PROJECT, TARGET, "1.0.13.0", 123L);
        String newUrl = "https://api.example.test/update/NEW-TOKEN-999";

        service.updateTarget(PROJECT, TARGET, "Новое имя", newUrl);

        assertEquals(List.of("Новое имя"), service.getTargets(PROJECT));
        assertEquals("Новое имя", service.getActiveTarget(PROJECT));
        assertFalse(secrets.contains(PROJECT, TARGET));
        assertEquals(newUrl, service.getApiUrl(PROJECT, "Новое имя").toUri().toString());
        assertNull(service.getApiUrl(PROJECT, TARGET));
        LastPublished last = service.getLastPublished(PROJECT, "Новое имя");
        assertNotNull(last);
        assertEquals("1.0.13.0", last.getVersion());
        assertNull(service.getLastPublished(PROJECT, TARGET));
    }

    @Test
    public void updateTargetRejectsDuplicateRenamedName() {
        service.addTarget(PROJECT, "A", SECRET_URL);
        service.addTarget(PROJECT, "B", SECRET_URL + "&b");
        try {
            service.updateTarget(PROJECT, "A", "B", SECRET_URL);
            fail("дубликат имени должен отклоняться");
        } catch (SettingsException expected) {
            assertTrue(expected.getMessage().contains("уже существует"));
        }
        assertEquals(List.of("A", "B"), service.getTargets(PROJECT));
        assertTrue(secrets.contains(PROJECT, "A"));
    }

    @Test
    public void removeTargetRemovesSecretAndFallsBackToAnotherActive() {
        service.addTarget(PROJECT, TARGET, SECRET_URL);
        service.recordPublished(PROJECT, TARGET, "1.0.13.0", 123L);
        service.addTarget(PROJECT, "Вторая цель", SECRET_URL + "&two");
        service.setActiveTarget(PROJECT, "Вторая цель");

        service.removeTarget(PROJECT, "Вторая цель");

        assertEquals(List.of(TARGET), service.getTargets(PROJECT));
        assertEquals(TARGET, service.getActiveTarget(PROJECT));
        assertFalse(secrets.contains(PROJECT, "Вторая цель"));
        assertNull(service.getApiUrl(PROJECT, "Вторая цель"));
        assertNull(service.getLastPublished(PROJECT, "Вторая цель"));

        // Повторное добавление с тем же именем требует новую ссылку и не воскрешает старую.
        try {
            service.setActiveTarget(PROJECT, "Вторая цель");
            fail("удалённая цель не должна быть активной");
        } catch (SettingsException expected) {
            // ок
        }
        service.addTarget(PROJECT, "Вторая цель", "https://api.example.test/update/THIRD-TOKEN-777");
        assertEquals("https://api.example.test/update/THIRD-TOKEN-777",
                service.getApiUrl(PROJECT, "Вторая цель").toUri().toString());
        assertNull(service.getLastPublished(PROJECT, "Вторая цель"));
    }

    @Test
    public void addTargetSetsFirstTargetActive() {
        service.addTarget(PROJECT, "Первая", SECRET_URL);
        assertEquals("Первая", service.getActiveTarget(PROJECT));
        service.addTarget(PROJECT, "Вторая", SECRET_URL + "&2");
        assertEquals("Первая", service.getActiveTarget(PROJECT));
    }

    @Test
    public void missingApiUrlReturnsNull() {
        service.addTarget(PROJECT, TARGET, SECRET_URL);
        assertNull(service.getApiUrl(PROJECT, "Нет такой цели"));
        ProjectSettings settings = service.getProjectSettings(PROJECT);
        assertEquals(List.of(TARGET), settings.getTargets());
    }

    @Test
    public void corruptSettingsTolerated() {
        kv.put(ProjectSettingsRepository.STORE_KEY, "{not-json");
        ProjectSettings settings = service.getProjectSettings(PROJECT);
        assertTrue(settings.getTargets().isEmpty());
        service.addTarget(PROJECT, TARGET, SECRET_URL);
        assertEquals(List.of(TARGET), service.getTargets(PROJECT));
    }

    @Test
    public void testModuleIsOptionalAndCanBeCleared() {
        service.setYaxunitFilter(PROJECT, "Тест_Расширение", "рсв_Тесты");
        service.setYaxunitFilter(PROJECT, "", "   ");

        ProjectSettings restored = service.getProjectSettings(PROJECT);
        assertNull("пустой тестовый модуль должен сохраняться как null", restored.getTestModule());
        assertEquals("", restored.getTestExtension());
    }

    @Test
    public void secretIsNotWrittenIntoProjectFilesOrLogs() throws IOException {
        Path projectDir = tmp.newFolder("project").toPath();
        Files.write(projectDir.resolve("пометка.txt"), "без секретов".getBytes(StandardCharsets.UTF_8));
        Path logFile = tmp.getRoot().toPath().resolve("plugin.log");
        Files.write(logFile, "предыдущий лог".getBytes(StandardCharsets.UTF_8));

        service.addTarget(PROJECT, TARGET, SECRET_URL);
        String message;
        try {
            ApiUrl.parse("http://api.example.test/update/SECRET-TOKEN-123");
            message = "";
        } catch (RuntimeException e) {
            message = e.getMessage();
        }
        Files.write(logFile, message.getBytes(StandardCharsets.UTF_8));

        try (java.util.stream.Stream<Path> walk = Files.walk(tmp.getRoot().toPath())) {
            for (Path path : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                assertFalse("секрет найден в " + path, content.contains("SECRET-TOKEN-123"));
                assertFalse("секрет найден в " + path, content.contains("TOP-SECRET-456"));
                assertFalse("секрет найден в " + path, content.contains(SECRET_URL));
            }
        }
    }
}
