package ru.rsv.edt.infostart.publisher.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Тестовая реализация защищённого хранилища с управляемой недоступностью. */
public final class InMemorySecretStore implements SecretStore {

    private final Map<String, String> values = new LinkedHashMap<>();
    private boolean throwOnAccess;

    public void setThrowOnAccess(boolean throwOnAccess) {
        this.throwOnAccess = throwOnAccess;
    }

    public boolean contains(String projectName, String targetName) {
        return values.containsKey(key(projectName, targetName));
    }

    public Map<String, String> snapshot() {
        return new LinkedHashMap<>(values);
    }

    @Override
    public String get(String projectName, String targetName) {
        checkAvailable();
        return values.get(key(projectName, targetName));
    }

    @Override
    public void put(String projectName, String targetName, String apiUrl) {
        checkAvailable();
        values.put(key(projectName, targetName), apiUrl);
    }

    @Override
    public void remove(String projectName, String targetName) {
        checkAvailable();
        values.remove(key(projectName, targetName));
    }

    private void checkAvailable() {
        if (throwOnAccess) {
            throw new SecretStorageException("Защищённое хранилище Eclipse недоступно (тест).");
        }
    }

    private static String key(String projectName, String targetName) {
        return projectName + "\u0000" + targetName;
    }
}
