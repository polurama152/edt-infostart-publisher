package ru.rsv.edt.infostart.publisher.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

/**
 * Хранение несекретных настроек проектов в одном значении {@link KeyValueStore}.
 * Формат — JSON; повреждённые данные трактуются как пустые настройки и не роняют плагин.
 *
 * <p>Ключ версии 2 (одна публикация на проект). Устаревший ключ версии 1 (несколько целей)
 * читается только для миграции через {@link #readLegacy(String)} и удаляется через
 * {@link #clearLegacy(String)}.</p>
 */
public final class ProjectSettingsRepository {

    public static final String STORE_KEY = "infostart.publisher.projects.v2";
    public static final String LEGACY_STORE_KEY = "infostart.publisher.projects.v1";

    private final KeyValueStore store;
    private final Gson gson = new Gson();

    public ProjectSettingsRepository(KeyValueStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    public synchronized ProjectSettings load(String projectName) {
        Root root = readRoot(STORE_KEY);
        ProjectSettings settings = root.projects.get(projectName);
        return settings == null ? new ProjectSettings() : settings.copy();
    }

    public synchronized void save(String projectName, ProjectSettings settings) {
        Objects.requireNonNull(projectName, "projectName");
        Objects.requireNonNull(settings, "settings");
        Root root = readRoot(STORE_KEY);
        root.projects.put(projectName, settings.copy());
        store.put(STORE_KEY, gson.toJson(root));
        store.flush();
    }

    /** Читает устаревшие настройки версии 1 для одноразовой миграции; {@code null}, если их нет. */
    public synchronized LegacySettings readLegacy(String projectName) {
        JsonObject legacyRoot = readLegacyRoot();
        if (legacyRoot == null) {
            return null;
        }
        JsonObject projects = legacyRoot.getAsJsonObject("projects");
        if (projects == null || !projects.has(projectName) || projects.get(projectName).isJsonNull()) {
            return null;
        }
        JsonObject legacy = projects.getAsJsonObject(projectName);
        if (legacy == null) {
            return null;
        }

        LegacySettings result = new LegacySettings();
        result.targets = stringList(legacy.getAsJsonArray("targets"));
        result.activeTarget = stringOrNull(legacy, "activeTarget");
        result.cfePath = stringOrNull(legacy, "cfePath");
        result.testModule = stringOrNull(legacy, "testModule");

        JsonObject lastPublished = legacy.getAsJsonObject("lastPublished");
        if (lastPublished != null) {
            Map<String, LastPublished> map = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : lastPublished.entrySet()) {
                JsonObject value = entry.getValue() == null || entry.getValue().isJsonNull()
                        ? null : entry.getValue().getAsJsonObject();
                if (value == null) {
                    continue;
                }
                String version = stringOrNull(value, "version");
                long time = value.has("publishedAtEpochMillis") && !value.get("publishedAtEpochMillis").isJsonNull()
                        ? value.get("publishedAtEpochMillis").getAsLong() : 0L;
                map.put(entry.getKey(), new LastPublished(version, time));
            }
            result.lastPublished = map;
        }
        return result;
    }

    /** Удаляет устаревшие настройки проекта после успешной миграции. */
    public synchronized void clearLegacy(String projectName) {
        JsonObject legacyRoot = readLegacyRoot();
        if (legacyRoot == null) {
            return;
        }
        JsonObject projects = legacyRoot.getAsJsonObject("projects");
        if (projects == null || !projects.has(projectName)) {
            return;
        }
        projects.remove(projectName);
        store.put(LEGACY_STORE_KEY, legacyRoot.toString());
        store.flush();
    }

    private JsonObject readLegacyRoot() {
        String json = store.get(LEGACY_STORE_KEY);
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement element = gson.fromJson(json, JsonObject.class);
            return element == null || element.isJsonNull() ? null : element.getAsJsonObject();
        } catch (JsonParseException | IllegalStateException | ClassCastException e) {
            return null;
        }
    }

    private static List<String> stringList(JsonArray array) {
        if (array == null) {
            return null;
        }
        List<String> result = new ArrayList<>();
        for (JsonElement element : array) {
            if (element != null && !element.isJsonNull()) {
                result.add(element.getAsString());
            }
        }
        return result;
    }

    private static String stringOrNull(JsonObject object, String name) {
        if (object == null || !object.has(name) || object.get(name).isJsonNull()) {
            return null;
        }
        return object.get(name).getAsString();
    }

    private Root readRoot(String key) {
        String json = store.get(key);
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

    /** Формат настроек версии 1 (несколько целей) — только для чтения при миграции. */
    static final class LegacySettings {
        List<String> targets;
        String activeTarget;
        String cfePath;
        String testModule;
        Map<String, LastPublished> lastPublished;
    }
}
