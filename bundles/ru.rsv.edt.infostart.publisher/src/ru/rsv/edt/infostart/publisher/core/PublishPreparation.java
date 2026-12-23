package ru.rsv.edt.infostart.publisher.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Снимок состояния публикации для диалога: проект, версия, цель, файл .cfe, гейт YAxUnit
 * и полный список причин, по которым публикация сейчас недоступна.
 */
public final class PublishPreparation {

    public final String projectName;
    public final Path projectPath;
    public final String extensionName;
    public final String version;
    public final String targetName;
    public final List<String> targetNames;
    public final String launchConfiguration;
    public final String cfePathText;
    public final CfeFileInfo cfeFile;
    public final GateResult gate;
    /** Состояние синхронизации привязанной ИБ с проектом (проверка EDT). */
    public final InfobaseSyncInfo infobaseSync;
    public final boolean ready;
    public final List<String> blockers;
    public final boolean repeatVersion;
    public final LastPublished lastPublished;
    public final String staleCfeWarning;
    public final String apiUrlMasked;

    public PublishPreparation(String projectName, Path projectPath, String extensionName, String version,
            String targetName, List<String> targetNames, String launchConfiguration, String cfePathText,
            CfeFileInfo cfeFile, GateResult gate, InfobaseSyncInfo infobaseSync, List<String> blockers,
            LastPublished lastPublished,
            String staleCfeWarning, String apiUrlMasked) {
        this.projectName = projectName;
        this.projectPath = projectPath;
        this.extensionName = extensionName;
        this.version = version;
        this.targetName = targetName;
        this.targetNames = Collections.unmodifiableList(new ArrayList<>(targetNames == null ? List.of() : targetNames));
        this.launchConfiguration = launchConfiguration;
        this.cfePathText = cfePathText;
        this.cfeFile = cfeFile;
        this.gate = gate;
        this.infobaseSync = infobaseSync;
        this.blockers = Collections.unmodifiableList(new ArrayList<>(blockers == null ? List.of() : blockers));
        this.ready = this.blockers.isEmpty();
        this.lastPublished = lastPublished;
        this.repeatVersion = lastPublished != null && version != null && version.equals(lastPublished.getVersion());
        this.staleCfeWarning = staleCfeWarning;
        this.apiUrlMasked = apiUrlMasked;
    }

    /** Все причины блокировки — по одной на строку (для диалога). */
    public String blockersText() {
        return String.join("\n", blockers);
    }
}
