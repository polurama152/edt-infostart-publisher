package ru.rsv.edt.infostart.publisher.core;

/**
 * Проект не является доступным расширением конфигурации EDT или его модель/версия не прочитаны.
 */
public final class ExtensionProjectException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ExtensionProjectException(String message) {
        super(message);
    }

    public ExtensionProjectException(String message, Throwable cause) {
        super(message, cause);
    }
}
