package ru.rsv.edt.infostart.publisher.ui;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.IMessageProvider;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.dialogs.TitleAreaDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Cursor;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.dialogs.PreferencesUtil;

import ru.rsv.edt.infostart.publisher.PublisherServices;
import ru.rsv.edt.infostart.publisher.core.CfeProjectBuilder;
import ru.rsv.edt.infostart.publisher.core.ExtensionProjectInfo;
import ru.rsv.edt.infostart.publisher.core.PublishOutcome;
import ru.rsv.edt.infostart.publisher.core.PublishPreparation;
import ru.rsv.edt.infostart.publisher.core.PublishPrompter;
import ru.rsv.edt.infostart.publisher.core.SecretRedactor;
import ru.rsv.edt.infostart.publisher.core.ProjectSettings;
import ru.rsv.edt.infostart.publisher.core.TestRunStatistics;
import ru.rsv.edt.infostart.publisher.core.YaxUnitSelfRunner;

/**
 * Диалог публикации: проект, расширение, версия, цель, выбранный .cfe (размер, SHA-256),
 * имя конфигурации запуска и статус YAxUnit. Отправка — только после явного подтверждения;
 * при совпадении версии с последней успешно опубликованной требуется отдельное подтверждение.
 */
public final class PublishDialog extends TitleAreaDialog {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(ZoneId.systemDefault());
    private static final int STEP_IDLE = 0;
    private static final int STEP_TESTS = 1;
    private static final int STEP_BUILD = 2;
    private static final int STEP_SYNC = 3;
    private final ExtensionProjectInfo projectInfo;
    private final PublisherServices services;
    private PublishPreparation preparation;
    private boolean refreshing;
    /** Composite, созданный в {@link #createDialogArea}; доступен раньше, чем Dialog.dialogArea. */
    private Composite contentArea;

    private Text extensionText;
    private Text versionText;
    private Combo targetCombo;
    private Text apiMaskedText;
    private Text fileText;
    private Text sizeText;
    private Text shaText;
    private Text launchText;
    private Label gateText;
    private Label staleWarningText;
    private Label repeatVersionText;
    private Label blockersText;
    private Button publishButton;
    private Button settingsButton;
    private Button chooseButton;
    private Button testButton;
    private Button buildButton;
    private Button buildTestButton;
    private Button syncButton;

    // Состояние автоматизации «прогнать YAxUnit / собрать .cfe» из диалога.
    private boolean automationRunning;
    private int automationStep = STEP_IDLE;
    private String automationMessage;
    private boolean automationBuildAfterTests;
    private Path automationDestination;
    private String automationModule;

    public PublishDialog(Shell parentShell, ExtensionProjectInfo projectInfo, PublisherServices services) {
        super(parentShell);
        this.projectInfo = projectInfo;
        this.services = services;
        setShellStyle(getShellStyle() | SWT.RESIZE | SWT.MAX);
    }

