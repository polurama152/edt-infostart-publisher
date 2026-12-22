package ru.rsv.edt.infostart.publisher.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Несекретные настройки публикации одного проекта (сериализуются в workspace preferences).
 * API-ссылки здесь отсутствуют намеренно: они хранятся только в Eclipse Secure Storage.
 */
public final class ProjectSettings {

    private List<String> targets = new ArrayList<>();
    private String activeTarget;
    private String cfePath;
    private String yaxunitLaunchConfig;
    private String testExtension;
    private String testModule;
    private Map<String, LastPublished> lastPublished = new LinkedHashMap<>();

    public List<String> getTargets() {
        return new ArrayList<>(targets);
    }

    /** Изменяемый список для сервиса настроек (тот же пакет). */
    List<String> targetsMutable() {
        if (targets == null) {
            targets = new ArrayList<>();
        }
        return targets;
    }

    public String getActiveTarget() {
        return activeTarget;
    }

    void setActiveTargetValue(String activeTarget) {
        this.activeTarget = activeTarget;
    }

    public String getCfePath() {
        return cfePath;
    }

    void setCfePathValue(String cfePath) {
        this.cfePath = cfePath;
    }

    public String getYaxunitLaunchConfig() {
        return yaxunitLaunchConfig;
    }

    void setYaxunitLaunchConfigValue(String yaxunitLaunchConfig) {
        this.yaxunitLaunchConfig = yaxunitLaunchConfig;
    }

    public String getTestExtension() {
        return testExtension;
    }

    void setTestExtensionValue(String testExtension) {
        this.testExtension = testExtension;
    }

    public String getTestModule() {
        return testModule;
    }

    void setTestModuleValue(String testModule) {
        this.testModule = testModule;
    }

    public LastPublished getLastPublished(String target) {
        if (target == null || lastPublished == null) {
            return null;
        }
        LastPublished value = lastPublished.get(target);
        return value == null ? null : value.copy();
    }

    Map<String, LastPublished> lastPublishedMutable() {
        if (lastPublished == null) {
            lastPublished = new LinkedHashMap<>();
        }
        return lastPublished;
    }

    void setLastPublishedValue(String target, LastPublished value) {
        if (value == null) {
            lastPublishedMutable().remove(target);
        } else {
            lastPublishedMutable().put(target, value);
        }
    }

    /** Глубокая копия для безопасного чтения/записи через репозиторий. */
    public ProjectSettings copy() {
        ProjectSettings copy = new ProjectSettings();
        copy.targets = new ArrayList<>(targets == null ? List.of() : targets);
        copy.activeTarget = activeTarget;
        copy.cfePath = cfePath;
        copy.yaxunitLaunchConfig = yaxunitLaunchConfig;
        copy.testExtension = testExtension;
        copy.testModule = testModule;
        copy.lastPublished = new LinkedHashMap<>();
        if (lastPublished != null) {
            for (Map.Entry<String, LastPublished> entry : lastPublished.entrySet()) {
                if (entry.getValue() != null) {
                    copy.lastPublished.put(entry.getKey(), entry.getValue().copy());
                }
            }
        }
        return copy;
    }
}
