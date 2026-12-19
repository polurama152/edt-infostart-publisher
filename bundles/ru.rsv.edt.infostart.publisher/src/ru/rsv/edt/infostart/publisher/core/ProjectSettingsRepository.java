package ru.rsv.edt.infostart.publisher.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

/**
 * Хранение несекретных настроек проектов в одном значении {@link KeyValueStore}.
 * Формат — JSON; повреждённые данные трактуются как пустые настройки и не роняют плагин.
 */
public final class ProjectSettingsRepository {

    public static final String STORE_KEY = "infostart.publisher.projects.v1";

    private final KeyValueStore store;
    private final Gson gson = new Gson();

    public ProjectSettingsRepository(KeyValueStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    public synchronized ProjectSettings load(String projectName) {
        Root root = readRoot();
        ProjectSettings settings = root.projects.get(projectName);
        return settings == null ? new ProjectSettings() : settings.copy();
    }

    public synchronized void save(String projectName, ProjectSettings settings) {
        Objects.requireNonNull(projectName, "projectName");
        Objects.requireNonNull(settings, "settings");
        Root root = readRoot();
        root.projects.put(projectName, settings.copy());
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
            if (root.projects == null) {
                root.projects = new LinkedHashMap<>();
            }
            return root;
        } catch (JsonParseException | ClassCastException e) {
            return new Root();
        }
    }

    private static final class Root {
        Map<String, ProjectSettings> projects = new LinkedHashMap<>();
    }
}