    @Override
    protected void configureShell(Shell shell) {
        super.configureShell(shell);
        shell.setText("Публикация на Infostart");
        shell.setSize(900, 830);
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite area = (Composite) super.createDialogArea(parent);
        contentArea = area;
        GridLayout layout = new GridLayout(2, false);
        layout.marginWidth = 14;
        layout.marginHeight = 10;
        layout.verticalSpacing = 6;
        area.setLayout(layout);
        area.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        addValueRow(area, "Проект:", projectInfo.getProjectName());
        extensionText = addValueRow(area, "Расширение:", "");
        versionText = addValueRow(area, "Версия:", "");

        createLabel(area, "Цель публикации:");
        Composite targetRow = new Composite(area, SWT.NONE);
        targetRow.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        GridLayout targetLayout = new GridLayout(2, false);
        targetLayout.marginWidth = 0;
        targetLayout.marginHeight = 0;
        targetRow.setLayout(targetLayout);
        targetCombo = new Combo(targetRow, SWT.DROP_DOWN | SWT.READ_ONLY);
        targetCombo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        targetCombo.addListener(SWT.Selection, event -> {
            if (!refreshing) {
                onTargetSelected();
            }
        });
        settingsButton = new Button(targetRow, SWT.PUSH);
        settingsButton.setText("Настройки…");
        settingsButton.setToolTipText("Открыть свойства проекта → Infostart Publisher (цели, API-ссылка, .cfe, конфигурация YAxUnit)");
        settingsButton.addListener(SWT.Selection, event -> openSettings());

        apiMaskedText = addValueRow(area, "API-ссылка:", "");

        createLabel(area, "Файл .cfe:");
        Composite fileRow = new Composite(area, SWT.NONE);
        fileRow.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        GridLayout fileLayout = new GridLayout(2, false);
        fileLayout.marginWidth = 0;
        fileLayout.marginHeight = 0;
        fileRow.setLayout(fileLayout);
        fileText = new Text(fileRow, SWT.READ_ONLY | SWT.SINGLE);
        fileText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        chooseButton = new Button(fileRow, SWT.PUSH);
        chooseButton.setText("Выбрать…");
        chooseButton.addListener(SWT.Selection, event -> chooseCfeFile());

        sizeText = addValueRow(area, "Размер:", "");
        shaText = addValueRow(area, "SHA-256:", "");
        launchText = addValueRow(area, "Тестовый модуль YAxUnit:", "");

        createLabel(area, "Статус YAxUnit:");
        gateText = new Label(area, SWT.WRAP);
        GridData gateData = new GridData(SWT.FILL, SWT.TOP, true, false);
        gateData.widthHint = 560;
        gateText.setLayoutData(gateData);

        Composite workflowRow = new Composite(area, SWT.NONE);
        GridData workflowData = new GridData(SWT.FILL, SWT.CENTER, true, false);
        workflowData.horizontalSpan = 2;
        workflowData.verticalIndent = 4;
        workflowRow.setLayoutData(workflowData);
        GridLayout workflowLayout = new GridLayout(4, false);
        workflowLayout.marginWidth = 0;
        workflowLayout.marginHeight = 0;
        workflowRow.setLayout(workflowLayout);
        buildTestButton = new Button(workflowRow, SWT.PUSH);
        buildTestButton.setText("Собрать .cfe и проверить");
        buildTestButton.setToolTipText("Прогнать YAxUnit, затем собрать .cfe из проекта через синхронизированную информационную базу "
                + "(плагин обновляет её перед запуском YAxUnit) и выбрать собранный файл");
        buildTestButton.addListener(SWT.Selection, event -> onBuildAndTest());
        testButton = new Button(workflowRow, SWT.PUSH);
        testButton.setText("Прогнать YAxUnit");
        testButton.setToolTipText("Запустить YAxUnit для тестового модуля из настроек проекта; статус обновится автоматически");
        testButton.addListener(SWT.Selection, event -> onRunYaxUnit());
        buildButton = new Button(workflowRow, SWT.PUSH);
        buildButton.setText("Собрать .cfe");
        buildButton.setToolTipText("Собрать .cfe из проекта через привязанную информационную базу. "
                + "Успешный YAxUnit-прогон для сборки не обязателен");
        buildButton.addListener(SWT.Selection, event -> onBuildOnly());
        syncButton = new Button(workflowRow, SWT.PUSH);
        syncButton.setText("Синхронизировать ИБ");
        syncButton.setToolTipText("Обновить привязанную информационную базу из проекта. "
                + "То же самое делает «Прогнать YAxUnit» перед запуском тестов");
        syncButton.addListener(SWT.Selection, event -> onSyncInfobase());

        staleWarningText = new Label(area, SWT.WRAP);
        GridData warnData = new GridData(SWT.FILL, SWT.TOP, true, false);
        warnData.horizontalSpan = 2;
        warnData.widthHint = 780;
        staleWarningText.setLayoutData(warnData);
        staleWarningText.setForeground(getShell().getDisplay().getSystemColor(SWT.COLOR_DARK_YELLOW));

        repeatVersionText = new Label(area, SWT.WRAP);
        GridData repeatData = new GridData(SWT.FILL, SWT.TOP, true, false);
        repeatData.horizontalSpan = 2;
        repeatData.widthHint = 780;
        repeatVersionText.setLayoutData(repeatData);
        repeatVersionText.setForeground(getShell().getDisplay().getSystemColor(SWT.COLOR_DARK_RED));

        blockersText = new Label(area, SWT.WRAP);
        GridData blockersData = new GridData(SWT.FILL, SWT.TOP, true, false);
        blockersData.horizontalSpan = 2;
        blockersData.widthHint = 780;
        blockersText.setLayoutData(blockersData);
        blockersText.setForeground(getShell().getDisplay().getSystemColor(SWT.COLOR_DARK_RED));

        Label noteText = new Label(area, SWT.WRAP);
        GridData noteData = new GridData(SWT.FILL, SWT.BOTTOM, true, false);
        noteData.horizontalSpan = 2;
        noteData.verticalIndent = 10;
        noteData.widthHint = 780;
        noteText.setLayoutData(noteData);
        noteText.setForeground(getShell().getDisplay().getSystemColor(SWT.COLOR_DARK_GRAY));
        noteText.setText("Плагин отправляет выбранный файл и версию. Кнопки выше позволяют прогнать YAxUnit и собрать "
                + ".cfe из проекта через привязанную информационную базу EDT. Текст статьи, заголовок, анонс, "
                + "ключевые слова и состав файлов публикации не изменяются. "
                + "Vanessa Automation не входит в автоматический гейт — её результат остаётся ответственностью пользователя.");

        setTitle("Публикация на Infostart");
        refresh();
        return area;
    }

