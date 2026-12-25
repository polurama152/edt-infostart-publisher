package ru.rsv.edt.infostart.publisher.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.eclipse.core.resources.IProject;
import org.eclipse.wst.server.core.IModule;
import org.eclipse.wst.server.core.IServer;

import com.e1c.g5.v8.dt.platform.standaloneserver.wst.core.IStandaloneServerService;
import com.e1c.g5.v8.dt.platform.standaloneserver.wst.core.StandaloneServerInfobase;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAssociation;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseAssociationManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.IInfobaseManager;
import com._1c.g5.v8.dt.platform.services.core.infobases.InfobaseReferences;
import com._1c.g5.v8.dt.platform.services.model.InfobaseReference;
import com._1c.g5.v8.dt.platform.services.model.Section;
import com._1c.g5.wiring.ServiceAccess;
import com._1c.g5.wiring.ServiceSupplier;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;

/**
 * Универсальный поиск информационной базы для проекта расширения.
 *
 * <p>Порядок: привязка самого расширения → привязка родительского проекта (default-база или
 * первая) → приложение автономного сервера (WST Server Application) → единственная зарегистрированная
 * в EDT ИБ. Тип ИБ не ограничивается: поддерживаются файловые, клиент-серверные и WEB.</p>
 */
public final class InfobaseResolver {

    private InfobaseResolver() {
    }

    public static final class ResolutionException extends Exception {
        private static final long serialVersionUID = 1L;

        public ResolutionException(String message) {
            super(message);
        }

        public ResolutionException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static InfobaseReference resolve(IProject extensionProject, IProject parentProject)
            throws ResolutionException {
        return resolve(extensionProject, parentProject, null);
    }

    /**
     * Является ли переданная ИБ базой приложения автономного сервера (WST Server Application),
     * привязанного к проекту. Такая база лежит в каталоге данных автономного сервера, и её нельзя
     * открывать конфигуратором параллельно с работой сервера.
     */
    public static boolean isStandaloneServer(IProject extensionProject, IProject parentProject,
            InfobaseReference infobase) {
        if (infobase == null) {
            return false;
        }
        String name = infobase.getName();
        if (name == null || name.isEmpty()) {
            return false;
        }
        InfobaseReference standalone = standaloneServerInfobase(extensionProject, parentProject, new ArrayList<>());
        return standalone != null && name.equalsIgnoreCase(standalone.getName());
    }

    public static InfobaseReference resolve(IProject extensionProject, IProject parentProject,
            String preferredInfobaseName) throws ResolutionException {
        if (extensionProject == null) {
            throw new ResolutionException("Проект расширения не передан.");
        }
        if (preferredInfobaseName != null && !preferredInfobaseName.trim().isEmpty()) {
            String wanted = preferredInfobaseName.trim();
            for (InfobaseReference reference : allInfobases()) {
                String name = reference.getName();
                if (name != null && name.equalsIgnoreCase(wanted)) {
                    return reference;
                }
            }
            throw new ResolutionException("Информационная база «" + wanted
                    + "», выбранная в настройках проекта, не найдена среди зарегистрированных в EDT. "
                    + "Откройте свойства проекта → Infostart Publisher и выберите базу заново.");
        }
        IInfobaseAssociationManager associations = service(IInfobaseAssociationManager.class);
        List<String> issues = new ArrayList<>();

        if (associations != null) {
            InfobaseReference ref = associated(associations, extensionProject, issues);
            if (ref != null) {
                return ref;
            }
            if (parentProject != null && !parentProject.equals(extensionProject)) {
                ref = associated(associations, parentProject, issues);
                if (ref != null) {
                    return ref;
                }
            }
        }

        InfobaseReference standalone = standaloneServerInfobase(extensionProject, parentProject, issues);
        if (standalone != null) {
            return standalone;
        }

        List<InfobaseReference> all = allInfobases();
        if (all.size() == 1) {
            return all.get(0);
        }
        if (all.size() > 1) {
            StringBuilder names = new StringBuilder();
            for (InfobaseReference reference : all) {
                if (names.length() > 0) {
                    names.append(", ");
                }
                names.append(reference.getName());
            }
            throw new ResolutionException("Проект «" + extensionProject.getName()
                    + "» не привязан к информационной базе, а в EDT зарегистрировано несколько: " + names
                    + ". Выберите нужную базу в свойствах проекта → Infostart Publisher (или привяжите её "
                    + "к проекту в EDT) и повторите операцию.");
        }
        throw new ResolutionException("Не удалось определить информационную базу для проекта «"
                + extensionProject.getName() + "»: проект не привязан к ИБ и в EDT нет зарегистрированных "
                + "информационных баз. Привяжите базу к проекту в EDT или укажите её в свойствах проекта → "
                + "Infostart Publisher."
                + (issues.isEmpty() ? "" : " (" + String.join("; ", issues) + ")"));
    }

