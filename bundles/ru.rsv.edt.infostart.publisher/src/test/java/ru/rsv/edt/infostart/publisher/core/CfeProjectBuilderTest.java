package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.file.Path;

import org.eclipse.core.runtime.NullProgressMonitor;
import org.junit.Test;

/**
 * Проверки безопасных входных условий CfeProjectBuilder без запуска EDT/1С.
 * Сам экспорт .cfe выполняется штатными сервисами EDT в живом workbench.
 */
public class CfeProjectBuilderTest {

    @Test
    public void suggestedFileNameContainsExtensionAndProjectVersion() {
        assertEquals("RSV_Маркетплейсы_1.0.13.0.cfe",
                CfeProjectBuilder.suggestedFileName("RSV_Маркетплейсы", "1.0.13.0"));
        // Недопустимые для имени файла Windows символы заменяются.
        assertEquals("Расш_ение_1.0.cfe", CfeProjectBuilder.suggestedFileName("Расш/ение", "1.0"));
        assertEquals("extension.cfe", CfeProjectBuilder.suggestedFileName("  ", ""));
    }

    @Test
    public void buildRejectsMissingProjectInfoAndDestination() {
        CfeProjectBuilder builder = new CfeProjectBuilder();
        try {
            builder.build(null, Path.of("x.cfe"), new NullProgressMonitor());
            fail("без ExtensionProjectInfo сборка должна отклоняться");
        } catch (CfeProjectBuilder.BuildException expected) {
            assertTrue(expected.getMessage().contains("данные проекта"));
        }
        ExtensionProjectInfo info = new ExtensionProjectInfo(null, "Проект", "Расширение", "1.0.0", null);
        try {
            builder.build(info, null, new NullProgressMonitor());
            fail("без пути назначения сборка должна отклоняться");
        } catch (CfeProjectBuilder.BuildException expected) {
            assertTrue(expected.getMessage().contains("путь"));
        }
    }

    @Test
    public void buildRejectsDestinationWithoutCfeExtension() throws Exception {
        ExtensionProjectInfo info = new ExtensionProjectInfo(null, "Проект", "Расширение", "1.0.0", null);
        try {
            new CfeProjectBuilder().build(info, Path.of("not-a-cfe.zip"), new NullProgressMonitor());
            fail("файл с расширением не .cfe не должен собираться");
        } catch (CfeProjectBuilder.BuildException expected) {
            assertTrue(expected.getMessage().contains(".cfe"));
        }
    }
}
