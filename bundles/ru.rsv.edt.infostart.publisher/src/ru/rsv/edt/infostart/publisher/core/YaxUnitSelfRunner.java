package ru.rsv.edt.infostart.publisher.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.Platform;
import org.eclipse.emf.ecore.EObject;
import org.osgi.framework.Bundle;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.e1c.g5.dt.applications.ApplicationException;
import com.e1c.g5.dt.applications.ExecutionContext;
import com.e1c.g5.dt.applications.IApplication;
import com.e1c.g5.dt.applications.IApplicationManager;
import com.e1c.g5.dt.applications.LifecycleState;
import com.e1c.g5.dt.applications.wst.IServerApplication;
import com._1c.g5.designer.ssh.client.operation.IDbStructureChange;
import com._1c.g5.v8.dt.core.platform.IDependentProject;
import com._1c.g5.v8.dt.core.platform.IV8Project;
import com._1c.g5.v8.dt.core.platform.IV8ProjectManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAccessManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAccessSettings;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAssociation;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAssociationManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.IInfobaseConfigurationChange;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.IInfobaseSynchronizationManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.IInfobaseUpdateCallback;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.IInfobaseUpdateConflictResolver;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.InfobaseConflictResolution;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.InfobaseConflictResolutionResult;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.InfobaseEqualityState;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.v2.IInfobaseSynchronizationFlow;
import com._1c.g5.v8.dt.platform.services.core.runtimes.RuntimeInstallations;
import com._1c.g5.v8.dt.platform.services.core.runtimes.environments.IResolvableRuntimeInstallation;
import com._1c.g5.v8.dt.platform.services.core.runtimes.environments.IResolvableRuntimeInstallationManager;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.ComponentExecutorInfo;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.ILaunchableRuntimeComponent;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.IRuntimeComponentManager;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.IRuntimeComponentTypes;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.IThickClientLauncher;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.IThinClientLauncher;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.RuntimeExecutionException;
import com._1c.g5.v8.dt.platform.services.core.runtimes.execution.RuntimeExecutionArguments;
import com._1c.g5.v8.dt.platform.services.model.InfobaseReference;
import com._1c.g5.v8.dt.platform.services.model.InfobaseType;
import com._1c.g5.v8.dt.platform.services.model.RuntimeInstallation;
import com._1c.g5.v8.dt.platform.version.IRuntimeVersionSupport;
import com._1c.g5.v8.dt.platform.version.Version;
import com._1c.g5.wiring.ServiceAccess;
import com._1c.g5.wiring.ServiceSupplier;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;

/**
 * Самостоятельный запуск YAxUnit без edt-test-runner:
 * обновляет привязанную ИБ из проекта, запускает 1С с параметром
 * {@code RunUnitTests=<xUnitParams.json>} и читает сформированный jUnit-отчёт.
 *
 * <p>Классы edt-test-runner не используются: запуск выполняется публичными API EDT
 * (пакеты экспортированы), параметры — по документации YAxUnit.</p>
 */
public final class YaxUnitSelfRunner {

    private static final long DEFAULT_TIMEOUT_MILLIS = 5L * 60L * 1000L;

    public static final class Result {
        public final int tests;
        public final int passed;
        public final int skipped;
        public final int failures;
        public final int errors;
        public final Path reportFile;

        Result(int tests, int passed, int skipped, int failures, int errors, Path reportFile) {
            this.tests = tests;
            this.passed = passed;
            this.skipped = skipped;
            this.failures = failures;
            this.errors = errors;
            this.reportFile = reportFile;
        }

        public boolean isSuccessful() {
            return tests > 0 && passed > 0 && failures == 0 && errors == 0;
        }

        public String getMessage() {
            return "пройдено " + passed + ", пропущено " + skipped
                    + ", падений " + failures + ", ошибок " + errors
                    + " (всего тестов " + tests + ")";
        }
    }

    public static final class SelfTestException extends Exception {
        private static final long serialVersionUID = 1L;

        public SelfTestException(String message) {
            super(message);
        }

        public SelfTestException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private final long timeoutMillis;