    @Override
    protected void createButtonsForButtonBar(Composite parent) {
        publishButton = createButton(parent, IDialogConstants.OK_ID, "Опубликовать", true);
        createButton(parent, IDialogConstants.CANCEL_ID, IDialogConstants.CANCEL_LABEL, false);
        refresh();
    }

    @Override
    protected void buttonPressed(int buttonId) {
        if (buttonId == IDialogConstants.OK_ID) {
            onPublish();
            return;
        }
        super.buttonPressed(buttonId);
    }

    private Label createLabel(Composite parent, String text) {
        Label label = new Label(parent, SWT.NONE);
        label.setText(text);
        GridData data = new GridData(SWT.LEFT, SWT.CENTER, false, false);
        data.widthHint = 210;
        label.setLayoutData(data);
        return label;
    }

    private Text addValueRow(Composite parent, String labelText, String value) {
        createLabel(parent, labelText);
        Text text = new Text(parent, SWT.READ_ONLY | SWT.SINGLE);
        text.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        text.setText(value == null ? "" : value);
        return text;
    }

    private void refresh() {
        try {
            preparation = services.coordinator().prepare(projectInfo);
        } catch (RuntimeException e) {
            preparation = null;
            setMessage("Не удалось подготовить публикацию: " + SecretRedactor.redact(e.getMessage()),
                    IMessageProvider.ERROR);
            if (publishButton != null) {
                publishButton.setEnabled(false);
            }
            return;
        }
        if (extensionText == null) {
            return;
        }
        refreshing = true;
        try {
            PublishPreparation prep = preparation;
            extensionText.setText(prep.extensionName);
            versionText.setText(prep.version);
            String[] names = prep.targetNames.toArray(new String[0]);
            if (!Arrays.equals(targetCombo.getItems(), names)) {
                targetCombo.setItems(names);
            }
            if (prep.targetName == null) {
                targetCombo.deselectAll();
            } else {
                targetCombo.setText(prep.targetName);
            }
            targetCombo.setEnabled(names.length > 0 && !automationRunning);
            apiMaskedText.setText(prep.apiUrlMasked == null ? "—" : prep.apiUrlMasked);
            fileText.setText(prep.cfePathText.isEmpty() ? "— файл не выбран —" : prep.cfePathText);
            fileText.setToolTipText(prep.cfePathText);
            sizeText.setText(prep.cfeFile == null ? "—"
                    : formatSize(prep.cfeFile.getSize()) + " (" + prep.cfeFile.getSize() + " байт)");
            shaText.setText(prep.cfeFile == null ? "—" : prep.cfeFile.getSha256());
            launchText.setText(prep.launchConfiguration.isEmpty() ? "— не задана —" : prep.launchConfiguration);
            gateText.setText(prep.gate.getMessage());
            gateText.setForeground(getShell().getDisplay().getSystemColor(
                    prep.gate.isOpen() ? SWT.COLOR_DARK_GREEN : SWT.COLOR_DARK_RED));
            staleWarningText.setText(prep.staleCfeWarning == null ? "" : prep.staleCfeWarning);
            repeatVersionText.setText(prep.repeatVersion
                    ? "Версия " + prep.version + " уже успешно публиковалась для цели «" + prep.targetName + "»"
                            + (prep.lastPublished == null ? "" : " (" + DATE.format(Instant.ofEpochMilli(
                                    prep.lastPublished.getPublishedAtEpochMillis())) + ")")
                            + ". Потребуется отдельное подтверждение повторной публикации."
                    : "");
            blockersText.setText(prep.ready ? "" : "Публикация недоступна:\n" + prep.blockersText());
            boolean idle = !automationRunning;
            if (chooseButton != null) {
                chooseButton.setEnabled(idle);
            }
            if (settingsButton != null) {
                settingsButton.setEnabled(idle);
            }
            if (testButton != null) {
                testButton.setEnabled(idle && !prep.launchConfiguration.isEmpty());
            }
            if (buildTestButton != null) {
                buildTestButton.setEnabled(idle && !prep.launchConfiguration.isEmpty());
            }
            if (buildButton != null) {
                buildButton.setEnabled(idle);
            }
            if (syncButton != null) {
                syncButton.setEnabled(idle && prep.infobaseSync != null && prep.infobaseSync.isNotSynchronized());
            }
            if (publishButton != null) {
                publishButton.setEnabled(idle && prep.ready);
            }
            if (contentArea != null && !contentArea.isDisposed()) {
                contentArea.layout(true, true);
            }
            if (automationRunning) {
                setMessage(automationMessage == null ? "Выполняется операция…" : automationMessage,
                        IMessageProvider.INFORMATION);
            } else if (prep.ready && prep.gate.isOpen()) {
                setMessage("Все проверки пройдены. Нажмите «Опубликовать» для подтверждения отправки.",
                        IMessageProvider.INFORMATION);
            } else if (prep.ready) {
                setMessage("Проверки файла пройдены. YAxUnit-гейт не открыт — при публикации потребуется "
                        + "отдельное подтверждение.", IMessageProvider.WARNING);
            } else {
                setMessage("Публикация заблокирована: " + (prep.blockers.isEmpty() ? "проверки не пройдены"
                        : prep.blockers.get(0)), IMessageProvider.WARNING);
            }
        } finally {
            refreshing = false;
        }
    }

