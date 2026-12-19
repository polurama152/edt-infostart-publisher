package ru.rsv.edt.infostart.publisher.core;

/**
 * Доступность установленного edt-test-runner и нашего интеграционного fragment'а.
 */
@FunctionalInterface
public interface RunnerAvailability {

    boolean isAvailable();
}
