package ru.rsv.edt.infostart.publisher.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.NullProgressMonitor;

import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAccessManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAccessSettings;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAssociation;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAssociationManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.IInfobaseSynchronizationManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.InfobaseEqualityState;
import com._1c.g5.v8.dt.platform.services.core.runtimes.RuntimeInstallations;
import com._1c.g5.v8.dt.platform.services.core.runtimes.environments.IResolvableRuntimeInstallation;
import com._1c.g5.v8.dt.platform.services.core.runtimes.environments.IResolvableRuntimeInstallationManager;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.ComponentExecutorInfo;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.ILaunchableRuntimeComponent;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.IRuntimeComponentManager;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.IRuntimeComponentTypes;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.IThickClientLauncher;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.RuntimeExecutionArguments;
import com._1c.g5.v8.dt.platform.services.model.InfobaseReference;
import com._1c.g5.v8.dt.platform.services.model.InfobaseType;
import com._1c.g5.v8.dt.platform.services.model.RuntimeInstallation;
import com._1c.g5.v8.dt.platform.version.IRuntimeVersionSupport;
import com._1c.g5.v8.dt.platform.version.Version;
import com._1c.g5.wiring.ServiceAccess;
import com._1c.g5.wiring.ServiceSupplier;
import com._1c.g5.v8.dt.core.platform.IDependentProject;
import com._1c.g5.v8.dt.core.platform.IV8Project;
import com._1c.g5.v8.dt.core.platform.IV8ProjectManager;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;

/**
 * Сборка (экспорт) готового файла .cfe из открытого проекта расширения EDT.
 *
 * <p>Используется штатный механизм EDT: расширение экспортируется из привязанной к родительскому
 * проекту информационной базы, синхронизированной с проектом. YAxUnit-запуск test-раннера
 * обновляет информационную базу из проекта, поэтому сборка выполняется после успешного прогона.
 * Плагин не пишет собственный формат .cfe и не обходит механизмы EDT/платформы 1С.</p>
 */
public final class CfeProjectBuilder {

    /** Результат успешной сборки. */
    public static final class BuildResult {
        public final Path destination;
        public final String infobaseName;

        BuildResult(Path destination, String infobaseName) {
            this.destination = destination;
            this.infobaseName = infobaseName;
        }

        public String getMessage() {
            return "Файл .cfe собран из проекта через информационную базу «" + infobaseName + "»:\n" + destination;
        }
    }

    /** Ошибка сборки с понятным пользователю текстом. */
    public static final class BuildException extends Exception {
        private static final long serialVersionUID = 1L;

        public BuildException(String message) {
            super(message);
        }

        public BuildException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Предлагаемое имя файла для диалога сохранения: «Расширение_Версия.cfe».
     */
    public static String suggestedFileName(String extensionName, String version) {
        String base = extensionName == null ? "" : extensionName.trim();
        if (base.isEmpty()) {
            base = "extension";
        }
        base = base.replaceAll("[\\\\/:*?\"<>|]", "_");
        String ver = version == null ? "" : version.trim();
        return ver.isEmpty() ? base + ".cfe" : base + "_" + ver + ".cfe";
    }

