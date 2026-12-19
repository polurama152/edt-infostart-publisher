package ru.rsv.edt.infostart.publisher.core;

/**
 * Защищённое хранилище API-ссылок целей публикации.
 * Реализация в EDT — Eclipse Secure Storage; ключ строится из проекта и имени цели.
 */
public interface SecretStore {

    /**
     * @return сохранённая API-ссылка или {@code null}, если её нет
     * @throws SecretStorageException если хранилище недоступно
     */
    String get(String projectName, String targetName);

    /**
     * @throws SecretStorageException если хранилище недоступно; открытым текстом ссылка не сохраняется
     */
    void put(String projectName, String targetName, String apiUrl);

    void remove(String projectName, String targetName);
}
