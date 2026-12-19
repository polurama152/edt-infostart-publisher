package ru.rsv.edt.infostart.publisher.junit.internal;

import java.util.LinkedHashMap;
import java.util.Map;

import ru.rsv.edt.infostart.publisher.core.KeyValueStore;

/** Локальное тестовое хранилище настроек для тестов fragment'а. */
final class MapKeyValueStore implements KeyValueStore {

    private final Map<String, String> values = new LinkedHashMap<>();

    @Override
    public String get(String key) {
        return values.get(key);
    }

    @Override
    public void put(String key, String value) {
        values.put(key, value);
    }

    @Override
    public void remove(String key) {
        values.remove(key);
    }

    @Override
    public void flush() {
        // память
    }
}