    /**
     * Экспортирует расширение текущего проекта в файл .cfe.
     *
     * <p>Метод рассчитан на вызов из фонового Job EDT (не из UI-потока).</p>
     *
     * @param projectInfo данные проекта расширения (имя проекта, имя расширения)
     * @param destination абсолютный/относительный путь будущего .cfe
     * @param monitor     монитор прогресса (может быть null)
     * @return результат с путём и именем использованной информационной базы
     * @throws BuildException если сборка невозможна/завершилась ошибкой
     */
    public BuildResult build(ExtensionProjectInfo projectInfo, Path destination, IProgressMonitor monitor)
            throws BuildException {
        if (projectInfo == null) {
            throw new BuildException("Не переданы данные проекта для сборки .cfe.");
        }
        if (destination == null) {
            throw new BuildException("Не указан путь для сохранения собираемого .cfe.");
        }
        String fileName = destination.getFileName() == null ? "" : destination.getFileName().toString();
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".cfe")) {
            throw new BuildException("Имя собираемого файла должно заканчиваться на .cfe: " + fileName);
        }
        Path normalizedDestination = destination.toAbsolutePath().normalize();
        Path parent = normalizedDestination.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new BuildException("Не удалось создать каталог для .cfe: " + parent, e);
            }
        }
        if (Files.isDirectory(normalizedDestination)) {
            throw new BuildException("Путь для .cfe указывает на каталог: " + normalizedDestination);
        }

        IProject project = projectInfo.getProject();
        if (project == null || !project.exists()) {
            project = ResourcesPlugin.getWorkspace().getRoot().getProject(projectInfo.getProjectName());
        }
        if (project == null || !project.exists()) {
            throw new BuildException("Проект «" + projectInfo.getProjectName() + "» не найден в рабочей области EDT.");
        }

        IProgressMonitor m = monitor == null ? new NullProgressMonitor() : monitor;
        try {
            m.beginTask("Сборка .cfe из проекта «" + projectInfo.getProjectName() + "»", 100);
            IProject parentProject = findParentProject(project);
            InfobaseReference infobase = findAssociatedInfobase(parentProject);
            String infobaseName = infobase.getName() == null ? "без имени" : infobase.getName();

            m.subTask("Проверка синхронизации информационной базы «" + infobaseName + "» с проектом");
            IInfobaseSynchronizationManager synchronization =
                    requiredService(IInfobaseSynchronizationManager.class, "сервис синхронизации информационных баз EDT");
            InfobaseEqualityState equality = synchronization.getEqualityState(project, infobase);
            if (equality != InfobaseEqualityState.EQUAL) {
                String state = equality == null ? "неизвестно" : equality.name();
                throw new BuildException("Информационная база «" + infobaseName
                        + "» не синхронизирована с проектом (состояние: " + state + "). "
                        + "Нажмите «Синхронизировать ИБ» или «Прогнать YAxUnit» — он также обновляет "
                        + "информационную базу из проекта, — затем повторите сборку .cfe.");
            }
            if (m.isCanceled()) {
                throw new BuildException("Сборка .cfe отменена.");
            }
            m.worked(10);

            m.subTask("Поиск платформы 1С и толстого клиента для экспорта");
            IRuntimeVersionSupport runtimeVersions = requiredService(IRuntimeVersionSupport.class,
                    "сервис версий платформы EDT");
            Version platformVersion = runtimeVersions.getRuntimeVersion(project);
            if (platformVersion == null) {
                throw new BuildException("Не удалось определить версию платформы 1С для проекта «"
                        + projectInfo.getProjectName() + "».");
            }
            IResolvableRuntimeInstallationManager installations = requiredService(
                    IResolvableRuntimeInstallationManager.class, "менеджер установок платформы 1С");
            IResolvableRuntimeInstallation resolvedInstallation = installations.resolveByVersionOrMask(
                    RuntimeInstallations.ENTERPRISE_PLATFORM, platformVersion.toString());
            RuntimeInstallation installation = resolvedInstallation.resolve(
                    List.of(IRuntimeComponentTypes.THICK_CLIENT), infobase.getAppArch());
            if (installation == null) {
                throw new BuildException("Не найдена установка платформы 1С с толстым клиентом для версии "
                        + platformVersion + ".");
            }
            IRuntimeComponentManager components = requiredService(IRuntimeComponentManager.class,
                    "менеджер компонентов платформы 1С");
            ComponentExecutorInfo<ILaunchableRuntimeComponent, IThickClientLauncher> launcher =
                    components.resolveExecutor(ILaunchableRuntimeComponent.class, IThickClientLauncher.class,
                            installation, IRuntimeComponentTypes.THICK_CLIENT);
            if (launcher == null || launcher.getComponent() == null || launcher.getExecutor() == null) {
                throw new BuildException("Не удалось получить толстый клиент 1С для экспорта расширения.");
            }
            m.worked(20);
            if (m.isCanceled()) {
                throw new BuildException("Сборка .cfe отменена.");
            }

            m.subTask("Экспорт расширения «" + projectInfo.getExtensionName() + "» в .cfe");
            RuntimeExecutionArguments arguments = accessArguments(infobase);
            // Прямой вызов того же API, что использует edt.cf_builder: экспорт расширения из
            // информационной базы во временный/целевой .cfe толстым клиентом (режим DESIGNER).
            launcher.getExecutor().exportCfFromInfobase(launcher.getComponent(), infobase, arguments,
                    projectInfo.getExtensionName(), normalizedDestination);
            if (!Files.isRegularFile(normalizedDestination) || Files.size(normalizedDestination) == 0L) {
                throw new BuildException("EDT сообщил об успешном экспорте, но файл .cfe не создан или пуст: "
                        + normalizedDestination);
            }
            m.worked(60);
            return new BuildResult(normalizedDestination, infobaseName);
        } catch (BuildException e) {
            throw e;
        } catch (Throwable t) {
            throw new BuildException("Не удалось собрать .cfe: " + describe(t), t);
        } finally {
            m.done();
        }
    }

    private static IProject findParentProject(IProject project) throws BuildException {
        IV8ProjectManager projects = requiredService(IV8ProjectManager.class, "сервис проектов EDT");
        try {
            IV8Project v8project = projects.getProject(project);
            if (v8project instanceof IDependentProject) {
                IProject parent = ((IDependentProject) v8project).getParentProject();
                if (parent != null && parent.exists()) {
                    return parent;
                }
            }
        } catch (RuntimeException e) {
            throw new BuildException("Не удалось определить родительский проект конфигурации: " + describe(e), e);
        }
        return project;
    }

    private static InfobaseReference findAssociatedInfobase(IProject parentProject) throws BuildException {
        IInfobaseAssociationManager associations = requiredService(IInfobaseAssociationManager.class,
                "менеджер привязки информационных баз к проектам EDT");
        Optional<IInfobaseAssociation> association;
        try {
            association = associations.getAssociation(parentProject);
        } catch (Throwable t) {
            throw new BuildException("Не удалось получить привязанную к проекту «" + parentProject.getName()
                    + "» информационную базу: " + describe(t), t);
        }
        if (association != null && association.isPresent()) {
            for (InfobaseReference infobase : association.get().getInfobases()) {
                if (infobase != null && infobase.getInfobaseType() != InfobaseType.WEB) {
                    return infobase;
                }
            }
        }
        throw new BuildException("К родительскому проекту «" + parentProject.getName()
                + "» не привязана файловая/клиент-серверная информационная база. "
                + "Привяжите базу в EDT (или запустите YAxUnit, чтобы EDT её использовал), затем повторите сборку .cfe.");
    }

    private static <T> T requiredService(Class<T> type, String description) throws BuildException {
        T service = null;
        try {
            service = ServiceAccess.get(type);
        } catch (Throwable ignored) {
            // попробуем через поставщика сервисов от бандла плагина
        }
        if (service == null) {
            try {
                InfostartPublisherPlugin plugin = InfostartPublisherPlugin.getDefault();
                if (plugin != null) {
                    try (ServiceSupplier<T> supplier = ServiceAccess.supplier(type, plugin)) {
                        service = supplier.get();
                    }
                }
            } catch (Throwable ignored) {
                // сообщим ниже
            }
        }
        if (service == null) {
            throw new BuildException("Недоступен " + description + " (" + type.getSimpleName()
                    + "). Убедитесь, что проект открыт в 1C:EDT.");
        }
        return service;
    }

    private static RuntimeExecutionArguments accessArguments(InfobaseReference infobase) throws BuildException {
        RuntimeExecutionArguments arguments = new RuntimeExecutionArguments();
        IInfobaseAccessManager accessManager = requiredService(IInfobaseAccessManager.class,
                "менеджер параметров доступа к информационным базам EDT");
        try {
            IInfobaseAccessSettings settings = accessManager.resolveSettings(infobase);
            arguments.setAccess(settings.access());
            arguments.setUsername(settings.userName());
            arguments.setPassword(settings.password());
        } catch (CoreException e) {
            throw new BuildException("Не удалось получить параметры доступа к информационной базе «"
                    + infobase.getName() + "»: " + describe(e), e);
        }
        return arguments;
    }

    private static String describe(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current
                && (current.getMessage() == null || current.getMessage().isEmpty())) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isEmpty() ? current.getClass().getSimpleName() : message;
    }
}
