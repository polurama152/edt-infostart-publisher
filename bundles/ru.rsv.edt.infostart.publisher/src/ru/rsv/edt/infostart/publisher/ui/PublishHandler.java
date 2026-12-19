package ru.rsv.edt.infostart.publisher.ui;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.resources.IProject;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.handlers.HandlerUtil;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;
import ru.rsv.edt.infostart.publisher.PublisherServices;
import ru.rsv.edt.infostart.publisher.core.ExtensionProjectException;
import ru.rsv.edt.infostart.publisher.core.ExtensionProjectInfo;
import ru.rsv.edt.infostart.publisher.core.SecretRedactor;

/**
 * Команда «Опубликовать на Infostart…»: читает проект расширения из модели EDT и открывает
 * диалог публикации. Для обычных проектов конфигурации команда скрыта visibleWhen по nature.
 */
public final class PublishHandler extends AbstractHandler {

    private static final String TITLE = "Infostart Publisher";

    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        Shell shell = HandlerUtil.getActiveShell(event);
        IProject project = SelectionSupport.findProject(HandlerUtil.getCurrentSelection(event));
        if (project == null) {
            MessageDialog.openError(shell, TITLE,
                    "Выберите проект расширения конфигурации в дереве проекта.");
            return null;
        }
        InfostartPublisherPlugin plugin = InfostartPublisherPlugin.getDefault();
        if (plugin == null) {
            MessageDialog.openError(shell, TITLE, "Плагин Infostart Publisher не активирован.");
            return null;
        }
        try {
            PublisherServices services = plugin.services();
            ExtensionProjectInfo info = services.extensionProjectService().read(project);
            new PublishDialog(shell, info, services).open();
        } catch (ExtensionProjectException e) {
            MessageDialog.openError(shell, TITLE, e.getMessage());
        } catch (RuntimeException e) {
            MessageDialog.openError(shell, TITLE, "Не удалось открыть публикацию: " + safe(e));
        }
        return null;
    }

    private static String safe(RuntimeException error) {
        String message = error.getMessage();
        return SecretRedactor.redact(message == null || message.isEmpty() ? error.getClass().getSimpleName() : message);
    }
}
