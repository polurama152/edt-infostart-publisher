package ru.rsv.edt.infostart.publisher.core;

import java.util.Collection;
import java.util.Optional;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.NullProgressMonitor;

import com._1c.g5.v8.dt.core.platform.IDependentProject;
import com._1c.g5.v8.dt.core.platform.IV8Project;
import com._1c.g5.v8.dt.core.platform.IV8ProjectManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAssociation;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAssociationManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.IInfobaseSynchronizationManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.sync.InfobaseEqualityState;
import com._1c.g5.v8.dt.platform.services.model.InfobaseReference;
import com._1c.g5.v8.dt.platform.services.model.InfobaseType;
import com._1c.g5.wiring.ServiceAccess;
import com._1c.g5.wiring.ServiceSupplier;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;

/**
 * Реализация проверки/синхронизации ИБ через API EDT:
 * {@code IInfobaseSynchronizationManager.getEqualityState/updateInfobase}.
 */
public final class EdtInfobaseSyncService implements InfobaseSyncService {

    @Override
    public InfobaseSyncInfo check(ExtensionProjectInfo projectInfo) {
        try {
            SyncContext context = resolve(projectInfo);
            InfobaseEqualityState state = context.sync.getEqualityState(context.project, context.infobase);
            String name = context.infobaseName();
            if (state == InfobaseEqualityState.EQUAL) {
                return InfobaseSyncInfo.synchronizedState(name, state.name());
            }
            return InfobaseSyncInfo.notSynchronized(name, state == null ? "неизвестно" : state.name());
        } catch (Throwable t) {
            return InfobaseSyncInfo.unknown(describe(t));
        }
    }

    @Override
    public void synchronize(ExtensionProjectInfo projectInfo, IProgressMonitor monitor)
            throws InfobaseSyncException {
        try {
            SyncContext context = resolve(projectInfo);
            InfobaseEqualityState state = context.sync.getEqualityState(context.project, context.infobase);
            if (state == InfobaseEqualityState.EQUAL) {
                return;
            }
            IProgressMonitor m = monitor == null ? new NullProgressMonitor() : monitor;
            IStatus status = context.sync.updateInfobase(context.project, context.infobase,
                    new SilentInfobaseUpdateCallback(), true, m);
            if (status != null && !status.isOK()) {
                throw new InfobaseSyncException("Обновление ИБ завершилось ошибкой: "
                        + (status.getMessage() == null ? "без описания" : status.getMessage()));
            }
        } catch (InfobaseSyncException e) {
            throw e;
        } catch (Throwable t) {
            throw new InfobaseSyncException("Не удалось синхронизировать ИБ: " + describe(t), t);
        }
    }

    private SyncContext resolve(ExtensionProjectInfo projectInfo) throws InfobaseSyncException {
        if (projectInfo == null) {
            throw new InfobaseSyncException("Не переданы данные проекта.");
        }
        IProject project = projectInfo.getProject();
        if (project == null || !project.exists()) {
            throw new InfobaseSyncException("Проект «" + projectInfo.getProjectName() + "» не открыт в workspace.");
        }
        IProject parentProject = findParentProject(project);
        InfobaseReference infobase = findAssociatedInfobase(parentProject);
        IInfobaseSynchronizationManager sync = requiredService(IInfobaseSynchronizationManager.class,
                "сервис синхронизации информационных баз EDT");
        return new SyncContext(project, infobase, sync);
    }

    private static final class SyncContext {
        final IProject project;
        final InfobaseReference infobase;
        final IInfobaseSynchronizationManager sync;

        SyncContext(IProject project, InfobaseReference infobase, IInfobaseSynchronizationManager sync) {
            this.project = project;
            this.infobase = infobase;
            this.sync = sync;
        }

        String infobaseName() {
            return infobase == null ? null : infobase.getName();
        }
    }

    private IProject findParentProject(IProject project) throws InfobaseSyncException {
        IV8ProjectManager projects = requiredService(IV8ProjectManager.class, "сервис проектов EDT");
        try {
            IV8Project v8project = projects.getProject(project);
            if (v8project instanceof IDependentProject) {
                IProject parent = ((IDependentProject) v8project).getParentProject();
                if (parent != null && parent.exists()) {
                    return parent;
                }
            }
        } catch (RuntimeException e) {
            throw new InfobaseSyncException("Не удалось определить родительский проект конфигурации.", e);
        }
        return project;
    }

    private InfobaseReference findAssociatedInfobase(IProject parentProject) throws InfobaseSyncException {
        IInfobaseAssociationManager associations = requiredService(IInfobaseAssociationManager.class,
                "менеджер привязки информационных баз к проектам EDT");
        Optional<IInfobaseAssociation> association;
        try {
            association = associations.getAssociation(parentProject);
        } catch (Throwable t) {
            throw new InfobaseSyncException("Не удалось получить привязанную к проекту «" + parentProject.getName()
                    + "» информационную базу: " + describe(t), t);
        }
        if (association != null && association.isPresent()) {
            Collection<InfobaseReference> infobases = association.get().getInfobases();
            if (infobases != null) {
                for (InfobaseReference infobase : infobases) {
                    if (infobase != null && infobase.getInfobaseType() != InfobaseType.WEB) {
                        return infobase;
                    }
                }
            }
        }
        throw new InfobaseSyncException("К родительскому проекту «" + parentProject.getName()
                + "» не привязана файловая/клиент-серверная информационная база.");
    }

    private static <T> T requiredService(Class<T> type, String description) throws InfobaseSyncException {
        T service = null;
        try {
            service = ServiceAccess.get(type);
        } catch (Throwable ignored) {
            // попробуем через поставщика сервисов плагина
        }
        if (service == null) {
            try {
                InfostartPublisherPlugin plugin = InfostartPublisherPlugin.getDefault();
                if (plugin != null) {
                    try (ServiceSupplier<T> supplier = ServiceAccess.supplier(type, plugin)) {
                        service = supplier.get();
                    }
                }
            } catch (Throwable ignored) {
                // сообщим ниже
            }
        }
        if (service == null) {
            throw new InfobaseSyncException("Недоступен " + description + " (" + type.getSimpleName() + ").");
        }
        return service;
    }

    private static String describe(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current
                && (current.getMessage() == null || current.getMessage().isEmpty())) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isEmpty() ? current.getClass().getSimpleName() : message;
    }
}
