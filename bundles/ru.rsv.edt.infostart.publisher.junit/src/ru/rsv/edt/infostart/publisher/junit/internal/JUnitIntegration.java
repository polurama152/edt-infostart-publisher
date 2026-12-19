package ru.rsv.edt.infostart.publisher.junit.internal;

import org.eclipse.core.runtime.Platform;
import org.osgi.framework.Bundle;

import ru.biatech.edt.junit.TestViewerPlugin;
import ru.biatech.edt.junit.launcher.lifecycle.LifecycleMonitor;
import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;
import ru.rsv.edt.infostart.publisher.PublisherServices;
import ru.rsv.edt.infostart.publisher.core.JUnitBridgeState;

/**
 * Точка входа интеграционного fragment'а. Вызывается ядром через загрузчик fragment'а
 * при старте workbench ({@code org.eclipse.ui.startup} -> {@code JUnitBridgeInstaller}).
 *
 * <p>В edt-test-runner 25.1.0 extension point {@code testRunListeners} не вызывается,
 * поэтому подписываемся на реальные события раннера: {@code SessionsManager}
 * ({@code ISessionListener.sessionAdded}) и {@code LifecycleMonitor} (старт/завершение/отмена).</p>
 */
public final class JUnitIntegration {

    private static volatile boolean installed;

    private JUnitIntegration() {
    }

    public static synchronized void install() {
        if (installed) {
            return;
        }
        InfostartPublisherPlugin plugin = InfostartPublisherPlugin.getDefault();
        if (plugin == null) {
            try {
                Bundle core = Platform.getBundle(InfostartPublisherPlugin.PLUGIN_ID);
                if (core != null) {
                    core.start(Bundle.START_TRANSIENT);
                }
            } catch (Throwable ignored) {
                // ниже повторно проверим getDefault()
            }
            plugin = InfostartPublisherPlugin.getDefault();
        }
        if (plugin == null) {
            return;
        }
        PublisherServices services = plugin.services();
        SessionBridge bridge = new SessionBridge(services.testRunRecorder());
        // Важен порядок: сначала гарантируем активацию хоста (SessionsManager.start() уже
        // зарегистрировал свой LifecycleListener), затем добавляем наши слушатели.
        TestViewerPlugin.core().getSessionsManager().addTestRunSessionListener(bridge);
        LifecycleMonitor.addListener(bridge);
        JUnitBridgeState.markInstalled();
        installed = true;
    }

    public static boolean isInstalled() {
        return installed;
    }
}
