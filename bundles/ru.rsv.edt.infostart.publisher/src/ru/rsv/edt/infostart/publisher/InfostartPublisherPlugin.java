package ru.rsv.edt.infostart.publisher;

import org.eclipse.ui.plugin.AbstractUIPlugin;
import org.osgi.framework.BundleContext;

/**
 * Активатор плагина Infostart Publisher.
 */
public final class InfostartPublisherPlugin extends AbstractUIPlugin {

    public static final String PLUGIN_ID = "ru.rsv.edt.infostart.publisher";

    private static InfostartPublisherPlugin instance;
    private PublisherServices services;

    @Override
    public void start(BundleContext context) throws Exception {
        super.start(context);
        instance = this;
        services = PublisherServices.createDefaults();
    }

    @Override
    public void stop(BundleContext context) throws Exception {
        services = null;
        instance = null;
        super.stop(context);
    }

    /**
     * @return единственный экземпляр плагина или {@code null}, если плагин ещё не активирован
     */
    public static InfostartPublisherPlugin getDefault() {
        return instance;
    }

    /** Сервисы ядра; доступны после запуска активатора. */
    public PublisherServices services() {
        PublisherServices current = services;
        if (current == null) {
            throw new IllegalStateException("Infostart Publisher: сервисы плагина недоступны (bundle не активирован).");
        }
        return current;
    }
}
