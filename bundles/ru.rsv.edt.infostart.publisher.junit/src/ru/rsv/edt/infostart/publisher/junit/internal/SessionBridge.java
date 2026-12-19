package ru.rsv.edt.infostart.publisher.junit.internal;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;

import ru.biatech.edt.junit.launcher.lifecycle.LifecycleEvent;
import ru.biatech.edt.junit.launcher.lifecycle.LifecycleItem;
import ru.biatech.edt.junit.launcher.lifecycle.LifecycleListener;
import ru.biatech.edt.junit.launcher.v8.LaunchConfigurationAttributes;
import ru.biatech.edt.junit.model.ISessionListener;
import ru.biatech.edt.junit.model.ITestRunSession;
import ru.biatech.edt.junit.model.Session;
import ru.rsv.edt.infostart.publisher.core.TestRunRecorder;
import ru.rsv.edt.infostart.publisher.core.TestRunStatistics;

/**
 * Мост к edt-test-runner 25.1.0: получает результат завершённой YAxUnit-сессии из
 * {@code SessionsManager} и события жизненного цикла запуска из {@code LifecycleMonitor}.
 *
 * <p>Запись сохраняется только для запусков, начатых в текущем workbench
 * ({@link LifecycleEvent#START} для того же объекта {@code ILaunch}); импортированные
 * из истории/отчёта сессии гейт не открывают.</p>
 *
 * <p>Особенность 25.1.0: в ветке импорта нового отчёта {@code sessionAdded} вызывается
 * ДО {@code session.setLaunch(...)}. Поэтому сессия с ещё не назначенным launch
 * откладывается в pending и учитывается в нашем обработчике {@code FINISHED}, который
 * вызывается ПОСЛЕ слушателя {@code SessionsManager} (он зарегистрирован первым) и после
 * {@code setLaunch}.</p>
 */
public final class SessionBridge implements ISessionListener, LifecycleListener {

    private final TestRunRecorder recorder;
    private final Map<Object, ActiveRun> activeRuns = new IdentityHashMap<>();
    private final List<ITestRunSession> pendingSessions = new ArrayList<>();

    public SessionBridge(TestRunRecorder recorder) {
        this.recorder = recorder;
    }

    // ------------------------------------------------------------------ ISessionListener

    @Override
    public void sessionAdded(Session session) {
        if (session == null) {
            return;
        }
        Object launch = session.getLaunch();
        if (launch == null) {
            synchronized (activeRuns) {
                pendingSessions.add(session);
            }
            return;
        }
        recordSession(launch, session);
    }

    @Override
    public void sessionRemoved(Session session) {
        // Удаление сессии из списка не отменяет уже завершённый результат.
    }

    // ------------------------------------------------------------------ LifecycleListener

    @Override
    public void handle(int eventType, LifecycleItem item) {
        if (item == null) {
            return;
        }
        onLifecycle(eventType, item.getTestLaunch(), item.getName(), projectNameOf(item));
    }