    public YaxUnitSelfRunner() {
        this(DEFAULT_TIMEOUT_MILLIS);
    }

    public YaxUnitSelfRunner(long timeoutMillis) {
        this.timeoutMillis = timeoutMillis;
    }

    public Result run(ExtensionProjectInfo projectInfo, String extensionName, String moduleName,
            IProgressMonitor monitor) throws SelfTestException {
        return run(projectInfo, extensionName, moduleName, null, monitor);
    }

    /**
     * @param preferredInfobaseName имя ИБ, выбранной в настройках проекта
     *                              ({@code null} — автоопределение по привязке)
     */
    public Result run(ExtensionProjectInfo projectInfo, String extensionName, String moduleName,
            String preferredInfobaseName, IProgressMonitor monitor) throws SelfTestException {
        if (projectInfo == null) {
            throw new SelfTestException("Не переданы данные проекта.");
        }
        if (moduleName == null || moduleName.trim().isEmpty()) {
            throw new SelfTestException("Не задан тестовый модуль YAxUnit.");
        }
        String extension = extensionName == null || extensionName.trim().isEmpty()
                ? projectInfo.getExtensionName() : extensionName.trim();
        IProject project = projectInfo.getProject();
        if (project == null || !project.exists()) {
            throw new SelfTestException("Проект «" + projectInfo.getProjectName() + "» не открыт в workspace.");
        }

        IProgressMonitor m = monitor == null ? new NullProgressMonitor() : monitor;
        Path workDir = workDir(projectInfo);
        Path paramsFile = workDir.resolve("xUnitParams.json");
        Path reportFile = workDir.resolve("junit.xml");
        try {
            Files.createDirectories(workDir);
            Files.deleteIfExists(reportFile);
        } catch (IOException e) {
            throw new SelfTestException("Не удалось подготовить каталог для YAxUnit: " + workDir, e);
        }

        m.beginTask("Прогон YAxUnit", 100);
        try {
            IProject parentProject = findParentProject(project);
            InfobaseReference infobase;
            try {
                infobase = InfobaseResolver.resolve(project, parentProject, preferredInfobaseName);
            } catch (InfobaseResolver.ResolutionException e) {
                throw new SelfTestException(e.getMessage(), e);
            }
            boolean standaloneServer = InfobaseResolver.isStandaloneServer(project, parentProject, infobase);
            if (standaloneServer) {
                // Базу автономного сервера держит сам сервер; конфигуратор (listConfigurationExtensions
                // и updateInfobase) открывает её эксклюзивно и блокирует последующий вход тонкого клиента.
                // Синхронизацию пользователь выполняет отдельно («Синхронизировать ИБ» /
                // «Обновить приложения» EDT), а здесь запускаем уже существующее приложение сервера.
                m.subTask("Запуск YAxUnit на автономном сервере «" + infobase.getName() + "»");
            } else {
                m.subTask("Проверка размещения расширения YAxUnit в информационной базе «" + infobase.getName() + "»");
                ensureYaxUnitInstalled(project, infobase);
                m.subTask("Обновление информационной базы «" + infobase.getName() + "» из проекта");
                updateInfobase(project, infobase, m);
            }
            if (m.isCanceled()) {
                throw new SelfTestException("Прогон отменён.");
            }
            m.worked(20);

            writeParams(paramsFile, reportFile, extension, moduleName.trim());
            m.worked(5);

            m.subTask("Запуск 1С с YAxUnit");
            Process process;
            if (standaloneServer) {
                process = launchStandaloneServerClient(project, parentProject, infobase, paramsFile, m);
            } else {
                process = launchClient(project, infobase, paramsFile);
            }
            boolean finished;
            try {
                finished = process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
                throw new SelfTestException("Прогон YAxUnit прерван.", e);
            }
            if (!finished) {
                process.destroyForcibly();
                throw new SelfTestException("Прогон YAxUnit не завершился за 5 минут.");
            }
            m.worked(50);

            Result result = parseReport(reportFile);
            m.done();
            return result;
        } catch (SelfTestException e) {
            throw e;
        } catch (Throwable t) {
            throw new SelfTestException("Не удалось выполнить прогон YAxUnit: " + describe(t), t);
        }
    }

