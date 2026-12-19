package ru.rsv.edt.infostart.publisher.core;

import java.nio.file.Path;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;

import com._1c.g5.v8.dt.core.platform.IExtensionProject;
import com._1c.g5.v8.dt.core.platform.IV8Project;
import com._1c.g5.v8.dt.core.platform.IV8ProjectManager;
import com._1c.g5.v8.dt.metadata.mdclass.Configuration;
import com._1c.g5.wiring.ServiceAccess;

/**
 * Работа с проектом расширения EDT: определение природы, имени расширения и версии
 * через модель метаданных EDT ({@link Configuration#getVersion()}).
 */
public final class ExtensionProjectService {

    public static final String EXTENSION_NATURE_ID = "com._1c.g5.v8.dt.core.V8ExtensionNature";

    /** Проверка природы без обращения к модели EDT (не требует загрузки метаданных). */
    public boolean isExtensionProject(IProject project) {
        if (project == null || !project.exists() || !project.isAccessible()) {
            return false;
        }
        try {
            return project.hasNature(EXTENSION_NATURE_ID);
        } catch (CoreException e) {
            return false;
        }
    }

    /**
     * Читает данные проекта расширения из загруженной модели метаданных EDT.
     *
     * @throws ExtensionProjectException если проект не расширение, модель недоступна или версия пуста
     */
    public ExtensionProjectInfo read(IProject project) {
        if (project == null) {
            throw new ExtensionProjectException("Проект не выбран.");
        }
        if (!project.exists() || !project.isAccessible()) {
            throw new ExtensionProjectException("Проект «" + project.getName() + "» не открыт в workspace.");
        }
        try {
            if (!project.hasNature(EXTENSION_NATURE_ID)) {
                throw new ExtensionProjectException(
                        "Проект «" + project.getName() + "» не является проектом расширения конфигурации.");
            }
        } catch (CoreException e) {
            throw new ExtensionProjectException("Не удалось прочитать природу проекта «" + project.getName() + "».");
        }

        IV8Project v8Project;
        try {
            IV8ProjectManager manager = ServiceAccess.get(IV8ProjectManager.class);
            v8Project = manager == null ? null : manager.getProject(project);
        } catch (RuntimeException | LinkageError e) {
            throw new ExtensionProjectException(
                    "Модель метаданных EDT недоступна для проекта «" + project.getName() + "».");
        }
        if (!(v8Project instanceof IExtensionProject)) {
            throw new ExtensionProjectException(
                    "Не удалось получить модель расширения конфигурации для проекта «" + project.getName() + "».");
        }

        Configuration configuration;
        try {
            configuration = ((IExtensionProject) v8Project).getConfiguration();
        } catch (RuntimeException | LinkageError e) {
            throw new ExtensionProjectException(
                    "Не удалось прочитать конфигурацию расширения для проекта «" + project.getName() + "».");
        }
        if (configuration == null) {
            throw new ExtensionProjectException(
                    "Модель расширения для проекта «" + project.getName() + "» не загружена.");
        }

        String extensionName = configuration.getName();
        String version = configuration.getVersion();
        if (version == null || version.trim().isEmpty()) {
            throw new ExtensionProjectException(
                    "Версия расширения не заполнена в src/Configuration/Configuration.mdo. Публикация невозможна.");
        }

        IPath location = project.getLocation();
        Path path = location == null ? null : Path.of(location.toOSString());
        return new ExtensionProjectInfo(project, project.getName(), extensionName, version, path);
    }
}