    private void onTargetSelected() {
        if (preparation == null) {
            return;
        }
        String selected = targetCombo.getText();
        if (selected == null || selected.isEmpty()) {
            return;
        }
        try {
            services.settings().setActiveTarget(projectInfo.getProjectName(), selected);
        } catch (RuntimeException e) {
            MessageDialog.openError(getShell(), "Infostart Publisher", safe(e));
        }
        refresh();
    }

    private void chooseCfeFile() {
        FileDialog dialog = new FileDialog(getShell(), SWT.OPEN);
        dialog.setText("Выберите готовый файл .cfe");
        dialog.setFilterExtensions(new String[] {"*.cfe"});
        if (preparation != null && !preparation.cfePathText.isEmpty()) {
            try {
                Path current = Path.of(preparation.cfePathText);
                if (current.getParent() != null && Files.isDirectory(current.getParent())) {
                    dialog.setFilterPath(current.getParent().toString());
                }
                if (current.getFileName() != null) {
                    dialog.setFileName(current.getFileName().toString());
                }
            } catch (InvalidPathException ignored) {
                // начнём с каталога по умолчанию
            }
        }
        String chosen = dialog.open();
        if (chosen == null) {
            return;
        }
        try {
            services.settings().setCfePath(projectInfo.getProjectName(), chosen);
        } catch (RuntimeException e) {
            MessageDialog.openError(getShell(), "Infostart Publisher", safe(e));
        }
        refresh();
    }

    // ------------------------------------------------------------------ YAxUnit и сборка .cfe из диалога

    private void onRunYaxUnit() {
        if (automationRunning || preparation == null) {
            return;
        }
        startSelfTest(false, null);
    }

    private void onBuildAndTest() {
        if (automationRunning || preparation == null) {
            return;
        }
        Path destination = chooseBuildDestination();
        if (destination == null) {
            return;
        }
        startSelfTest(true, destination);
    }

