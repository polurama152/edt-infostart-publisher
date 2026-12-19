package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.file.Path;

import org.junit.Test;

public class ExtensionProjectInfoTest {

    @Test
    public void versionIsTrimmedAndRetained() {
        ExtensionProjectInfo info = new ExtensionProjectInfo(null, "УТ11.RSV_OzonКонтент", "RSV_Маркетплейсы",
                " 1.0.13.0 ", Path.of("D:/edt/УТ11.RSV_OzonКонтент"));
        assertEquals("1.0.13.0", info.getVersion());
        assertEquals("RSV_Маркетплейсы", info.getExtensionName());
        assertEquals("УТ11.RSV_OzonКонтент", info.getProjectName());
    }

    @Test
    public void blankVersionRejectedWithClearMessage() {
        for (String version : new String[] {null, "", "   "}) {
            try {
                new ExtensionProjectInfo(null, "Проект", "Расширение", version, Path.of("D:/p"));
                fail("пустая версия должна отклоняться");
            } catch (ExtensionProjectException e) {
                assertTrue(e.getMessage().contains("Версия расширения не заполнена"));
                assertTrue(e.getMessage().contains("Configuration.mdo"));
            }
        }
    }

    @Test
    public void blankExtensionNameFallsBackToProjectName() {
        ExtensionProjectInfo info = new ExtensionProjectInfo(null, "Мой.Проект", " ", "1.0.0.0", null);
        assertEquals("Мой.Проект", info.getExtensionName());
    }

    @Test
    public void blankProjectNameRejected() {
        try {
            new ExtensionProjectInfo(null, "  ", "X", "1.0.0.0", null);
            fail();
        } catch (ExtensionProjectException e) {
            assertFalse(e.getMessage().isEmpty());
        }
    }

    @Test
    public void serviceRecognizesExtensionNatureConstant() {
        assertEquals("com._1c.g5.v8.dt.core.V8ExtensionNature", ExtensionProjectService.EXTENSION_NATURE_ID);
    }
}
