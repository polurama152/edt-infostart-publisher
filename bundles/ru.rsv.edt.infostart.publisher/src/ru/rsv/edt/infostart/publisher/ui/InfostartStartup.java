package ru.rsv.edt.infostart.publisher.ui;

import org.eclipse.ui.IStartup;

import ru.rsv.edt.infostart.publisher.JUnitBridgeInstaller;

/**
 * Ранняя инициализация при старте workbench: подписывает fragment на события edt-test-runner,
 * если он установлен. Без тест-раннера ничего не делает.
 */
public final class InfostartStartup implements IStartup {

    @Override
    public void earlyStartup() {
        try {
            JUnitBridgeInstaller.tryInstall();
        } catch (Throwable ignored) {
            // Плагин не должен мешать запуску EDT; при ошибке гейт останется закрытым.
        }
    }
}
