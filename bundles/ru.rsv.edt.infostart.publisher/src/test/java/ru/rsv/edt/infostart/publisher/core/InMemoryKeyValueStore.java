package ru.rsv.edt.infostart.publisher.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Тестовое хранилище несекретных настроек — карта в памяти. */
public final class InMemoryKeyValueStore implements KeyValueStore {

    private final Map<String, String> values = new LinkedHashMap<>();
    private int flushCount;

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
        flushCount++;
    }

    public int getFlushCount() {
        return flushCount;
    }

    /** Снимок всех сохранённых значений (для проверки отсутствия секрета). */
    public Map<String, String> snapshot() {
        return new LinkedHashMap<>(values);
    }

    public String allText() {
        return String.join("\n", values.values());
    }
}