    private void onBuildOnly() {
        if (automationRunning || preparation == null) {
            return;
        }
        Path destination = chooseBuildDestination();
        if (destination == null) {
            return;
        }
        automationBuildAfterTests = false;
        automationDestination = null;
        startBuildJob(destination);
    }

    private void onSyncInfobase() {
        if (automationRunning || preparation == null || services.infobaseSyncService() == null) {
            return;
        }
        if (!saveEditorsBeforeRun()) {
            return;
        }
        automationRunning = true;
        automationStep = STEP_SYNC;
        automationMessage = "Синхронизация информационной базы из проекта…";
        refresh();
        final org.eclipse.swt.widgets.Display display = getShell() == null ? null : getShell().getDisplay();
        Job job = new Job("Синхронизация ИБ Infostart Publisher") {
            @Override
            protected IStatus run(IProgressMonitor monitor) {
                try {
                    services.infobaseSyncService().synchronize(projectInfo, monitor);
                } catch (Throwable t) {
                    if (display != null && !display.isDisposed()) {
                        display.asyncExec(() -> onSyncError(t));
                    }
                    return Status.OK_STATUS;
                }
                if (display != null && !display.isDisposed()) {
                    display.asyncExec(() -> onSyncFinished());
                }
                return Status.OK_STATUS;
            }
        };
        job.setUser(true);
        job.schedule();
    }

    private void onSyncFinished() {
        finishAutomation();
        refresh();
        MessageDialog.openInformation(getShell(), "Синхронизация ИБ",
                "Информационная база обновлена из проекта. Теперь можно собрать .cfe.");
    }

    private void onSyncError(Throwable error) {
        finishAutomation();
        refresh();
        String message = error.getMessage() == null || error.getMessage().isEmpty()
                ? error.getClass().getSimpleName() : error.getMessage();
        MessageDialog.openError(getShell(), "Синхронизация ИБ", SecretRedactor.redact(message));
    }

    private Path chooseBuildDestination() {
        PublishPreparation prep = preparation;
        FileDialog dialog = new FileDialog(getShell(), SWT.SAVE);
        dialog.setText("Куда сохранить собранный .cfe");
        dialog.setFilterExtensions(new String[] {"*.cfe"});
        dialog.setFilterNames(new String[] {"Расширение 1С (.cfe)"});
        dialog.setFileName(CfeProjectBuilder.suggestedFileName(prep.extensionName, prep.version));
        String initialDir = null;
        if (prep.cfePathText != null && !prep.cfePathText.isEmpty()) {
            try {
                Path current = Path.of(prep.cfePathText);
                if (current.getParent() != null && Files.isDirectory(current.getParent())) {
                    initialDir = current.getParent().toString();
                }
            } catch (InvalidPathException ignored) {
                // начнём с каталога проекта
            }
        }
        if (initialDir == null && projectInfo.getLocation() != null
                && Files.isDirectory(projectInfo.getLocation())) {
            initialDir = projectInfo.getLocation().toString();
        }
        if (initialDir != null) {
            dialog.setFilterPath(initialDir);
        }
        String chosen = dialog.open();
        if (chosen == null) {
            return null;
        }
        if (!chosen.toLowerCase(Locale.ROOT).endsWith(".cfe")) {
            chosen = chosen + ".cfe";
        }
        try {
            return Path.of(chosen).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            MessageDialog.openError(getShell(), "Сборка .cfe", "Некорректный путь для .cfe: " + chosen);
            return null;
        }
    }

