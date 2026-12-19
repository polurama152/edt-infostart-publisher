package ru.rsv.edt.infostart.publisher.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

/**
 * Хранение последнего результата YAxUnit по проекту и имени конфигурации запуска
 * в workspace preferences (через {@link KeyValueStore}).
 */
public final class TestRunRepository {

    public static final String STORE_KEY = "infostart.publisher.testruns.v1";

    private final KeyValueStore store;
    private final Gson gson = new Gson();

    public TestRunRepository(KeyValueStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    public synchronized TestRunRecord get(String projectName, String launchConfiguration) {
        if (projectName == null || launchConfiguration == null) {
            return null;
        }
        Root root = readRoot();
        Map<String, TestRunRecord> byLaunch = root.runs.get(projectName);
        if (byLaunch == null) {
            return null;
        }
        return byLaunch.get(launchConfiguration);
    }

    public synchronized void put(TestRunRecord record) {
        Objects.requireNonNull(record, "record");
        if (record.projectName == null || record.launchConfiguration == null) {
            throw new IllegalArgumentException("У результата прогона должны быть имя проекта и конфигурации запуска.");
        }
        Root root = readRoot();
        root.runs.computeIfAbsent(record.projectName, key -> new LinkedHashMap<>())
                .put(record.launchConfiguration, copy(record));
        store.put(STORE_KEY, gson.toJson(root));
        store.flush();
    }

    private Root readRoot() {
        String json = store.get(STORE_KEY);
        if (json == null || json.trim().isEmpty()) {
            return new Root();
        }
        try {
            Root root = gson.fromJson(json, Root.class);
            if (root == null) {
                return new Root();
            }
            if (root.runs == null) {
                root.runs = new LinkedHashMap<>();
            }
            return root;
        } catch (JsonParseException | ClassCastException e) {
            return new Root();
        }
    }

    private static TestRunRecord copy(TestRunRecord source) {
        TestRunRecord target = new TestRunRecord();
        target.projectName = source.projectName;
        target.launchConfiguration = source.launchConfiguration;
        target.finishedAtEpochMillis = source.finishedAtEpochMillis;
        target.passed = source.passed;
        target.skipped = source.skipped;
        target.failures = source.failures;
        target.errors = source.errors;
        target.notRun = source.notRun;
        target.completed = source.completed;
        target.terminated = source.terminated;
        target.sourceFingerprint = source.sourceFingerprint;
        return target;
    }

    private static final class Root {
        Map<String, Map<String, TestRunRecord>> runs = new LinkedHashMap<>();
    }
}
