package ru.rsv.edt.infostart.publisher.core;

/**
 * Флаг того, что интеграционный fragment успешно подписался на события edt-test-runner.
 *
 * <p>В edt-test-runner 25.1.0 объявленный extension point {@code testRunListeners}
 * ({@code TestRunListener}) не вызывается из кода раннера, поэтому fragment подписывается
 * на фактически работающие {@code SessionsManager.ISessionListener} и {@code LifecycleMonitor}.
 * Пока подписка не установлена, гейт обязан оставаться закрытым (публикация без гейта невозможна).</p>
 */
public final class JUnitBridgeState {

    private static volatile boolean installed;

    private JUnitBridgeState() {
    }

    public static void markInstalled() {
        installed = true;
    }

    public static boolean isInstalled() {
        return installed;
    }
}