    Path workDir(ExtensionProjectInfo projectInfo) {
        Bundle bundle = InfostartPublisherPlugin.getDefault().getBundle();
        return Platform.getStateLocation(bundle).append("yaxunit")
                .append(projectInfo.getProjectName()).toFile().toPath();
    }

    private void updateInfobase(IProject project, InfobaseReference infobase, IProgressMonitor monitor)
            throws SelfTestException {
        IInfobaseSynchronizationManager sync = requiredService(IInfobaseSynchronizationManager.class,
                "сервис синхронизации информационных баз EDT");
        try {
            if (sync.getEqualityState(project, infobase) == InfobaseEqualityState.EQUAL) {
                return;
            }
            IStatus status = sync.updateInfobase(project, infobase, new SilentInfobaseUpdateCallback(), true, monitor);
            if (status != null && !status.isOK()) {
                throw new SelfTestException("Обновление ИБ завершилось ошибкой: " + status.getMessage());
            }
        } catch (SelfTestException e) {
            throw e;
        } catch (Throwable t) {
            throw new SelfTestException("Не удалось обновить информационную базу: " + describe(t), t);
        }
    }

    private void writeParams(Path paramsFile, Path reportFile, String extension, String module) throws IOException {
        JsonObject filter = new JsonObject();
        JsonArray extensions = new JsonArray();
        extensions.add(extension);
        filter.add("extensions", extensions);
        JsonArray modules = new JsonArray();
        modules.add(module);
        filter.add("modules", modules);

        JsonObject logging = new JsonObject();
        logging.addProperty("console", false);

        JsonObject root = new JsonObject();
        root.add("filter", filter);
        root.addProperty("reportPath", reportFile.toAbsolutePath().toString());
        root.addProperty("reportFormat", "jUnit");
        root.addProperty("closeAfterTests", true);
        root.addProperty("showReport", false);
        root.add("logging", logging);

        Files.write(paramsFile, root.toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Запуск тонкого клиента через приложение автономного сервера, которое EDT уже держит.
     * Не создаёт WEB-ИБ и не просит пользователя публиковать HTTP: EDT сам берёт адрес
     * работающего сервера у {@code ServerApplication.*}.
     */
    private Process launchStandaloneServerClient(IProject project, IProject parentProject, InfobaseReference infobase,
            Path paramsFile, IProgressMonitor monitor) throws SelfTestException {
        IServerApplication application;
        try {
            application = InfobaseResolver.standaloneServerApplication(project, parentProject, infobase);
        } catch (InfobaseResolver.ResolutionException e) {
            throw new SelfTestException(e.getMessage(), e);
        }
        IApplicationManager applications = requiredService(IApplicationManager.class,
                "менеджер приложений EDT");
        try {
            LifecycleState state = applications.getLifecycleState(application);
            if (state == LifecycleState.STOPPED || state == LifecycleState.STOPPING
                    || state == LifecycleState.ERROR) {
                throw new SelfTestException("Автономный сервер «" + infobase.getName()
                        + "» сейчас не запущен (состояние: " + state
                        + "). Запустите его в EDT и повторите прогон YAxUnit.");
            }
            RuntimeExecutionArguments arguments = accessArguments(infobase);
            arguments.setStartupOption("RunUnitTests=" + paramsFile.toAbsolutePath());
            arguments.setDisableStartupMessages(true);
            ExecutionContext context = new ExecutionContext();
            context.setProperty(IApplication.CONTEXT_CLIENT_TYPE, IRuntimeComponentTypes.THIN_CLIENT);
            context.setProperty(IApplication.CONTEXT_CLIENT_ARGUMENTS, arguments);
            Optional<Process> started = applications.start(application, context, monitor);
            if (started == null || started.isEmpty()) {
                throw new SelfTestException("EDT не вернул процесс тонкого клиента для автономного сервера «"
                        + infobase.getName() + "».");
            }
            return started.get();
        } catch (SelfTestException e) {
            throw e;
        } catch (ApplicationException e) {
            throw new SelfTestException("Не удалось запустить 1С на автономном сервере «"
                    + infobase.getName() + "»: " + describe(e), e);
        }
    }

    private Process launchClient(IProject project, InfobaseReference infobase, Path paramsFile)
            throws SelfTestException {
        IRuntimeVersionSupport runtimeVersions = requiredService(IRuntimeVersionSupport.class,
                "сервис версий платформы EDT");
        Version version = runtimeVersions.getRuntimeVersion(project);
        if (version == null) {
            throw new SelfTestException("Не удалось определить версию платформы 1С проекта.");
        }
        IResolvableRuntimeInstallationManager installations = requiredService(
                IResolvableRuntimeInstallationManager.class, "менеджер установок платформы 1С");
        IResolvableRuntimeInstallation resolved = installations.resolveByVersionOrMask(
                RuntimeInstallations.ENTERPRISE_PLATFORM, version.toString());
        RuntimeInstallation installation = resolved.resolve(
                List.of(IRuntimeComponentTypes.THIN_CLIENT), infobase.getAppArch());
        if (installation == null) {
            throw new SelfTestException("Не найден тонкий клиент 1С для версии " + version + ".");
        }
        IRuntimeComponentManager components = requiredService(IRuntimeComponentManager.class,
                "менеджер компонентов платформы 1С");
        ComponentExecutorInfo<ILaunchableRuntimeComponent, IThinClientLauncher> launcher;
        try {
            launcher = components.resolveExecutor(ILaunchableRuntimeComponent.class, IThinClientLauncher.class,
                    installation, IRuntimeComponentTypes.THIN_CLIENT);
        } catch (RuntimeExecutionException e) {
            throw new SelfTestException("Не удалось получить тонкий клиент 1С: " + describe(e), e);
        }
        if (launcher == null || launcher.getComponent() == null || launcher.getExecutor() == null) {
            throw new SelfTestException("Не удалось получить тонкий клиент 1С.");
        }

        RuntimeExecutionArguments arguments = accessArguments(infobase);
        arguments.setStartupOption("RunUnitTests=" + paramsFile.toAbsolutePath());
        arguments.setDisableStartupMessages(true);
        try {
            return launcher.getExecutor().startClientByInfobaseReference(
                    launcher.getComponent(), infobase, arguments);
        } catch (RuntimeExecutionException e) {
            throw new SelfTestException("Не удалось запустить 1С для YAxUnit: " + describe(e), e);
        }
    }

    /**
     * Быстрая проверка до обновления ИБ и запуска 1С: в базе должно быть установлено
     * расширение YAxUnit. Имя расширения по метаданным YAxUnit — {@code YAXUNIT}.
     */
    private void ensureYaxUnitInstalled(IProject project, InfobaseReference infobase)
            throws SelfTestException {
        IRuntimeVersionSupport runtimeVersions = requiredService(IRuntimeVersionSupport.class,
                "сервис версий платформы EDT");
        Version version = runtimeVersions.getRuntimeVersion(project);
        if (version == null) {
            throw new SelfTestException("Не удалось определить версию платформы 1С проекта.");
        }
        IResolvableRuntimeInstallationManager installations = requiredService(
                IResolvableRuntimeInstallationManager.class, "менеджер установок платформы 1С");
        IResolvableRuntimeInstallation resolved = installations.resolveByVersionOrMask(
                RuntimeInstallations.ENTERPRISE_PLATFORM, version.toString());
        RuntimeInstallation installation = resolved.resolve(
                List.of(IRuntimeComponentTypes.THICK_CLIENT), infobase.getAppArch());
        if (installation == null) {
            throw new SelfTestException("Не найден толстый клиент 1С для версии " + version
                    + " — без него невозможно проверить наличие YAxUnit в ИБ.");
        }
        IRuntimeComponentManager components = requiredService(IRuntimeComponentManager.class,
                "менеджер компонентов платформы 1С");
        ComponentExecutorInfo<ILaunchableRuntimeComponent, IThickClientLauncher> launcher;
        try {
            launcher = components.resolveExecutor(ILaunchableRuntimeComponent.class, IThickClientLauncher.class,
                    installation, IRuntimeComponentTypes.THICK_CLIENT);
        } catch (RuntimeExecutionException e) {
            throw new SelfTestException("Не удалось получить толстый клиент 1С для проверки YAxUnit: "
                    + describe(e), e);
        }
        if (launcher == null || launcher.getComponent() == null || launcher.getExecutor() == null) {
            throw new SelfTestException("Не удалось получить толстый клиент 1С для проверки YAxUnit.");
        }

        RuntimeExecutionArguments arguments = accessArguments(infobase);
        arguments.setDisableStartupMessages(true);
        List<String> extensionNames;
        try {
            extensionNames = launcher.getExecutor().listConfigurationExtensions(
                    launcher.getComponent(), infobase, arguments);
        } catch (RuntimeExecutionException e) {
            throw new SelfTestException("Не удалось получить список расширений ИБ «" + infobase.getName()
                    + "»: " + describe(e), e);
        }
        if (!containsYaxUnitExtension(extensionNames)) {
            throw new SelfTestException("В информационной базе «" + infobase.getName()
                    + "» не установлено расширение YAxUnit (ожидается расширение YAXUNIT). "
                    + "Установите YAxUnit или публикуйте файл без прогона тестов.");
        }
    }

    static boolean containsYaxUnitExtension(List<String> extensionNames) {
        if (extensionNames == null) {
            return false;
        }
        for (String name : extensionNames) {
            if (name != null && name.trim().equalsIgnoreCase("YAXUNIT")) {
                return true;
            }
        }
        return false;
    }

    static Result parseReport(Path reportFile) throws SelfTestException {
        try {
            if (!Files.isRegularFile(reportFile) || Files.size(reportFile) == 0L) {
                throw new SelfTestException("YAxUnit не сформировал отчёт " + reportFile + ".");
            }
            Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(reportFile.toFile());
            NodeList suites = document.getElementsByTagName("testsuite");
            int tests = 0, failures = 0, errors = 0, skipped = 0;
            for (int i = 0; i < suites.getLength(); i++) {
                Element suite = (Element) suites.item(i);
                tests += intAttr(suite, "tests");
                failures += intAttr(suite, "failures");
                errors += intAttr(suite, "errors");
                skipped += intAttr(suite, "skipped") + intAttr(suite, "disabled");
            }
            if (tests <= 0) {
                throw new SelfTestException("В отчёте YAxUnit нет выполненных тестов.");
            }
            int passed = tests - failures - errors - skipped;
            return new Result(tests, Math.max(0, passed), skipped, failures, errors, reportFile);
        } catch (SelfTestException e) {
            throw e;
        } catch (Throwable t) {
            throw new SelfTestException("Не удалось прочитать отчёт YAxUnit: " + describe(t), t);
        }
    }

    private static int intAttr(Element element, String name) {
        String value = element.getAttribute(name);
        if (value == null || value.trim().isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private RuntimeExecutionArguments accessArguments(InfobaseReference infobase) throws SelfTestException {
        RuntimeExecutionArguments arguments = new RuntimeExecutionArguments();
        IInfobaseAccessManager accessManager = requiredService(IInfobaseAccessManager.class,
                "менеджер параметров доступа к информационным базам EDT");
        try {
            IInfobaseAccessSettings settings = accessManager.resolveSettings(infobase);
            arguments.setAccess(settings.access());
            arguments.setUsername(settings.userName());
            arguments.setPassword(settings.password());
        } catch (CoreException e) {
            throw new SelfTestException("Не удалось получить параметры доступа к ИБ «"
                    + infobase.getName() + "»: " + describe(e), e);
        }
        return arguments;
    }

    private IProject findParentProject(IProject project) throws SelfTestException {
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
            throw new SelfTestException("Не удалось определить родительский проект конфигурации.", e);
        }
        return project;
    }

    private static <T> T requiredService(Class<T> type, String description) throws SelfTestException {
        T service = null;
        try {
            service = ServiceAccess.get(type);
        } catch (Throwable ignored) {
            // попробуем через поставщика сервисов плагина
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
            throw new SelfTestException("Недоступен " + description + " (" + type.getSimpleName() + ").");
        }
        return service;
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