    private static InfobaseReference associated(IInfobaseAssociationManager manager, IProject project,
            List<String> issues) {
        if (project == null) {
            return null;
        }
        try {
            Optional<IInfobaseAssociation> found = manager.getAssociation(project);
            if (found != null && found.isPresent()) {
                IInfobaseAssociation association = found.get();
                InfobaseReference defaultReference = association.getDefaultInfobase();
                if (defaultReference != null) {
                    return defaultReference;
                }
                Collection<InfobaseReference> references = association.getInfobases();
                if (references != null) {
                    for (InfobaseReference reference : references) {
                        if (reference != null) {
                            return reference;
                        }
                    }
                }
            }
        } catch (Throwable t) {
            issues.add(project.getName() + ": " + describe(t));
        }
        return null;
    }

    /**
     * ИБ приложения автономного сервера (WST Server Application), привязанного к проекту.
     * Такое приложение не попадает в {@link IInfobaseAssociationManager}, но EDT хранит его
     * как модуль WST-сервера с именем ИБ из списка {@link IInfobaseManager}.
     */
    private static InfobaseReference standaloneServerInfobase(IProject extensionProject, IProject parentProject,
            List<String> issues) {
        IStandaloneServerService standaloneService = service(IStandaloneServerService.class);
        if (standaloneService == null) {
            return null;
        }
        List<IServer> servers;
        try {
            servers = standaloneService.getServers();
        } catch (Throwable t) {
            issues.add("автономный сервер: " + describe(t));
            return null;
        }
        if (servers == null) {
            return null;
        }
        for (IServer server : servers) {
            IModule[] modules;
            try {
                modules = server.getModules();
            } catch (Throwable t) {
                issues.add("автономный сервер " + server.getName() + ": " + describe(t));
                continue;
            }
            if (modules == null) {
                continue;
            }
            for (IModule module : modules) {
                IProject moduleProject = null;
                String projectName = null;
                try {
                    moduleProject = module.getProject();
                    if (moduleProject != null) {
                        projectName = moduleProject.getName();
                    }
                    if (projectName == null && module instanceof StandaloneServerInfobase) {
                        projectName = ((StandaloneServerInfobase) module).getProjectName();
                    }
                } catch (Throwable ignored) {
                    // ниже проверим по имени проекта
                }
                boolean matches = (extensionProject != null && extensionProject.getName().equals(projectName))
                        || (parentProject != null && parentProject.getName().equals(projectName));
                if (!matches) {
                    continue;
                }
                String name = null;
                try {
                    name = module.getName();
                } catch (Throwable ignored) {
                    // имя недоступно
                }
                if (name == null || name.trim().isEmpty()) {
                    continue;
                }
                for (InfobaseReference reference : allInfobases()) {
                    if (name.equalsIgnoreCase(reference.getName())) {
                        return reference;
                    }
                }
                issues.add("автономный сервер «" + name + "»: в списке EDT нет ИБ с таким именем");
            }
        }
        return null;
    }

    /** Все зарегистрированные в EDT информационные базы (без групп). */
    public static List<InfobaseReference> allInfobases() {
        try {
            IInfobaseManager manager = service(IInfobaseManager.class);
            if (manager == null) {
                return List.of();
            }
            List<Section> sections = manager.getAll();
            if (sections == null) {
                return List.of();
            }
            List<InfobaseReference> refs = InfobaseReferences.asPlainList(sections);
            List<InfobaseReference> result = new ArrayList<>();
            if (refs != null) {
                for (InfobaseReference reference : refs) {
                    if (reference != null) {
                        result.add(reference);
                    }
                }
            }
            return result;
        } catch (Throwable t) {
            return List.of();
        }
    }

    private static <T> T service(Class<T> type) {
        try {
            T service = ServiceAccess.get(type);
            if (service != null) {
                return service;
            }
        } catch (Throwable ignored) {
            // попробуем через поставщика сервисов плагина
        }
        try {
            InfostartPublisherPlugin plugin = InfostartPublisherPlugin.getDefault();
            if (plugin != null) {
                try (ServiceSupplier<T> supplier = ServiceAccess.supplier(type, plugin)) {
                    return supplier.get();
                }
            }
        } catch (Throwable ignored) {
            // сервис недоступен
        }
        return null;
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
