package ru.rsv.edt.infostart.publisher.core;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Подготовка и выполнение одной публикации: собирает проверки в {@link PublishPreparation},
 * перепроверяет состояние перед отправкой, вызывает API ровно один раз и сохраняет последнюю
 * успешную версию только при истинном SUCCESS.
 */
public final class PublishCoordinator {

    /** Версия, вписанная в имя файла .cfe (например, RSV_Маркетплейсы_1.0.9.0.cfe). */
    private static final Pattern FILENAME_VERSION = Pattern.compile("(?<!\\d)(\\d+(?:\\.\\d+){1,3})(?!\\d)");

    private final PublisherSettingsService settings;
    private final TestGateService gateService;
    private final PublicationGateway apiClient;
    private final CfeFileValidator cfeValidator;
    private final Clock clock;
    private final InfobaseSyncService infobaseSyncService;

    public PublishCoordinator(PublisherSettingsService settings, TestGateService gateService,
            PublicationGateway apiClient, CfeFileValidator cfeValidator, Clock clock,
            InfobaseSyncService infobaseSyncService) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.gateService = Objects.requireNonNull(gateService, "gateService");
        this.apiClient = Objects.requireNonNull(apiClient, "apiClient");
        this.cfeValidator = Objects.requireNonNull(cfeValidator, "cfeValidator");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.infobaseSyncService = Objects.requireNonNull(infobaseSyncService, "infobaseSyncService");
    }

    /**
     * Полная подготовка диалога: ничего не отправляет и не изменяет опубликованное состояние.
     */
    public PublishPreparation prepare(ExtensionProjectInfo project) {
        Objects.requireNonNull(project, "project");
        String projectName = project.getProjectName();
        ProjectSettings projectSettings = settings.getProjectSettings(projectName);
        List<String> targetNames = projectSettings.getTargets();
        String targetName = projectSettings.getActiveTarget();
        if (targetName != null && !targetNames.contains(targetName)) {
            targetName = null;
        }

        List<String> blockers = new ArrayList<>();
        InfobaseSyncInfo infobaseSync = infobaseSyncService.check(project);
        if (infobaseSync.isNotSynchronized()) {
            blockers.add(infobaseSync.notSynchronizedMessage());
        }
        String version = project.getVersion() == null ? "" : project.getVersion().trim();
        if (version.isEmpty()) {
            blockers.add("Версия расширения не заполнена в src/Configuration/Configuration.mdo. Публикация невозможна.");
        }

        String apiUrlMasked = null;
        if (targetNames.isEmpty()) {
            blockers.add("Не настроена цель публикации. Откройте свойства проекта → Infostart Publisher и добавьте цель с API-ссылкой.");
        } else if (targetName == null) {
            blockers.add("Не выбрана активная цель публикации. Укажите её в свойствах проекта → Infostart Publisher.");
        } else {
            try {
                ApiUrl apiUrl = settings.getApiUrl(projectName, targetName);
                if (apiUrl == null) {
                    blockers.add("Для цели «" + targetName + "» не сохранена API-ссылка. Сохраните её в свойствах проекта → Infostart Publisher.");
                } else {
                    apiUrlMasked = apiUrl.masked();
                }
            } catch (SecretStorageException e) {
                blockers.add("Публикация невозможна: " + safe(e.getMessage()));
            } catch (SettingsException e) {
                blockers.add("Публикация невозможна: " + safe(e.getMessage()));
            }
        }

        String launchConfiguration = projectSettings.getTestModule() == null
                ? "" : projectSettings.getTestModule().trim();
        // Состояние YAxUnit-гейта больше не блокирует публикацию: оно показывается в диалоге,
        // а при закрытом гейте PublishCommand запрашивает отдельное подтверждение.
        GateResult gate = gateService.evaluate(projectName, project.getLocation(), launchConfiguration);

        String cfePathText = projectSettings.getCfePath() == null ? "" : projectSettings.getCfePath().trim();
        CfeFileInfo cfeFile = null;
        if (cfePathText.isEmpty()) {
            blockers.add("Файл .cfe не выбран. Нажмите «Выбрать…» и укажите готовый файл расширения.");
        } else {
            try {
                cfeFile = cfeValidator.validate(cfePathText);
            } catch (CfeFileException e) {
                blockers.add(e.getMessage());
            }
        }

        String staleWarning = null;
        if (cfeFile != null) {
            // Имя файла может нести версию, отличную от версии проекта (выбран старый файл,
            // переименованная копия и т. п.). Версия отправляемого API значения берётся из
            // Configuration.mdo, поэтому такой файл нельзя выпускать под чужой версией.
            String fileNameVersion = versionFromFileName(cfeFile.getFileName());
            if (!version.isEmpty() && fileNameVersion != null && !version.equals(fileNameVersion)) {
                blockers.add("Имя файла .cfe указывает на версию «" + fileNameVersion
                        + "», а версия проекта — «" + version
                        + "». Выберите .cfe, собранный из текущей версии проекта.");
            }
            if (project.getLocation() != null) {
                try {
                    long newestSource = SourceTree.newestModifiedEpochMillis(project.getLocation());
                    if (newestSource > cfeFile.getLastModifiedEpochMillis()) {
                        staleWarning = "Файл .cfe старше последних изменений исходников/метаданных проекта — соберите .cfe заново по текущим исходникам и выберите новый файл.";
                        // Раньше это было только предупреждение; теперь старый артефакт блокирует
                        // публикацию: зелёный YAxUnit относится к исходникам, а не к этому файлу.
                        blockers.add(staleWarning);
                    }
                } catch (IOException e) {
                    blockers.add("Не удалось проверить свежесть .cfe относительно исходников проекта: " + safe(e.getMessage()));
                }
            }
        }

        LastPublished lastPublished = targetName == null ? null : settings.getLastPublished(projectName, targetName);
        return new PublishPreparation(projectName, project.getLocation(), project.getExtensionName(), version,
                targetName, targetNames, launchConfiguration, cfePathText, cfeFile, gate, infobaseSync, blockers,
                lastPublished, staleWarning, apiUrlMasked);
    }

    /**
     * Отправляет файл. Перед отправкой заново перечитывает и перепроверяет настройки, версию
     * и .cfe (между открытием диалога и нажатием кнопки состояние могло измениться).
     *
     * @param repeatVersionConfirmed отдельное подтверждение повторной публикации уже выпущенной версии
     */
    public PublishOutcome publish(ExtensionProjectInfo project, boolean repeatVersionConfirmed) {
        Objects.requireNonNull(project, "project");
        PublishPreparation fresh = prepare(project);
        if (!fresh.ready) {
            return PublishOutcome.blocked(fresh);
        }
        if (fresh.repeatVersion && !repeatVersionConfirmed) {
            return PublishOutcome.repeatConfirmationRequired(fresh);
        }

        ApiUrl apiUrl;
        try {
            apiUrl = settings.getApiUrl(project.getProjectName(), fresh.targetName);
        } catch (RuntimeException e) {
            return PublishOutcome.failure(fresh, null, safe(e.getMessage()));
        }
        if (apiUrl == null) {
            return PublishOutcome.failure(fresh, null,
                    "Для выбранной цели не сохранена API-ссылка. Публикация не выполнялась.");
        }

        PublishResult rawResult = apiClient.publish(apiUrl, fresh.version, fresh.cfeFile.getPath());
        // Defense-in-depth: даже если шлюз/реализация вернули сообщение с секретной ссылкой, наружу оно не уйдёт.
        String safeResultMessage = SecretRedactor.redact(rawResult.getMessage(), apiUrl.toUri().toString());
        PublishResult result = rawResult.isSuccess()
                ? PublishResult.success(rawResult.getHttpStatus(), safeResultMessage)
                : PublishResult.failure(rawResult.getHttpStatus(), safeResultMessage);
        if (!result.isSuccess()) {
            return PublishOutcome.failure(fresh, result, result.getMessage());
        }

        String message = "Публикация выполнена: файл «" + fresh.cfeFile.getFileName() + "», версия " + fresh.version
                + ", цель «" + fresh.targetName + "». " + result.getMessage();
        try {
            settings.recordPublished(project.getProjectName(), fresh.targetName, fresh.version, clock.millis());
        } catch (RuntimeException e) {
            // Файл уже опубликован; сообщаем о проблеме сохранения локальной отметки, но не врём об ошибке API.
            message = message + " Внимание: не удалось сохранить последнюю версию в настройках: " + safe(e.getMessage());
        }
        return PublishOutcome.success(fresh, result, message);
    }

    private static String safe(String message) {
        return SecretRedactor.redact(message == null ? "" : message);
    }

    /**
     * Версия из имени файла .cfe: последнее число вида 1.0.13.0 (2–4 компоненты).
     * null, если в имени нет версии.
     */
    static String versionFromFileName(String fileName) {
        if (fileName == null) {
            return null;
        }
        Matcher matcher = FILENAME_VERSION.matcher(fileName);
        String version = null;
        while (matcher.find()) {
            version = matcher.group(1);
        }
        return version;
    }
}
