package ru.rsv.edt.infostart.publisher.core;

/**
 * Несекретные настройки публикации одного проекта (сериализуются в workspace preferences).
 * Одна публикация: путь к .cfe, тестовый модуль YAxUnit и последняя успешно опубликованная версия.
 * API-ссылка сюда не входит — она хранится только в Eclipse Secure Storage.
 */
public final class ProjectSettings {

    private String cfePath;
    private String testModule;
    private LastPublished lastPublished;

    public String getCfePath() {
        return cfePath;
    }

    void setCfePathValue(String cfePath) {
        this.cfePath = cfePath;
    }

    public String getTestModule() {
        return testModule;
    }

    void setTestModuleValue(String testModule) {
        this.testModule = testModule;
    }

    public LastPublished getLastPublished() {
        return lastPublished == null ? null : lastPublished.copy();
    }

    void setLastPublishedValue(LastPublished lastPublished) {
        this.lastPublished = lastPublished == null ? null : lastPublished.copy();
    }

    /** Глубокая копия для безопасного чтения/записи через репозиторий. */
    public ProjectSettings copy() {
        ProjectSettings copy = new ProjectSettings();
        copy.cfePath = cfePath;
        copy.testModule = testModule;
        copy.lastPublished = lastPublished == null ? null : lastPublished.copy();
        return copy;
    }
}
