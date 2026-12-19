package ru.rsv.edt.infostart.publisher.junit.internal;

import java.lang.reflect.Method;
import java.nio.file.Path;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.IPath;
import org.eclipse.debug.core.ILaunch;
import org.eclipse.debug.core.ILaunchConfiguration;

import com._1c.g5.v8.dt.core.platform.IV8Project;

import ru.biatech.edt.junit.model.ITestRunSession;

/**
 * Извлечение из сессии edt-test-runner имени конфигурации запуска и проекта расширения.
 */
final class SessionDetails {

    private SessionDetails() {
    }

    /**
     * Имя конфигурации запуска. В edt-test-runner 25.1.0 {@link ITestRunSession#getName()}
     * возвращает обобщённое «Test session», поэтому сначала берём имя из {@link ILaunch}
     * (публичный getLaunch() реализации Session), а для других реализаций/заглушек —
     * {@link ITestRunSession#getName()} согласно контракту интерфейса.
     */
    static String launchConfigurationName(ITestRunSession session) {
        if (session == null) {
            return null;
        }
        try {
            Method getLaunch = session.getClass().getMethod("getLaunch");
            Object launch = getLaunch.invoke(session);
            if (launch instanceof ILaunch) {
                ILaunchConfiguration configuration = ((ILaunch) launch).getLaunchConfiguration();
                if (configuration != null) {
                    String name = configuration.getName();
                    if (name != null && !name.trim().isEmpty()) {
                        return name.trim();
                    }
                }
            }
        } catch (Throwable ignored) {
            // другой API/реализация — используем getName() интерфейса
        }
        try {
            String name = session.getName();
            return name == null || name.trim().isEmpty() ? null : name.trim();
        } catch (Throwable t) {
            return null;
        }
    }

    static IProject project(ITestRunSession session) {
        if (session == null) {
            return null;
        }
        try {
            IV8Project launched = session.getLaunchedProject();
            if (launched == null) {
                return null;
            }
            return launched.getProject();
        } catch (Throwable t) {
            return null;
        }
    }

    static Path projectPath(IProject project) {
        if (project == null) {
            return null;
        }
        try {
            IPath location = project.getLocation();
            return location == null ? null : Path.of(location.toOSString());
        } catch (Throwable t) {
            return null;
        }
    }
}
