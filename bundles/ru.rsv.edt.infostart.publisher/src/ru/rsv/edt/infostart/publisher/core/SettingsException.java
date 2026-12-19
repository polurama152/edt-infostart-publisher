package ru.rsv.edt.infostart.publisher.core;

/**
 * Ошибка настроек публикации (имя цели, состояние списка целей и т. п.).
 */
public final class SettingsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SettingsException(String message) {
        super(message);
    }
}
