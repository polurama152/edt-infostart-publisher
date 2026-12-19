package ru.rsv.edt.infostart.publisher.core;

/**
 * Минимальное хранилище «ключ — значение» для несекретных настроек плагина.
 * В EDT это узел workspace preferences; в тестах — карта в памяти.
 */
public interface KeyValueStore {

    String get(String key);

    void put(String key, String value);

    void remove(String key);

    void flush();
}
