package ru.rsv.edt.infostart.publisher;

import java.lang.reflect.Method;

import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.Status;
import org.osgi.framework.Bundle;

import ru.rsv.edt.infostart.publisher.core.EclipseRunnerAvailability;
import ru.rsv.edt.infostart.publisher.core.JUnitBridgeState;

/**
 * Установка моста к edt-test-runner из ядра без жёсткой зависимости от него.
 *
 * <p>Класс {@code JUnitIntegration} лежит в fragment'е {@code ru.rsv.edt.infostart.publisher.junit}
 * (он видит внутренние классы хоста {@code ru.biatech.edt.junit}). Equinox запрещает
 * {@code Bundle.loadClass} для fragment'а («Can not load a class from a fragment bundle»),
 * поэтому класс загружается загрузчиком класса-хоста {@code ru.biatech.edt.junit}
 * (классы fragment'а входят в его class loader). Мост вызывается через reflection только
 * если тест-раннер реально установлен.</p>
 */
public final class JUnitBridgeInstaller {

    private static final String INTEGRATION_CLASS =
            "ru.rsv.edt.infostart.publisher.junit.internal.JUnitIntegration";

    private JUnitBridgeInstaller() {
    }

    /**
     * @return true, если мост установлен (или уже был установлен)
     */
    public static boolean tryInstall() {
        if (JUnitBridgeState.isInstalled()) {
            return true;
        }
        Bundle runner = null;
        try {
            runner = Platform.getBundle(EclipseRunnerAvailability.RUNNER_BUNDLE);
            if (runner == null || runner.getState() == Bundle.UNINSTALLED) {
                return false;
            }
            if (runner.getState() == Bundle.INSTALLED) {
                try {
                    // Разрешаем/активируем хост: его start регистрирует SessionsManager и LifecycleMonitor.
                    runner.start(Bundle.START_TRANSIENT);
                } catch (Throwable ignored) {
                    // возможно, разрешится позже; тогда сработает повторная попытка из isAvailable()
                }
            }
            if (Platform.getBundle(EclipseRunnerAvailability.INTEGRATION_BUNDLE) == null) {
                return false;
            }
            // ВАЖНО: не integration.loadClass(...) — Equinox для fragment'а бросает
            // ClassNotFoundException «Can not load a class from a fragment bundle».
            Class<?> integrationClass = runner.loadClass(INTEGRATION_CLASS);
            Method install = integrationClass.getMethod("install");
            install.invoke(null);
            boolean installed = JUnitBridgeState.isInstalled();
            if (installed) {
                log(IStatus.INFO, "Мост к edt-test-runner установлен (ISessionListener + LifecycleMonitor).", null);
            } else {
                log(IStatus.WARNING, "Мост к edt-test-runner не установился: JUnitIntegration.install() не отметил состояние.", null);
            }
            return installed;
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            log(IStatus.WARNING, "Не удалось установить мост к edt-test-runner ("
                    + cause.getClass().getSimpleName() + (cause.getMessage() == null ? "" : ": " + cause.getMessage())
                    + ").", t);
            return false;
        }
    }

    private static void log(int severity, String message, Throwable error) {
        try {
            Bundle core = Platform.getBundle(InfostartPublisherPlugin.PLUGIN_ID);
            if (core == null) {
                return;
            }
            ILog log = Platform.getLog(core);
            log.log(new Status(severity, InfostartPublisherPlugin.PLUGIN_ID, message, error));
        } catch (Throwable ignored) {
            // диагностика не должна влиять на работу плагина
        }
    }
}
