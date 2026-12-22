package ru.rsv.edt.infostart.publisher.core;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Настройки публикации проекта: цели (имя + секретная API-ссылка), активная цель,
 * путь к .cfe, имя конфигурации запуска YAxUnit и последняя успешная версия.
 *
 * <p>Несекретные данные — в {@link ProjectSettingsRepository} (workspace preferences),
 * API-ссылки — только в {@link SecretStore} (Eclipse Secure Storage). Сервис не пишет
 * API-ссылку в журналы и в сообщения об ошибках.</p>
 */
public final class PublisherSettingsService {

    private final ProjectSettingsRepository projects;
    private final SecretStore secrets;

    public PublisherSettingsService(ProjectSettingsRepository projects, SecretStore secrets) {
        this.projects = Objects.requireNonNull(projects, "projects");
        this.secrets = Objects.requireNonNull(secrets, "secrets");
    }

    public ProjectSettings getProjectSettings(String projectName) {
        return projects.load(projectName);
    }

    public List<String> getTargets(String projectName) {
        return projects.load(projectName).getTargets();
    }

    public String getActiveTarget(String projectName) {
        return projects.load(projectName).getActiveTarget();
    }

    public void setActiveTarget(String projectName, String targetName) {
        ProjectSettings settings = projects.load(projectName);
        if (targetName == null || !settings.getTargets().contains(targetName)) {
            throw new SettingsException("Цель публикации не найдена в настройках проекта.");
        }
        settings.setActiveTargetValue(targetName);
        projects.save(projectName, settings);
    }

    public void setCfePath(String projectName, String path) {
        ProjectSettings settings = projects.load(projectName);
        settings.setCfePathValue(path == null ? null : path.trim());
        projects.save(projectName, settings);
    }

    public void setYaxunitLaunchConfig(String projectName, String launchConfigurationName) {
        ProjectSettings settings = projects.load(projectName);
        settings.setYaxunitLaunchConfigValue(launchConfigurationName == null ? null : launchConfigurationName.trim());
        projects.save(projectName, settings);
    }

    /**
     * Настройки запуска YAxUnit без edt-test-runner: имя расширения (метаданные)
     * и тестовый модуль. Модуль обязателен; расширение может быть пустым — тогда
     * берётся имя расширения из модели проекта.
     */
    public void setYaxunitFilter(String projectName, String extensionName, String moduleName) {
        ProjectSettings settings = projects.load(projectName);
        settings.setTestExtensionValue(extensionName == null ? null : extensionName.trim());
        String module = moduleName == null ? "" : moduleName.trim();
        if (module.isEmpty()) {
            throw new SettingsException("Не задан тестовый модуль YAxUnit.");
        }
        settings.setTestModuleValue(module);
        projects.save(projectName, settings);
    }

    /**
     * Добавляет цель. Сначала валидирует имя и HTTPS-ссылку, затем сохраняет ссылку
     * в защищённом хранилище и только после успеха — имя цели в preferences.
     */
    public void addTarget(String projectName, String name, String apiUrl) {
        String targetName = requireName(name);
        ApiUrl url = ApiUrl.parse(apiUrl);
        ProjectSettings settings = projects.load(projectName);
        if (settings.getTargets().contains(targetName)) {
            throw new SettingsException("Цель с именем «" + targetName + "» уже существует.");
        }
        secrets.put(projectName, targetName, url.toUri().toString());
        settings.targetsMutable().add(targetName);
        if (settings.getActiveTarget() == null || !settings.getTargets().contains(settings.getActiveTarget())) {
            settings.setActiveTargetValue(targetName);
        }
        projects.save(projectName, settings);
    }

    /**
     * Изменяет существующую цель: переименование и/или новую API-ссылку.
     * Активная цель и последняя опубликованная версия переносятся на новое имя.
     */
    public void updateTarget(String projectName, String oldName, String newName, String apiUrl) {
        String targetName = requireName(newName);
        ApiUrl url = ApiUrl.parse(apiUrl);
        ProjectSettings settings = projects.load(projectName);
        if (oldName == null || !settings.getTargets().contains(oldName)) {
            throw new SettingsException("Изменяемая цель публикации не найдена.");
        }
        boolean renamed = !oldName.equals(targetName);
        if (renamed && settings.getTargets().contains(targetName)) {
            throw new SettingsException("Цель с именем «" + targetName + "» уже существует.");
        }
        secrets.put(projectName, targetName, url.toUri().toString());
        if (!renamed) {
            projects.save(projectName, settings);
            return;
        }
        secrets.remove(projectName, oldName);

        List<String> targets = settings.targetsMutable();
        int index = targets.indexOf(oldName);
        targets.set(index, targetName);
        if (oldName.equals(settings.getActiveTarget())) {
            settings.setActiveTargetValue(targetName);
        }
        Map<String, LastPublished> last = settings.lastPublishedMutable();
        LastPublished lastPublished = last.remove(oldName);
        if (lastPublished != null) {
            last.put(targetName, lastPublished);
        }
        projects.save(projectName, settings);
    }

    /**
     * Удаляет цель, её секрет и запись о последней версии. Если активная цель удалена,
     * активной становится первая оставшаяся (или ни одна).
     */
    public void removeTarget(String projectName, String name) {
        ProjectSettings settings = projects.load(projectName);
        if (name == null || !settings.getTargets().contains(name)) {
            throw new SettingsException("Удаляемая цель публикации не найдена.");
        }
        secrets.remove(projectName, name);
        settings.targetsMutable().remove(name);
        settings.lastPublishedMutable().remove(name);
        if (name.equals(settings.getActiveTarget())) {
            List<String> remaining = settings.getTargets();
            settings.setActiveTargetValue(remaining.isEmpty() ? null : remaining.get(0));
        }
        projects.save(projectName, settings);
    }

    /**
     * @return API-ссылка цели или {@code null}, если ссылка для неё не сохранена
     * @throws SecretStorageException если защищённое хранилище недоступно
     */
    public ApiUrl getApiUrl(String projectName, String targetName) {
        String raw = secrets.get(projectName, targetName);
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return ApiUrl.parse(raw);
        } catch (InvalidApiUrlException e) {
            throw new SettingsException("Сохранённая API-ссылка цели недействительна: " + e.getMessage());
        }
    }

    public LastPublished getLastPublished(String projectName, String targetName) {
        return projects.load(projectName).getLastPublished(targetName);
    }

    /**
     * Сохраняет версию и время успешной публикации. Вызывается только после истинного SUCCESS.
     */
    public void recordPublished(String projectName, String targetName, String version, long epochMillis) {
        ProjectSettings settings = projects.load(projectName);
        if (targetName == null || !settings.getTargets().contains(targetName)) {
            throw new SettingsException("Цель публикации не найдена в настройках проекта.");
        }
        settings.setLastPublishedValue(targetName, new LastPublished(version, epochMillis));
        projects.save(projectName, settings);
    }

    private static String requireName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new SettingsException("Не задано имя цели публикации.");
        }
        if (trimmed.length() > 200) {
            throw new SettingsException("Имя цели публикации слишком длинное (максимум 200 символов).");
        }
        return trimmed;
    }
}
