package ru.rsv.edt.infostart.publisher.ui;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.IAdaptable;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.dialogs.PropertyPage;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;
import ru.rsv.edt.infostart.publisher.PublisherServices;
import ru.rsv.edt.infostart.publisher.core.ApiUrl;
import ru.rsv.edt.infostart.publisher.core.ProjectSettings;
import ru.rsv.edt.infostart.publisher.core.SecretRedactor;

/**
 * Страница свойств проекта расширения «Infostart Publisher»: одна публикация —
 * API-ссылка (в Eclipse Secure Storage), путь к готовому .cfe и тестовый модуль YAxUnit.
 */
public final class ProjectSettingsPage extends PropertyPage {

    public static final String ID = "ru.rsv.edt.infostart.publisher.projectSettings";

    private IProject project;
    private PublisherServices services;

    private Text apiText;
    private Text cfeText;
    private Text testModuleText;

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
        title.setText("Проект: «" + project.getName() + "». API-ссылка хранится зашифрованной в Eclipse Secure Storage "
                + "и не записывается в файлы проекта и журнал.");
        title.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
        title.setForeground(root.getDisplay().getSystemColor(SWT.COLOR_DARK_GRAY));

        createPublicationGroup(root);
        createYaxUnitGroup(root);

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

    private void createPublicationGroup(Composite root) {
        Group group = new Group(root, SWT.NONE);
        group.setText("Публикация");
        group.setLayout(new GridLayout(2, false));
        group.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));

        createFieldLabel(group, "API-ссылка (только HTTPS):");
        apiText = new Text(group, SWT.BORDER | SWT.SINGLE | SWT.PASSWORD);
        apiText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        apiText.setToolTipText("Полная API-ссылка обновления файла публикации. В поле отображается звёздочками.");

        Label hint = new Label(group, SWT.WRAP);
        hint.setText("Ссылка хранится только в защищённом хранилище Eclipse (Secure Storage); "
                + "в workspace preferences сохраняются лишь файл .cfe, тестовый модуль и последняя версия.");
        GridData hintData = new GridData(SWT.FILL, SWT.TOP, true, false);
        hintData.horizontalSpan = 2;
        hintData.widthHint = 600;
        hint.setLayoutData(hintData);
        hint.setForeground(group.getDisplay().getSystemColor(SWT.COLOR_DARK_GRAY));
    }

    private void createYaxUnitGroup(Composite root) {
        Group group = new Group(root, SWT.NONE);
        group.setText("YAxUnit и готовый файл .cfe");
        group.setLayout(new GridLayout(2, false));
        group.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));

        createFieldLabel(group, "Тестовый модуль YAxUnit (необязательно):");
        testModuleText = new Text(group, SWT.BORDER | SWT.SINGLE);
        testModuleText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        testModuleText.setToolTipText("Имя общего модуля с ИсполняемыеСценарии. Нужно только для кнопок "
                + "«Прогнать YAxUnit» и «Собрать .cfe и проверить»; для публикации без тестов можно оставить пустым.");

        createFieldLabel(group, "Готовый файл .cfe:");
        Composite cfeRow = new Composite(group, SWT.NONE);
        cfeRow.setLayout(new GridLayout(2, false));
        cfeRow.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        cfeText = new Text(cfeRow, SWT.BORDER | SWT.SINGLE);
        cfeText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Button browse = new Button(cfeRow, SWT.PUSH);
        browse.setText("Обзор…");
        browse.addListener(SWT.Selection, event -> browseCfe());

        Label note = new Label(group, SWT.WRAP);
        note.setText("Кнопки диалога публикации запускают YAxUnit и собирают .cfe из проекта. "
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
            testModuleText.setText(settings.getTestModule() == null ? "" : settings.getTestModule());
            cfeText.setText(settings.getCfePath() == null ? "" : settings.getCfePath());
            try {
                ApiUrl url = services.settings().getApiUrl(project.getName());
                apiText.setText(url == null ? "" : url.toUri().toString());
                setErrorMessage(null);
            } catch (RuntimeException e) {
                apiText.setText("");
                setErrorMessage("Не удалось прочитать API-ссылку из защищённого хранилища: " + safe(e));
            }
        } catch (RuntimeException e) {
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
            services.settings().setApiUrl(project.getName(), apiText.getText().trim());
            services.settings().setTestModule(project.getName(), testModuleText.getText().trim());
            services.settings().setCfePath(project.getName(), cfeText.getText().trim());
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