    private boolean saveEditorsBeforeRun() {
        try {
            return PlatformUI.getWorkbench().saveAllEditors(true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private void startSelfTest(boolean buildAfter, Path destination) {
        ProjectSettings settings = services.settings().getProjectSettings(projectInfo.getProjectName());
        String module = settings.getTestModule() == null ? "" : settings.getTestModule().trim();
        if (module.isEmpty()) {
            MessageDialog.openWarning(getShell(), "YAxUnit",
                    "В настройках проекта не задан тестовый модуль YAxUnit. Откройте «Настройки…» и укажите его.");
            return;
        }
        String extension = settings.getTestExtension();
        if (!saveEditorsBeforeRun()) {
            return;
        }
        automationRunning = true;
        automationStep = STEP_TESTS;
        automationMessage = "Выполняется YAxUnit: «" + module + "»…";
        automationBuildAfterTests = buildAfter;
        automationDestination = destination;
        automationModule = module;
        refresh();
        final org.eclipse.swt.widgets.Display display = getShell() == null ? null : getShell().getDisplay();
        Job job = new Job("Прогон YAxUnit") {
            @Override
            protected IStatus run(IProgressMonitor monitor) {
                final YaxUnitSelfRunner.Result result;
                try {
                    result = new YaxUnitSelfRunner().run(projectInfo, extension, module, monitor);
                } catch (Throwable t) {
                    if (display != null && !display.isDisposed()) {
                        display.asyncExec(() -> onSelfTestError(t));
                    }
                    return Status.OK_STATUS;
                }
                if (display != null && !display.isDisposed()) {
                    display.asyncExec(() -> onSelfTestSuccess(result));
                }
                return Status.OK_STATUS;
            }
        };
        job.setUser(true);
        job.schedule();
    }

    private void onSelfTestSuccess(YaxUnitSelfRunner.Result result) {
        String module = automationModule == null ? "" : automationModule;
        services.testRunRecorder().recordFinished(
                projectInfo.getProjectName(),
                projectInfo.getLocation(),
                module,
                new TestRunStatistics(result.passed, result.skipped, result.failures, result.errors, 0));
        if (automationBuildAfterTests && automationDestination != null) {
            Path destination = automationDestination;
            automationMessage = "YAxUnit успешно завершён. Выполняется сборка .cfe…";
            startBuildJob(destination);
        } else {
            finishAutomation();
            refresh();
            MessageDialog.openInformation(getShell(), "YAxUnit", "YAxUnit успешно: " + result.getMessage());
        }
    }

    private void onSelfTestError(Throwable error) {
        finishAutomation();
        refresh();
        String message = error.getMessage() == null || error.getMessage().isEmpty()
                ? error.getClass().getSimpleName() : error.getMessage();
        MessageDialog.openError(getShell(), "YAxUnit", SecretRedactor.redact(message));
    }

    private void startBuildJob(Path destination) {
        automationRunning = true;
        automationStep = STEP_BUILD;
        automationMessage = "Выполняется сборка .cfe: " + destination.getFileName() + "…";
        refresh();
        final org.eclipse.swt.widgets.Display display = getShell() == null ? null : getShell().getDisplay();
        Job job = new Job("Сборка .cfe Infostart Publisher") {
            @Override
            protected IStatus run(IProgressMonitor monitor) {
                CfeProjectBuilder.BuildResult result = null;
                Throwable error = null;
                try {
                    result = new CfeProjectBuilder().build(projectInfo, destination, monitor);
                } catch (Throwable t) {
                    error = t;
                }
                final CfeProjectBuilder.BuildResult finalResult = result;
                final Throwable finalError = error;
                if (display != null && !display.isDisposed()) {
                    display.asyncExec(() -> onBuildFinished(destination, finalResult, finalError));
                }
                return Status.OK_STATUS;
            }
        };
        job.setUser(true);
        job.schedule();
    }

    private void onBuildFinished(Path destination, CfeProjectBuilder.BuildResult result, Throwable error) {
        Shell shell = getShell();
        if (error != null) {
            finishAutomation();
            if (shell == null || shell.isDisposed()) {
                return;
            }
            refresh();
            String message = error.getMessage() == null || error.getMessage().isEmpty()
                    ? error.getClass().getSimpleName() : error.getMessage();
            MessageDialog.openError(shell, "Сборка .cfe", SecretRedactor.redact(message));
            return;
        }
        try {
            services.settings().setCfePath(projectInfo.getProjectName(), destination.toString());
        } catch (RuntimeException e) {
            finishAutomation();
            if (shell != null && !shell.isDisposed()) {
                refresh();
                MessageDialog.openError(shell, "Сборка .cfe",
                        "Файл собран, но не удалось сохранить путь в настройках: " + safe(e));
            }
            return;
        }
        finishAutomation();
        if (shell == null || shell.isDisposed()) {
            return;
        }
        refresh();
        MessageDialog.openInformation(shell, "Сборка .cfe", (result == null ? "Файл .cfe собран." : result.getMessage())
                + "\n\nФайл выбран для публикации. Пройдите проверки и нажмите «Опубликовать».");
    }

    private void finishAutomation() {
        automationRunning = false;
        automationStep = STEP_IDLE;
        automationMessage = null;
        automationBuildAfterTests = false;
        automationDestination = null;
        automationModule = null;
    }


    private void openSettings() {
        IProject project = projectInfo.getProject();
        if (project == null) {
            return;
        }
        PreferencesUtil.createPropertyDialogOn(getShell(), project, ProjectSettingsPage.ID,
                new String[] {ProjectSettingsPage.ID}, null).open();
        refresh();
    }

    private void onPublish() {
        if (automationRunning || preparation == null || !preparation.ready) {
            return;
        }
        Shell shell = getShell();
        Cursor waitCursor = shell.getDisplay().getSystemCursor(SWT.CURSOR_WAIT);
        shell.setCursor(waitCursor);
        PublishOutcome outcome;
        try {
            outcome = services.publishCommand().run(projectInfo, new DialogPrompter());
        } catch (RuntimeException e) {
            MessageDialog.openError(shell, "Ошибка публикации", "Не удалось выполнить публикацию: " + safe(e));
            outcome = null;
        } finally {
            if (shell != null && !shell.isDisposed()) {
                shell.setCursor(null);
            }
        }
        if (outcome != null && outcome.getStatus() == PublishOutcome.Status.SUCCESS) {
            setReturnCode(IDialogConstants.OK_ID);
            close();
            return;
        }
        refresh();
    }

    private static String formatSize(long size) {
        if (size < 1024) {
            return size + " Б";
        }
        if (size < 1024 * 1024) {
            return String.format(java.util.Locale.ROOT, "%.1f КБ", size / 1024.0);
        }
        return String.format(java.util.Locale.ROOT, "%.2f МБ", size / (1024.0 * 1024.0));
    }

    private static String safe(RuntimeException error) {
        return SecretRedactor.redact(error.getMessage() == null ? "" : error.getMessage());
    }

    /** Реализация подтверждений и сообщений на SWT-диалогах. */
    private final class DialogPrompter implements PublishPrompter {

        @Override
        public boolean confirmPublish(PublishPreparation prep) {
            return MessageDialog.openConfirm(getShell(), "Подтверждение публикации",
                    "Отправить файл «" + prep.cfeFile.getFileName() + "» версии " + prep.version
                            + " на цель «" + prep.targetName + "»?\n\n"
                            + "Проект: " + prep.projectName + "\n"
                            + "Расширение: " + prep.extensionName + "\n"
                            + "Размер файла: " + prep.cfeFile.getSize() + " байт\n"
                            + "API-ссылка: " + (prep.apiUrlMasked == null ? "—" : prep.apiUrlMasked) + "\n\n"
                            + "Текст статьи, заголовок, анонс, ключевые слова и состав файлов публикации не изменяются.");
        }

        @Override
        public boolean confirmWithoutTests(PublishPreparation prep) {
            String reason = prep.gate == null || prep.gate.getMessage() == null
                    ? "" : "\n\n" + prep.gate.getMessage();
            return MessageDialog.openQuestion(getShell(), "Публикация без YAxUnit",
                    "YAxUnit-гейт не открыт: успешного свежего прогона тестов нет." + reason
                            + "\n\nОпубликовать файл без проверки YAxUnit?");
        }

        @Override
        public boolean confirmRepeatVersion(PublishPreparation prep) {
            String when = prep.lastPublished == null ? ""
                    : " " + DATE.format(Instant.ofEpochMilli(prep.lastPublished.getPublishedAtEpochMillis()));
            return MessageDialog.openQuestion(getShell(), "Повторная публикация версии",
                    "Версия " + prep.version + " уже успешно публиковалась для цели «" + prep.targetName + "»" + when
                            + ".\n\nПовторить публикацию этой же версии?");
        }

        @Override
        public void showBlocked(PublishPreparation prep) {
            MessageDialog.openWarning(getShell(), "Публикация заблокирована", prep.blockersText());
        }

        @Override
        public void showSuccess(PublishOutcome outcome) {
            MessageDialog.openInformation(getShell(), "Публикация выполнена", outcome.getMessage());
        }

        @Override
        public void showFailure(PublishOutcome outcome) {
            MessageDialog.openError(getShell(), "Ошибка публикации", outcome.getMessage());
        }
    }
}
