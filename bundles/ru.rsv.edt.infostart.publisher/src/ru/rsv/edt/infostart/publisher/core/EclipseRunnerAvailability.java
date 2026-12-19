package ru.rsv.edt.infostart.publisher.core;

import org.eclipse.core.runtime.IExtensionRegistry;
import org.eclipse.core.runtime.Platform;
import org.osgi.framework.Bundle;

import ru.rsv.edt.infostart.publisher.JUnitBridgeInstaller;

/**
 * Проверка доступности edt-test-runner в работающей EDT без жёсткой зависимости ядра от него.
 *
 * <p>Гейт открыт только если установлен хост {@code ru.biatech.edt.junit}, доступна его
 * точка расширения {@code ru.biatech.edt.junit.testRunListeners} и разрешён наш fragment
 * {@code ru.rsv.edt.infostart.publisher.junit} (он ссылается на хост через Fragment-Host).</p>
 */
public final class EclipseRunnerAvailability implements RunnerAvailability {

    public static final String RUNNER_BUNDLE = "ru.biatech.edt.junit";
    public static final String LISTENER_EXTENSION_POINT = "ru.biatech.edt.junit.testRunListeners";
    public static final String INTEGRATION_BUNDLE = "ru.rsv.edt.infostart.publisher.junit";

    @Override
    public boolean isAvailable() {
        try {
            Bundle runner = Platform.getBundle(RUNNER_BUNDLE);
            if (runner == null || runner.getState() == Bundle.UNINSTALLED) {
                return false;
            }
            IExtensionRegistry registry = Platform.getExtensionRegistry();
            if (registry == null || registry.getExtensionPoint(LISTENER_EXTENSION_POINT) == null) {
                return false;
            }
            Bundle integration = Platform.getBundle(INTEGRATION_BUNDLE);
            if (integration == null) {
                return false;
            }
            int state = integration.getState();
            if (state != Bundle.RESOLVED && state != Bundle.STARTING && state != Bundle.ACTIVE) {
                return false;
            }
            // 25.1.0 не вызывает extension point TestRunListener — нужна фактически установленная подписка fragment'а.
            // Если org.eclipse.ui.startup почему-то не успел/не смог её поставить, пробуем ещё раз лениво.
            if (!JUnitBridgeState.isInstalled()) {
                JUnitBridgeInstaller.tryInstall();
            }
            return JUnitBridgeState.isInstalled();
        } catch (Throwable t) {
            // В том числе NoClassDefFoundError/LinkageError при неполной установке — гейт остаётся закрытым.
            return false;
        }
    }
}
