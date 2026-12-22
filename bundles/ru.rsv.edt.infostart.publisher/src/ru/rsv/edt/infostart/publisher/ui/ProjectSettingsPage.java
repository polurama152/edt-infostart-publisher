package ru.rsv.edt.infostart.publisher.ui;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.IAdaptable;
import org.eclipse.jface.dialogs.IMessageProvider;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.List;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.dialogs.PropertyPage;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;
import ru.rsv.edt.infostart.publisher.PublisherServices;
import ru.rsv.edt.infostart.publisher.core.ApiUrl;
import ru.rsv.edt.infostart.publisher.core.ProjectSettings;
import ru.rsv.edt.infostart.publisher.core.SecretRedactor;

/**
 * Страница свойств проекта расширения «Infostart Publisher»: цели публикации (имя + API-ссылка),
 * активная цель, путь к готовому .cfe и имя требуемой конфигурации запуска YAxUnit.
 *
 * <p>API-ссылка вводится в поле с маскированием и хранится только в Eclipse Secure Storage;
 * несекретные настройки сохраняются в workspace preferences при OK/Apply и при операциях с целями.</p>
 */
public final class ProjectSettingsPage extends PropertyPage {

    public static final String ID = "ru.rsv.edt.infostart.publisher.projectSettings";

    private IProject project;
    private PublisherServices services;

    private List targetsList;
    private Text nameText;
    private Text apiText;
    private Text cfeText;
    private Text launchText;
    private Text testExtensionText;
    private Text testModuleText;
    private Label activeLabel;

    private Button saveTargetButton;
    private Button newTargetButton;
    private Button deleteTargetButton;
    private Button activateTargetButton;

    private String selectedOriginalName;

    @Override
    protected Control createContents(Composite parent) {
        Composite root = new Composite(parent, SWT.NONE);
        root.setLayout(new GridLayout(1, false));
        root.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        InfostartPublisherPlugin plugin = InfostartPublisherPlugin.getDefault();
        if (plugin == null) {
            addMessageLabel(root, "Плагин Infostart Publisher не активирован.");
            return root;
        }
        services = plugin.services();
        IAdaptable element = getElement();
        if (element instanceof IProject) {
            project = (IProject) element;
        } else {
            project = element == null ? null : element.getAdapter(IProject.class);
        }
        if (project == null || !services.extensionProjectService().isExtensionProject(project)) {
            addMessageLabel(root,
                    "Страница применима только к проекту расширения конфигурации 1C:EDT.\n"
                            + "Откройте свойства проекта расширения (природа "
                            + ru.rsv.edt.infostart.publisher.core.ExtensionProjectService.EXTENSION_NATURE_ID + ").");
            return root;
        }

        Label title = new Label(root, SWT.WRAP);
        title.setText("Проект: «" + project.getName() + "». API-ссылки хранятся зашифрованными в Eclipse Secure Storage "
                + "и не записываются в файлы проекта и журнал.");
        title.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
        title.setForeground(root.getDisplay().getSystemColor(SWT.COLOR_DARK_GRAY));

        createTargetsGroup(root);
        createGateAndFileGroup(root);

        loadFromSettings();
        return root;
    }

    private void addMessageLabel(Composite root, String text) {
        Label label = new Label(root, SWT.WRAP);
        label.setText(text);
        GridData data = new GridData(SWT.FILL, SWT.TOP, true, false);
        data.widthHint = 480;
        label.setLayoutData(data);
    }

