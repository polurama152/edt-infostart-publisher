package ru.rsv.edt.infostart.publisher.core;

import java.util.Objects;

import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.osgi.service.prefs.BackingStoreException;

/**
 * Хранилище несекретных настроек в workspace preferences Eclipse
 * (файлы {@code .metadata/.plugins/org.eclipse.core.runtime/.settings}).
 * В файлы проекта и 1С-проекты ничего не пишется.
 */
public final class PreferencesKeyValueStore implements KeyValueStore {

    private final IEclipsePreferences node;

    public PreferencesKeyValueStore(IEclipsePreferences node) {
        this.node = Objects.requireNonNull(node, "node");
    }

    @Override
    public String get(String key) {
        return node.get(key, null);
    }

    @Override
    public void put(String key, String value) {
        if (value == null) {
            node.remove(key);
        } else {
            node.put(key, value);
        }
    }

    @Override
    public void remove(String key) {
        node.remove(key);
    }

    @Override
    public void flush() {
        try {
            node.flush();
        } catch (BackingStoreException e) {
            throw new IllegalStateException("Не удалось сохранить настройки Infostart Publisher в workspace preferences.");
        }
    }
}
