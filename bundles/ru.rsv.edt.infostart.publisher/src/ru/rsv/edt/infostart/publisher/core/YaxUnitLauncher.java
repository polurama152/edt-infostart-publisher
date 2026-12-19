package ru.rsv.edt.infostart.publisher.core;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.ILaunch;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.debug.core.ILaunchManager;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;

/**
 * Программный запуск сохранённой конфигурации YAxUnit (edt-test-runner 25.x) из нашего диалога.
 *
 * <p>Используется тот же механизм Eclipse Debug, что и у штатной команды Run: EDT обновляет
 * информационную базу из проекта, запускает клиент 1С и передаёт результат сессии в
 * {@code SessionsManager}; наш {@code SessionBridge} записывает итог в гейт.</p>
 */
public final class YaxUnitLauncher {

    /** Префикс типа launch-конфигураций edt-test-runner. */
    public static final String TEST_LAUNCH_TYPE_PREFIX = "ru.biatech.edt.junit.";

    private YaxUnitLauncher() {
    }

    /**
     * Запускает конфигурацию YAxUnit по её отображаемому имени (как в настройках проекта).
     *
     * @return созданный Eclipse launch (управление ожиданием — на стороне вызывающего)
     * @throws CoreException если конфигурация не найдена или запуск не удалось инициировать
     */
    public static ILaunch launch(String launchConfigurationName, IProgressMonitor monitor) throws CoreException {
        String name = launchConfigurationName == null ? "" : launchConfigurationName.trim();
        if (name.isEmpty()) {
            throw new CoreException(new Status(IStatus.ERROR, InfostartPublisherPlugin.PLUGIN_ID,
                    "Не задана конфигурация запуска YAxUnit. Откройте «Настройки…» и укажите её имя."));
        }
        ILaunchConfiguration configuration = findConfiguration(name);
        if (configuration == null) {
            throw new CoreException(new Status(IStatus.ERROR, InfostartPublisherPlugin.PLUGIN_ID,
                    "Не найдена конфигурация запуска YAxUnit с именем «" + name
                            + "». Откройте «Настройки…» и укажите точное имя существующей конфигурации запуска."));
        }
        return configuration.launch(ILaunchManager.RUN_MODE, monitor);
    }

    private static ILaunchConfiguration findConfiguration(String name) throws CoreException {
        ILaunchManager manager = DebugPlugin.getDefault() == null ? null : DebugPlugin.getDefault().getLaunchManager();
        if (manager == null) {
            return null;
        }
        for (ILaunchConfiguration configuration : manager.getLaunchConfigurations()) {
            try {
                if (!name.equals(configuration.getName())) {
                    continue;
                }
                String typeId = configuration.getType() == null ? null : configuration.getType().getIdentifier();
                if (typeId != null && typeId.startsWith(TEST_LAUNCH_TYPE_PREFIX)) {
                    return configuration;
                }
            } catch (CoreException ignored) {
                // повреждённая/недоступная конфигурация — ищем дальше
            }
        }
        return null;
    }
}
