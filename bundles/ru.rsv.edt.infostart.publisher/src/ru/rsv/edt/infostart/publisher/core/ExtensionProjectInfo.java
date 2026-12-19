package ru.rsv.edt.infostart.publisher.core;

import java.nio.file.Path;
import java.util.Objects;

import org.eclipse.core.resources.IProject;

/**
 * Снимок данных проекта расширения: имя workspace-проекта, имя расширения и версия
 * из модели метаданных EDT ({@code Configuration.getVersion()}).
 */
public final class ExtensionProjectInfo {

    private final IProject project;
    private final String projectName;
    private final String extensionName;
    private final String version;
    private final Path location;

    public ExtensionProjectInfo(IProject project, String projectName, String extensionName, String version, Path location) {
        if (projectName == null || projectName.trim().isEmpty()) {
            throw new ExtensionProjectException("Не задано имя проекта расширения.");
        }
        this.project = project;
        this.projectName = projectName.trim();
        String name = extensionName == null ? "" : extensionName.trim();
        this.extensionName = name.isEmpty() ? this.projectName : name;
        String value = version == null ? "" : version.trim();
        if (value.isEmpty()) {
            throw new ExtensionProjectException(
                    "Версия расширения не заполнена в src/Configuration/Configuration.mdo. Публикация невозможна.");
        }
        this.version = value;
        this.location = location;
    }

    /** IProject EDT; может быть {@code null} только в headless-тестах. */
    public IProject getProject() {
        return project;
    }

    public String getProjectName() {
        return projectName;
    }

    public String getExtensionName() {
        return extensionName;
    }

    public String getVersion() {
        return version;
    }

    public Path getLocation() {
        return location;
    }

    @Override
    public String toString() {
        return "ExtensionProjectInfo[" + projectName + ", " + extensionName + ", " + version + "]";
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ExtensionProjectInfo)) {
            return false;
        }
        ExtensionProjectInfo that = (ExtensionProjectInfo) other;
        return projectName.equals(that.projectName)
                && extensionName.equals(that.extensionName)
                && version.equals(that.version)
                && Objects.equals(location, that.location);
    }

    @Override
    public int hashCode() {
        return Objects.hash(projectName, extensionName, version, location);
    }
}