    private void createTargetsGroup(Composite root) {
        Group group = new Group(root, SWT.NONE);
        group.setText("Цели публикации");
        group.setLayout(new GridLayout(2, false));
        group.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        targetsList = new List(group, SWT.SINGLE | SWT.BORDER | SWT.V_SCROLL);
        GridData listData = new GridData(SWT.FILL, SWT.FILL, false, true);
        listData.widthHint = 230;
        listData.heightHint = 130;
        targetsList.setLayoutData(listData);
        targetsList.addListener(SWT.Selection, event -> onListSelection());

        Composite right = new Composite(group, SWT.NONE);
        right.setLayout(new GridLayout(1, false));
        GridData rightData = new GridData(SWT.FILL, SWT.FILL, true, false);
        rightData.widthHint = 430;
        right.setLayoutData(rightData);

        createFieldLabel(right, "Имя цели:");
        nameText = new Text(right, SWT.BORDER | SWT.SINGLE);
        nameText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        createFieldLabel(right, "API-ссылка (только HTTPS):");
        apiText = new Text(right, SWT.BORDER | SWT.SINGLE | SWT.PASSWORD);
        apiText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        apiText.setToolTipText("Полная API-ссылка обновления файла публикации. В поле отображается звёздочками.");

        Label hint = new Label(right, SWT.WRAP);
        hint.setText("Ссылка хранится только в защищённом хранилище Eclipse (Secure Storage); "
                + "в workspace preferences сохраняются лишь имя цели и её последняя версия.");
        GridData hintData = new GridData(SWT.FILL, SWT.TOP, true, false);
        hintData.widthHint = 420;
        hint.setLayoutData(hintData);
        hint.setForeground(right.getDisplay().getSystemColor(SWT.COLOR_DARK_GRAY));

        Composite buttons = new Composite(right, SWT.NONE);
        buttons.setLayout(new GridLayout(4, true));
        buttons.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        saveTargetButton = new Button(buttons, SWT.PUSH);
        saveTargetButton.setText("Сохранить цель");
        saveTargetButton.addListener(SWT.Selection, event -> saveTarget());
        newTargetButton = new Button(buttons, SWT.PUSH);
        newTargetButton.setText("Новая цель");
        newTargetButton.addListener(SWT.Selection, event -> startNewTarget());
        deleteTargetButton = new Button(buttons, SWT.PUSH);
        deleteTargetButton.setText("Удалить");
        deleteTargetButton.addListener(SWT.Selection, event -> deleteSelectedTarget());
        activateTargetButton = new Button(buttons, SWT.PUSH);
        activateTargetButton.setText("Сделать активной");
        activateTargetButton.addListener(SWT.Selection, event -> activateSelectedTarget());

        activeLabel = new Label(right, SWT.WRAP);
        activeLabel.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
    }