    private static String projectNameOf(LifecycleItem item) {
        try {
            return LaunchConfigurationAttributes.getTestExtensionName(item.getTestLaunch().getLaunchConfiguration());
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Обработка события жизненного цикла. Пакетный доступ — для unit-тестов.
     */
    void onLifecycle(int eventType, Object launchKey, String launchName, String projectName) {
        if (launchKey == null) {
            return;
        }
        synchronized (activeRuns) {
            if (eventType == LifecycleEvent.START) {
                pendingSessions.clear();
                activeRuns.put(launchKey, new ActiveRun(launchName, projectName));
                return;
            }
            if (eventType == LifecycleEvent.CANCELED) {
                ActiveRun run = activeRuns.remove(launchKey);
                dropPending(launchKey);
                String launch = run != null && run.launchName != null ? run.launchName : launchName;
                String project = run != null && run.projectName != null ? run.projectName : projectName;
                if (project != null && launch != null) {
                    recorder.recordTerminated(project, projectPath(project), launch, TestRunStatistics.empty());
                }
                return;
            }
            if (eventType == LifecycleEvent.FINISHED || eventType == LifecycleEvent.FINISHED_WITH_ERROR) {
                ActiveRun run = activeRuns.remove(launchKey);
                if (run != null && run.sessionRecorded) {
                    // Результат уже сохранён при sessionAdded (с реальными счётчиками и отпечатком).
                    dropPending(launchKey);
                    return;
                }
                // importSession(LifecycleItem) вызывает sessionAdded до setLaunch; к этому моменту
                // launch уже назначен — забираем отложенную сессию этого запуска.
                ITestRunSession pending = takePending(launchKey);
                if (pending != null && run != null) {
                    run.sessionRecorded = true;
                    saveSession(run, pending);
                    return;
                }
                String launch = run != null && run.launchName != null ? run.launchName : launchName;
                String project = run != null && run.projectName != null ? run.projectName : projectName;
                if (project == null || launch == null) {
                    return;
                }
                TestRunStatistics statistics = eventType == LifecycleEvent.FINISHED_WITH_ERROR
                        ? new TestRunStatistics(0, 0, 0, 1, 0)
                        : TestRunStatistics.empty();
                recorder.recordFinished(project, projectPath(project), launch, statistics);
            }
        }
    }

    // ------------------------------------------------------------------ session -> counters

    /**
     * Преобразует завершённую сессию в сохранённый результат. Пакетный доступ — для unit-тестов.
     * Если {@code launchKey == null} (в 25.1.0 launch ещё не назначен), сессия откладывается.
     */
    void recordSession(Object launchKey, ITestRunSession session) {
        if (session == null) {
            return;
        }
        synchronized (activeRuns) {
            if (launchKey == null) {
                pendingSessions.add(session);
                return;
            }
            ActiveRun run = activeRuns.get(launchKey);
            if (run == null) {
                // Сессия не из запуска этого workbench (например, импорт старого отчёта) — не учитываем.
                return;
            }
            run.sessionRecorded = true;
            saveSession(run, session);
        }
    }

    private void saveSession(ActiveRun run, ITestRunSession session) {
        IProject project = SessionDetails.project(session);
        String projectName = run.projectName;
        if (projectName == null && project != null) {
            projectName = project.getName();
        }
        if (project == null && projectName != null) {
            project = workspaceProject(projectName);
        }
        String launchName = SessionDetails.launchConfigurationName(session);
        if (launchName == null) {
            launchName = run.launchName;
        }
        if (projectName == null || launchName == null) {
            return;
        }
        TestRunStatistics statistics = SessionResultAnalyzer.analyze(session);
        recorder.recordFinished(projectName, SessionDetails.projectPath(project), launchName, statistics);
    }

    private ITestRunSession takePending(Object launchKey) {
        for (Iterator<ITestRunSession> iterator = pendingSessions.iterator(); iterator.hasNext();) {
            ITestRunSession session = iterator.next();
            Object sessionLaunch = launchOf(session);
            if (sessionLaunch == launchKey) {
                iterator.remove();
                return session;
            }
        }
        // В реальном потоке launch уже назначен; запасной вариант для тестовой заглушки
        // или иного порядка вызовов — единственная отложенная сессия без launch.
        ITestRunSession only = null;
        for (ITestRunSession session : pendingSessions) {
            if (launchOf(session) == null) {
                if (only != null) {
                    return null;
                }
                only = session;
            }
        }
        if (only != null) {
            pendingSessions.remove(only);
        }
        return only;
    }

    private void dropPending(Object launchKey) {
        pendingSessions.removeIf(session -> launchOf(session) == launchKey);
    }

    private static Object launchOf(ITestRunSession session) {
        try {
            return session instanceof Session ? ((Session) session).getLaunch() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static IProject workspaceProject(String name) {
        try {
            return ResourcesPlugin.getWorkspace().getRoot().getProject(name);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Path projectPath(String projectName) {
        return SessionDetails.projectPath(workspaceProject(projectName));
    }

    private static final class ActiveRun {
        final String launchName;
        final String projectName;
        boolean sessionRecorded;

        ActiveRun(String launchName, String projectName) {
            this.launchName = launchName;
            this.projectName = projectName;
        }
    }
}
