package ru.rsv.edt.infostart.publisher.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.IExtensionRegistry;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.Plugin;
import org.junit.Test;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;

import ru.rsv.edt.infostart.publisher.InfostartPublisherPlugin;

/**
 * Smoke-проверка загрузки bundle в OSGi-среде Tycho Surefire и статической
 * регистрации команды/обработчика/пункта меню.
 */
public class BundlesSmokeTest {

    private static final String CORE_BUNDLE = "ru.rsv.edt.infostart.publisher";
    private static final String COMMAND_ID = "ru.rsv.edt.infostart.publisher.publish";
    private static final String HANDLER_CLASS = "ru.rsv.edt.infostart.publisher.ui.PublishHandler";
    private static final String EXTENSION_NATURE = "com._1c.g5.v8.dt.core.V8ExtensionNature";

    @Test
    public void coreBundleLoadsWithoutErrors() {
        Bundle bundle = Platform.getBundle(CORE_BUNDLE);
        assertNotNull("bundle ядра должен быть установлен", bundle);
        assertTrue("bundle ядра должен быть RESOLVED или ACTIVE, состояние=" + bundle.getState(),
                bundle.getState() == Bundle.RESOLVED || bundle.getState() == Bundle.ACTIVE);
        assertEquals("ru.rsv.edt.infostart.publisher", bundle.getSymbolicName());
    }

    @Test
    public void activatorStartsAndPluginInstanceAvailable() throws Exception {
        Bundle bundle = Platform.getBundle(CORE_BUNDLE);
        bundle.start(Bundle.START_TRANSIENT);
        assertNotNull("активатор плагина должен быть создан", InfostartPublisherPlugin.getDefault());
        Plugin plugin = InfostartPublisherPlugin.getDefault();
        BundleContext context = plugin.getBundle().getBundleContext();
        assertNotNull(context);
        assertEquals(CORE_BUNDLE, plugin.getBundle().getSymbolicName());
    }

    @Test
    public void pluginIsNotActivatedByLazyPolicyUntilRequested() {
        // Косвенная проверка Bundle-ActivationPolicy: lazy не мешает ручному старту.
        Bundle bundle = FrameworkUtil.getBundle(InfostartPublisherPlugin.class);
        assertNotNull(bundle);
        assertNotNull(bundle.getHeaders().get("Bundle-ActivationPolicy"));
        assertEquals("lazy", bundle.getHeaders().get("Bundle-ActivationPolicy"));
    }

    @Test
    public void publishCommandRegistered() {
        IExtensionRegistry registry = Platform.getExtensionRegistry();
        assertNotNull(registry);
        boolean found = false;
        IConfigurationElement[] elements = registry.getConfigurationElementsFor("org.eclipse.ui.commands");
        for (IConfigurationElement element : elements) {
            if ("command".equals(element.getName()) && COMMAND_ID.equals(element.getAttribute("id"))) {
                found = true;
                assertEquals("Опубликовать на Infostart…", element.getAttribute("name"));
            }
        }
        assertTrue("команда " + COMMAND_ID + " должна быть зарегистрирована", found);
    }

    @Test
    public void publishHandlerRegistered() {
        boolean found = false;
        IConfigurationElement[] elements = Platform.getExtensionRegistry()
                .getConfigurationElementsFor("org.eclipse.ui.handlers");
        for (IConfigurationElement element : elements) {
            if ("handler".equals(element.getName()) && COMMAND_ID.equals(element.getAttribute("commandId"))) {
                found = true;
                assertEquals(HANDLER_CLASS, element.getAttribute("class"));
            }
        }
        assertTrue("handler команды публикации должен быть зарегистрирован", found);
    }

    @Test
    public void contextMenuItemVisibleOnlyForExtensionNature() {
        IConfigurationElement[] contributions = Platform.getExtensionRegistry()
                .getConfigurationElementsFor("org.eclipse.ui.menus");
        IConfigurationElement command = null;
        for (IConfigurationElement contribution : contributions) {
            if (!"menuContribution".equals(contribution.getName())) {
                continue;
            }
            for (IConfigurationElement child : contribution.getChildren("command")) {
                if (COMMAND_ID.equals(child.getAttribute("commandId"))) {
                    command = child;
                }
            }
        }
        assertNotNull("пункт контекстного меню публикации должен быть зарегистрирован", command);
        assertEquals("Опубликовать на Infostart…", command.getAttribute("label"));
        IConfigurationElement[] visibleWhen = command.getChildren("visibleWhen");
        assertEquals(1, visibleWhen.length);
        IConfigurationElement[] with = visibleWhen[0].getChildren("with");
        assertEquals(1, with.length);
        assertEquals("selection", with[0].getAttribute("variable"));
        IConfigurationElement[] iterate = with[0].getChildren("iterate");
        assertEquals(1, iterate.length);
        IConfigurationElement[] adapt = iterate[0].getChildren("adapt");
        assertEquals(1, adapt.length);
        assertEquals("org.eclipse.core.resources.IProject", adapt[0].getAttribute("type"));
        IConfigurationElement[] tests = adapt[0].getChildren("test");
        assertEquals(1, tests.length);
        assertEquals("org.eclipse.core.resources.projectNature", tests[0].getAttribute("property"));
        assertEquals(EXTENSION_NATURE, tests[0].getAttribute("value"));
    }