    private void createGateAndFileGroup(Composite root) {
        Group group = new Group(root, SWT.NONE);
        group.setText("YAxUnit-гейт и готовый файл .cfe");
        group.setLayout(new GridLayout(2, false));
        group.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));

        Label extLabel = new Label(group, SWT.NONE);
        extLabel.setText("Расширение для тестов:");
        testExtensionText = new Text(group, SWT.BORDER | SWT.SINGLE);
        testExtensionText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        testExtensionText.setToolTipText("Имя расширения из метаданных, из которого грузятся тесты YAxUnit. "
                + "Можно оставить пустым — тогда возьмётся имя расширения проекта.");

        Label modLabel = new Label(group, SWT.NONE);
        modLabel.setText("Тестовый модуль YAxUnit:");
        testModuleText = new Text(group, SWT.BORDER | SWT.SINGLE);
        testModuleText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        testModuleText.setToolTipText("Имя общего модуля, в котором зарегистрированы тесты YAxUnit (ИсполняемыеСценарии).");

        Label launchLabel = new Label(group, SWT.NONE);
        launchLabel.setText("Конфигурация запуска YAxUnit:");
        launchText = new Text(group, SWT.BORDER | SWT.SINGLE);
        launchText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        launchText.setToolTipText("Точное имя конфигурации запуска edt-test-runner, успешный прогон которой открывает гейт.");

        Label cfeLabel = new Label(group, SWT.NONE);
        cfeLabel.setText("Готовый файл .cfe:");
        Composite cfeRow = new Composite(group, SWT.NONE);
        cfeRow.setLayout(new GridLayout(2, false));
        cfeRow.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        cfeText = new Text(cfeRow, SWT.BORDER | SWT.SINGLE);
        cfeText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Button browse = new Button(cfeRow, SWT.PUSH);
        browse.setText("Обзор…");
        browse.addListener(SWT.Selection, event -> browseCfe());

        Label note = new Label(group, SWT.WRAP);
        note.setText("Плагин не запускает сборку .cfe и сам YAxUnit: сначала выполните YAxUnit-прогон "
                + "нужной конфигурации запуска через edt-test-runner и соберите .cfe штатным способом. "
                + "Изменение исходников/метаданных проекта после прогона закрывает гейт до повторного прогона. "
                + "Vanessa Automation в автоматический гейт не входит.");
        GridData noteData = new GridData(SWT.FILL, SWT.TOP, true, false);
        noteData.horizontalSpan = 2;
        noteData.widthHint = 600;
        note.setLayoutData(noteData);
        note.setForeground(group.getDisplay().getSystemColor(SWT.COLOR_DARK_GRAY));
    }

    private static void createFieldLabel(Composite parent, String text) {
        Label label = new Label(parent, SWT.NONE);
        label.setText(text);
        label.setLayoutData(new GridData(SWT.LEFT, SWT.CENTER, false, false));
    }

    private void loadFromSettings() {
        try {
            ProjectSettings settings = services.settings().getProjectSettings(project.getName());
            targetsList.setItems(settings.getTargets().toArray(new String[0]));
            String active = settings.getActiveTarget();
            int index = active == null ? -1 : settings.getTargets().indexOf(active);
            if (index >= 0 && index < targetsList.getItemCount()) {
                targetsList.select(index);
            } else if (targetsList.getItemCount() > 0) {
                targetsList.select(0);
            }
            activeLabel.setText("Активная цель: " + (active == null ? "не выбрана" : "«" + active + "»"));
            launchText.setText(settings.getYaxunitLaunchConfig() == null ? "" : settings.getYaxunitLaunchConfig());
            testExtensionText.setText(settings.getTestExtension() == null ? "" : settings.getTestExtension());
            testModuleText.setText(settings.getTestModule() == null ? "" : settings.getTestModule());
            cfeText.setText(settings.getCfePath() == null ? "" : settings.getCfePath());
            selectedOriginalName = null;
            if (targetsList.getSelectionCount() > 0) {
                onListSelection();
            } else {
                nameText.setText("");
                apiText.setText("");
            }
            updateButtonState();
        } catch (RuntimeException e) {
            setErrorMessage(safe(e));
        }
    }

    private void onListSelection() {
        String[] selection = targetsList.getSelection();
        if (selection.length == 0) {
            return;
        }
        String name = selection[0];
        selectedOriginalName = name;
        nameText.setText(name);
        try {
            ApiUrl url = services.settings().getApiUrl(project.getName(), name);
            apiText.setText(url == null ? "" : url.toUri().toString());
            setErrorMessage(null);
        } catch (RuntimeException e) {
            apiText.setText("");
            setErrorMessage("Не удалось прочитать API-ссылку из защищённого хранилища: " + safe(e));
        }
        updateButtonState();
        activeLabel.setText("Активная цель: «" + (services.settings().getActiveTarget(project.getName()) == null
                ? "не выбрана" : services.settings().getActiveTarget(project.getName())) + "»");
    }

    private void updateButtonState() {
        boolean hasSelection = targetsList.getSelectionCount() > 0;
        if (deleteTargetButton != null) {
            deleteTargetButton.setEnabled(hasSelection);
        }
        if (activateTargetButton != null) {
            activateTargetButton.setEnabled(hasSelection);
        }
    }

    private void startNewTarget() {
        selectedOriginalName = null;
        targetsList.deselectAll();
        nameText.setText("");
        apiText.setText("");
        setErrorMessage(null);
        setMessage("Введите имя новой цели и её API-ссылку HTTPS, затем нажмите «Сохранить цель».",
                IMessageProvider.INFORMATION);
        nameText.setFocus();
        updateButtonState();
    }

    private void saveTarget() {
        String name = nameText.getText().trim();
        String url = apiText.getText().trim();
        try {
            if (selectedOriginalName == null) {
                services.settings().addTarget(project.getName(), name, url);
            } else {
                services.settings().updateTarget(project.getName(), selectedOriginalName, name, url);
            }
            selectedOriginalName = name;
            reloadAndSelect(name);
            setErrorMessage(null);
            setMessage("Цель «" + name + "» сохранена. API-ссылка — в Eclipse Secure Storage.", IMessageProvider.INFORMATION);
        } catch (RuntimeException e) {
            setMessage(null);
            setErrorMessage(safe(e));
        }
    }

    private void reloadAndSelect(String name) {
        ProjectSettings settings = services.settings().getProjectSettings(project.getName());
        targetsList.setItems(settings.getTargets().toArray(new String[0]));
        int index = settings.getTargets().indexOf(name);
        if (index >= 0) {
            targetsList.select(index);
        }
        activeLabel.setText("Активная цель: " + (settings.getActiveTarget() == null
                ? "не выбрана" : "«" + settings.getActiveTarget() + "»"));
        launchText.setText(settings.getYaxunitLaunchConfig() == null ? "" : settings.getYaxunitLaunchConfig());
        testExtensionText.setText(settings.getTestExtension() == null ? "" : settings.getTestExtension());
        testModuleText.setText(settings.getTestModule() == null ? "" : settings.getTestModule());
        cfeText.setText(settings.getCfePath() == null ? "" : settings.getCfePath());
        onListSelection();
    }

    private void deleteSelectedTarget() {
        String[] selection = targetsList.getSelection();
        if (selection.length == 0) {
            return;
        }
        String name = selection[0];
        if (!MessageDialog.openConfirm(getShell(), "Удаление цели публикации",
                "Удалить цель «" + name + "» и её API-ссылку из защищённого хранилища?\n"
                        + "Последняя опубликованная версия для этой цели также будет забыта.")) {
            return;
        }
        try {
            services.settings().removeTarget(project.getName(), name);
            selectedOriginalName = null;
            loadFromSettings();
            setErrorMessage(null);
            setMessage("Цель «" + name + "» удалена.", IMessageProvider.INFORMATION);
        } catch (RuntimeException e) {
            setMessage(null);
            setErrorMessage(safe(e));
        }
    }

    private void activateSelectedTarget() {
        String[] selection = targetsList.getSelection();
        if (selection.length == 0) {
            return;
        }
        String name = selection[0];
        try {
            services.settings().setActiveTarget(project.getName(), name);
            activeLabel.setText("Активная цель: «" + name + "»");
            setErrorMessage(null);
            setMessage("Активная цель: «" + name + "».", IMessageProvider.INFORMATION);
        } catch (RuntimeException e) {
            setMessage(null);
            setErrorMessage(safe(e));
        }
    }

    private void browseCfe() {
        FileDialog dialog = new FileDialog(getShell(), SWT.OPEN);
        dialog.setText("Выберите готовый файл .cfe");
        dialog.setFilterExtensions(new String[] {"*.cfe"});
        String current = cfeText.getText().trim();
        if (!current.isEmpty()) {
            try {
                Path path = Path.of(current);
                if (path.getParent() != null && Files.isDirectory(path.getParent())) {
                    dialog.setFilterPath(path.getParent().toString());
                }
                if (path.getFileName() != null) {
                    dialog.setFileName(path.getFileName().toString());
                }
            } catch (InvalidPathException ignored) {
                // каталог по умолчанию
            }
        }
        String chosen = dialog.open();
        if (chosen != null) {
            cfeText.setText(chosen);
        }
    }

    @Override
    public boolean performOk() {
        if (project == null || services == null) {
            return true;
        }
        try {
            services.settings().setCfePath(project.getName(), cfeText.getText().trim());
            services.settings().setYaxunitLaunchConfig(project.getName(), launchText.getText().trim());
            services.settings().setYaxunitFilter(project.getName(),
                    testExtensionText.getText().trim(), testModuleText.getText().trim());
            setErrorMessage(null);
            return true;
        } catch (RuntimeException e) {
            setErrorMessage(safe(e));
            return false;
        }
    }

    private static String safe(RuntimeException error) {
        String message = error.getMessage();
        return SecretRedactor.redact(message == null || message.isEmpty() ? error.getClass().getSimpleName() : message);
    }
}
