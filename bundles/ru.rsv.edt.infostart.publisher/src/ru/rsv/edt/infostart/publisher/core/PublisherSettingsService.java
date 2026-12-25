package ru.rsv.edt.infostart.publisher.core;

import java.util.Objects;

/**
 * Настройки публикации проекта: одна публикация (секретная API-ссылка, путь к .cfe,
 * тестовый модуль YAxUnit) и последняя успешно опубликованная версия.
 *
 * <p>Несекретные данные — в {@link ProjectSettingsRepository} (workspace preferences),
 * API-ссылка — только в {@link SecretStore} (Eclipse Secure Storage). Сервис не пишет
 * API-ссылку в журналы и в сообщения об ошибках.</p>
 */
public final class PublisherSettingsService {

    /** Резервное имя «цели» в Secure Storage для единственной публикации (совместимо с API SecretStore). */
    private static final String SINGLE_TARGET = "\u0000publication";

    private final ProjectSettingsRepository projects;
    private final SecretStore secrets;

    public PublisherSettingsService(ProjectSettingsRepository projects, SecretStore secrets) {
        this.projects = Objects.requireNonNull(projects, "projects");
        this.secrets = Objects.requireNonNull(secrets, "secrets");
    }

    public ProjectSettings getProjectSettings(String projectName) {
        return load(projectName);
    }

    public void setCfePath(String projectName, String path) {
        ProjectSettings settings = load(projectName);
        settings.setCfePathValue(path == null ? null : path.trim());
        projects.save(projectName, settings);
    }

    /**
     * Тестовый модуль YAxUnit. Необязателен: пустое значение сохраняется как {@code null},
     * при этом отключаются только кнопки запуска тестов.
     */
    public void setTestModule(String projectName, String moduleName) {
        ProjectSettings settings = load(projectName);
        String module = moduleName == null ? "" : moduleName.trim();
        settings.setTestModuleValue(module.isEmpty() ? null : module);
        projects.save(projectName, settings);
    }

    /** Явный выбор ИБ из списка EDT; пустое значение — автоопределение по привязке проекта. */
    public void setInfobaseName(String projectName, String infobaseName) {
        ProjectSettings settings = load(projectName);
        String name = infobaseName == null ? "" : infobaseName.trim();
        settings.setInfobaseNameValue(name.isEmpty() ? null : name);
        projects.save(projectName, settings);
    }

    /**
     * Сохраняет API-ссылку единственной публикации. Сначала валидирует HTTPS-ссылку, затем
     * пишет её в защищённое хранилище. Пустое значение удаляет сохранённую ссылку.
     */
    public void setApiUrl(String projectName, String apiUrl) {
        if (apiUrl == null || apiUrl.trim().isEmpty()) {
            secrets.remove(projectName, SINGLE_TARGET);
            return;
        }
        ApiUrl url = ApiUrl.parse(apiUrl);
        secrets.put(projectName, SINGLE_TARGET, url.toUri().toString());
    }

    /**
     * @return API-ссылка единственной публикации или {@code null}, если она не сохранена
     * @throws SecretStorageException если защищённое хранилище недоступно
     */
    public ApiUrl getApiUrl(String projectName) {
        migrateLegacy(projectName);
        String raw = secrets.get(projectName, SINGLE_TARGET);
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return ApiUrl.parse(raw);
        } catch (InvalidApiUrlException e) {
            throw new SettingsException("Сохранённая API-ссылка недействительна: " + e.getMessage());
        }
    }

    public LastPublished getLastPublished(String projectName) {
        return load(projectName).getLastPublished();
    }

    /** Сохраняет версию и время успешной публикации. Вызывается только после истинного SUCCESS. */
    public void recordPublished(String projectName, String version, long epochMillis) {
        ProjectSettings settings = load(projectName);
        settings.setLastPublishedValue(new LastPublished(version, epochMillis));
        projects.save(projectName, settings);
    }

    private ProjectSettings load(String projectName) {
        migrateLegacy(projectName);
        return projects.load(projectName);
    }

    /**
     * Одноразовая миграция настроек версии 1 (несколько целей) в версию 2 (одна публикация):
     * сохраняются путь к .cfe и тестовый модуль, из активной цели переносятся API-ссылка и
     * последняя опубликованная версия.
     */
    private void migrateLegacy(String projectName) {
        ProjectSettingsRepository.LegacySettings legacy = projects.readLegacy(projectName);
        if (legacy == null || legacy.targets == null || legacy.targets.isEmpty()) {
            return;
        }
        String active = legacy.activeTarget != null && legacy.targets.contains(legacy.activeTarget)
                ? legacy.activeTarget : legacy.targets.get(0);

        ProjectSettings settings = projects.load(projectName);
        if (settings.getCfePath() == null && legacy.cfePath != null) {
            settings.setCfePathValue(legacy.cfePath);
        }
        if (settings.getTestModule() == null && legacy.testModule != null) {
            settings.setTestModuleValue(legacy.testModule);
        }
        if (settings.getLastPublished() == null && legacy.lastPublished != null
                && legacy.lastPublished.get(active) != null) {
            settings.setLastPublishedValue(legacy.lastPublished.get(active));
        }
        projects.save(projectName, settings);

        try {
            String secret = secrets.get(projectName, active);
            if (secret != null && !secret.trim().isEmpty()) {
                secrets.put(projectName, SINGLE_TARGET, secret);
            }
        } catch (SecretStorageException ignored) {
            // секрет недоступен — оставим как есть; пользователь введёт ссылку повторно
        }
        projects.clearLegacy(projectName);
    }
}
