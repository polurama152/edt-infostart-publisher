package ru.rsv.edt.infostart.publisher.core;

import java.nio.file.Path;

/**
 * Шлюз отправки файла в API Инфостарта. Рабочая реализация — {@link InfostartApiClient};
 * в интеграционных тестах сценария используется управляемая заглушка.
 */
@FunctionalInterface
public interface PublicationGateway {

    PublishResult publish(ApiUrl apiUrl, String version, Path cfeFile);
}
