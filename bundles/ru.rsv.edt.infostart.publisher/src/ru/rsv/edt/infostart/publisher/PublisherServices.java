package ru.rsv.edt.infostart.publisher;

import java.time.Clock;
import java.util.Objects;

import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.core.runtime.preferences.InstanceScope;

import ru.rsv.edt.infostart.publisher.core.CfeFileValidator;
import ru.rsv.edt.infostart.publisher.core.EclipseRunnerAvailability;
import ru.rsv.edt.infostart.publisher.core.EquinoxSecretStore;
import ru.rsv.edt.infostart.publisher.core.ExtensionProjectService;
import ru.rsv.edt.infostart.publisher.core.InfostartApiClient;
import ru.rsv.edt.infostart.publisher.core.KeyValueStore;
import ru.rsv.edt.infostart.publisher.core.PreferencesKeyValueStore;
import ru.rsv.edt.infostart.publisher.core.PublicationGateway;
import ru.rsv.edt.infostart.publisher.core.ProjectSettingsRepository;
import ru.rsv.edt.infostart.publisher.core.PublishCommand;
import ru.rsv.edt.infostart.publisher.core.PublishCoordinator;
import ru.rsv.edt.infostart.publisher.core.PublisherSettingsService;
import ru.rsv.edt.infostart.publisher.core.RunnerAvailability;
import ru.rsv.edt.infostart.publisher.core.SecretStore;
import ru.rsv.edt.infostart.publisher.core.SourceFingerprint;
import ru.rsv.edt.infostart.publisher.core.TestGateService;
import ru.rsv.edt.infostart.publisher.core.TestRunRecorder;
import ru.rsv.edt.infostart.publisher.core.TestRunRepository;

/**
 * Точка сборки сервисов ядра. В работе используется {@link #createDefaults()},
 * в тестах — перегрузки {@code create(...)}.
 */
public final class PublisherServices {

    private final KeyValueStore store;
    private final PublisherSettingsService settings;
    private final TestRunRepository testRunRepository;
    private final TestRunRecorder testRunRecorder;
    private final TestGateService testGateService;
    private final ExtensionProjectService extensionProjectService;
    private final RunnerAvailability runnerAvailability;
    private final SourceFingerprint sourceFingerprint;
    private final PublicationGateway apiClient;
    private final PublishCoordinator publishCoordinator;
    private final PublishCommand publishCommand;

    private PublisherServices(KeyValueStore store, SecretStore secrets, RunnerAvailability availability, Clock clock,
            PublicationGateway apiClient) {
        this.store = Objects.requireNonNull(store, "store");
        this.runnerAvailability = Objects.requireNonNull(availability, "availability");
        ProjectSettingsRepository projects = new ProjectSettingsRepository(store);
        this.settings = new PublisherSettingsService(projects, Objects.requireNonNull(secrets, "secrets"));
        this.testRunRepository = new TestRunRepository(store);
        this.sourceFingerprint = new SourceFingerprint();
        this.testRunRecorder = new TestRunRecorder(testRunRepository, sourceFingerprint, Objects.requireNonNull(clock, "clock"));
        this.testGateService = new TestGateService(testRunRepository, sourceFingerprint, availability);
        this.extensionProjectService = new ExtensionProjectService();
        this.apiClient = Objects.requireNonNull(apiClient, "apiClient");
        this.publishCoordinator = new PublishCoordinator(settings, testGateService, apiClient, new CfeFileValidator(), clock);
        this.publishCommand = new PublishCommand(publishCoordinator);
    }

    /** Рабочая конфигурация: workspace preferences, Eclipse Secure Storage, системные часы. */
    public static PublisherServices createDefaults() {
        IEclipsePreferences node = InstanceScope.INSTANCE.getNode(InfostartPublisherPlugin.PLUGIN_ID);
        KeyValueStore store = new PreferencesKeyValueStore(node);
        return create(store, new EquinoxSecretStore(), new EclipseRunnerAvailability(), Clock.systemDefaultZone(),
                new InfostartApiClient());
    }

    public static PublisherServices create(KeyValueStore store, SecretStore secrets, RunnerAvailability availability, Clock clock) {
        return create(store, secrets, availability, clock, new InfostartApiClient());
    }

    public static PublisherServices create(KeyValueStore store, SecretStore secrets, RunnerAvailability availability,
            Clock clock, PublicationGateway apiClient) {
        return new PublisherServices(store, secrets, availability, clock, apiClient);
    }

    public KeyValueStore store() {
        return store;
    }

    public PublisherSettingsService settings() {
        return settings;
    }

    public TestRunRepository testRunRepository() {
        return testRunRepository;
    }

    public TestRunRecorder testRunRecorder() {
        return testRunRecorder;
    }

    public TestGateService testGateService() {
        return testGateService;
    }

    public ExtensionProjectService extensionProjectService() {
        return extensionProjectService;
    }

    public RunnerAvailability runnerAvailability() {
        return runnerAvailability;
    }

    public SourceFingerprint sourceFingerprint() {
        return sourceFingerprint;
    }

    public PublicationGateway publicationGateway() {
        return apiClient;
    }

    public PublishCoordinator coordinator() {
        return publishCoordinator;
    }

    public PublishCommand publishCommand() {
        return publishCommand;
    }
}
