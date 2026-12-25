package ru.rsv.edt.infostart.publisher.core;

import org.eclipse.core.runtime.IProgressMonitor;

/**
 * Проверка и обновление привязанной к родительскому проекту ИБ из проекта расширения.
 * В рабочей среде используется реализация на API EDT; в тестах — управляемая заглушка.
 */
public interface InfobaseSyncService {

    /**
     * Быстрая проверка состояния без запуска обновления. Никогда не бросает исключений.
     *
     * @param preferredInfobaseName имя ИБ, выбранной в настройках проекта ({@code null} — автоопределение)
     */
    InfobaseSyncInfo check(ExtensionProjectInfo projectInfo, String preferredInfobaseName);

    /** Обновляет ИБ из проекта. Если ИБ уже синхронизирована — ничего не делает. */
    void synchronize(ExtensionProjectInfo projectInfo, String preferredInfobaseName, IProgressMonitor monitor)
            throws InfobaseSyncException;

    /** Заглушка по умолчанию для юнит-тестов и сред без EDT-сервисов. */
    InfobaseSyncService UNKNOWN = new InfobaseSyncService() {
        @Override
        public InfobaseSyncInfo check(ExtensionProjectInfo projectInfo, String preferredInfobaseName) {
            return InfobaseSyncInfo.unknown("Проверка синхронизации ИБ недоступна.");
        }

        @Override
        public void synchronize(ExtensionProjectInfo projectInfo, String preferredInfobaseName,
                IProgressMonitor monitor)
                throws InfobaseSyncException {
            throw new InfobaseSyncException("Синхронизация ИБ недоступна в этой конфигурации.");
        }
    };
}