    @Test
    public void propertyPageRegisteredAndSeparateSettingsCommandRemoved() {
        IExtensionRegistry registry = Platform.getExtensionRegistry();
        for (IConfigurationElement element : registry.getConfigurationElementsFor("org.eclipse.ui.commands")) {
            assertTrue("дублирующая команда настроек не должна быть зарегистрирована",
                    !("command".equals(element.getName())
                            && "ru.rsv.edt.infostart.publisher.settings".equals(element.getAttribute("id"))));
        }
        for (IConfigurationElement element : registry.getConfigurationElementsFor("org.eclipse.ui.handlers")) {
            assertTrue("handler удалённой команды настроек не должен быть зарегистрирован",
                    !("handler".equals(element.getName())
                            && "ru.rsv.edt.infostart.publisher.settings".equals(element.getAttribute("commandId"))));
        }
        for (IConfigurationElement element : registry.getConfigurationElementsFor("org.eclipse.ui.menus")) {
            for (IConfigurationElement command : element.getChildren("command")) {
                assertTrue("дублирующего пункта настроек не должно быть в контекстном меню",
                        !"ru.rsv.edt.infostart.publisher.settings".equals(command.getAttribute("commandId")));
            }
        }

        boolean pageFound = false;
        for (IConfigurationElement element : registry.getConfigurationElementsFor("org.eclipse.ui.propertyPages")) {
            if ("page".equals(element.getName())
                    && "ru.rsv.edt.infostart.publisher.projectSettings".equals(element.getAttribute("id"))) {
                pageFound = true;
                assertEquals("ru.rsv.edt.infostart.publisher.ui.ProjectSettingsPage",
                        element.getAttribute("class"));
                // adaptable="true" без objectClass приводит к NPE в LegacyResourceSupport.getAdapter.
                assertEquals("org.eclipse.core.resources.IProject", element.getAttribute("objectClass"));
                assertEquals("true", element.getAttribute("adaptable"));
            }
        }
        assertTrue("страница свойств проекта должна быть зарегистрирована", pageFound);
    }

    @Test
    public void startupExtensionForJUnitBridgeIsRegistered() {
        boolean found = false;
        for (IConfigurationElement element : Platform.getExtensionRegistry()
                .getConfigurationElementsFor("org.eclipse.ui.startup")) {
            if ("startup".equals(element.getName())
                    && "ru.rsv.edt.infostart.publisher.ui.InfostartStartup".equals(element.getAttribute("class"))) {
                found = true;
            }
        }
        assertTrue("ранняя подписка на edt-test-runner должна быть зарегистрирована в org.eclipse.ui.startup", found);
    }

    @Test
    public void coreManifestHasNoHardRequirementOnTestRunner() {
        Bundle bundle = Platform.getBundle(CORE_BUNDLE);
        String requireBundle = String.valueOf(bundle.getHeaders().get("Require-Bundle"));
        assertNotNull(requireBundle);
        assertFalse("ядро не должно требовать ru.biatech.edt.junit: " + requireBundle,
                requireBundle.contains("ru.biatech.edt.junit"));
        assertFalse("ядро не должно требовать наш fragment как жёсткую зависимость: " + requireBundle,
                requireBundle.contains("ru.rsv.edt.infostart.publisher.junit"));
    }

    @Test
    public void coreLoadsWithoutEdtTestRunnerInstalled() {
        // В этом OSGi-прогоне тест-раннер намеренно отсутствует: тестовый bundle его не требует,
        // а ядро не имеет на него Require-Bundle.
        assertNull("edt-test-runner не должен подмешиваться в smoke-прогон ядра",
                Platform.getBundle("ru.biatech.edt.junit"));
        assertNull("extension point тест-раннера не должен быть доступен",
                Platform.getExtensionRegistry().getExtensionPoint("ru.biatech.edt.junit.testRunListeners"));
        Bundle bundle = Platform.getBundle(CORE_BUNDLE);
        assertFalse("ядро не должно зависеть от тест-раннера", bundle == null);
    }
}
