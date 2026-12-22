package ru.rsv.edt.infostart.publisher.ui;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.handlers.HandlerUtil;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;
import ru.rsv.edt.infostart.publisher.PublisherServices;
import ru.rsv.edt.infostart.publisher.core.ExtensionProjectException;
import ru.rsv.edt.infostart.publisher.core.ExtensionProjectInfo;
import ru.rsv.edt.infostart.publisher.core.ProjectSettings;
import ru.rsv.edt.infostart.publisher.core.SecretRedactor;
import ru.rsv.edt.infostart.publisher.core.YaxUnitSelfRunner;

/**
 * Временная команда прототипа A1: самостоятельный запуск YAxUnit без edt-test-runner.
 */
public final class SelfTestHandler extends AbstractHandler {

    private static final String TITLE = "Infostart Publisher — прототип YAxUnit";

    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        Shell shell = HandlerUtil.getActiveShell(event);
        IProject project = SelectionSupport.findProject(HandlerUtil.getCurrentSelection(event));
        if (project == null) {
            MessageDialog.openError(shell, TITLE, "Выберите проект расширения конфигурации в дереве проекта.");
            return null;
        }
        InfostartPublisherPlugin plugin = InfostartPublisherPlugin.getDefault();
        if (plugin == null) {
            MessageDialog.openError(shell, TITLE, "Плагин Infostart Publisher не активирован.");
            return null;
        }
        final PublisherServices services = plugin.services();
        final ExtensionProjectInfo info;
        try {
            info = services.extensionProjectService().read(project);
        } catch (ExtensionProjectException e) {
            MessageDialog.openError(shell, TITLE, e.getMessage());
            return null;
        }
        final ProjectSettings settings = services.settings().getProjectSettings(info.getProjectName());
        final String module = settings.getTestModule();
        if (module == null || module.trim().isEmpty()) {
            MessageDialog.openError(shell, TITLE,
                    "В настройках проекта не задан тестовый модуль YAxUnit.\n"
                            + "Откройте Properties → Infostart Publisher и заполните поле «Тестовый модуль YAxUnit».");
            return null;
        }
        final String extension = settings.getTestExtension();

        Job job = new Job("Прогон YAxUnit (прототип)") {
            @Override
            protected IStatus run(IProgressMonitor monitor) {
                final YaxUnitSelfRunner.Result result;
                try {
                    result = new YaxUnitSelfRunner().run(info, extension, module, monitor);
                } catch (Throwable t) {
                    if (shell != null && !shell.isDisposed()) {
                        shell.getDisplay().asyncExec(() -> showError(shell, t));
                    }
                    return Status.OK_STATUS;
                }
                if (shell != null && !shell.isDisposed()) {
                    shell.getDisplay().asyncExec(() -> showResult(shell, result));
                }
                return Status.OK_STATUS;
            }
        };
        job.setUser(true);
        job.schedule();
        return null;
    }

    private static void showResult(Shell shell, YaxUnitSelfRunner.Result result) {
        String title = result.isSuccessful() ? "YAxUnit успешно (прототип)" : "YAxUnit (прототип)";
        MessageDialog.openInformation(shell, title,
                result.getMessage() + "\n\nОтчёт: " + result.reportFile);
    }

    private static void showError(Shell shell, Throwable error) {
        String message = error.getMessage();
        if (message == null || message.isEmpty()) {
            message = error.getClass().getSimpleName();
        }
        MessageDialog.openError(shell, TITLE, SecretRedactor.redact(message));
    }
}
