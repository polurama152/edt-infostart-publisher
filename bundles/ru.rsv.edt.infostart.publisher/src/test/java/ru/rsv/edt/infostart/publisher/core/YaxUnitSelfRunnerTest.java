package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import ru.rsv.edt.infostart.publisher.core.YaxUnitSelfRunner.Result;
import ru.rsv.edt.infostart.publisher.core.YaxUnitSelfRunner.SelfTestException;

/**
 * Проверка чтения jUnit-отчёта YAxUnit без запуска 1С.
 */
public class YaxUnitSelfRunnerTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void parsesSuccessfulJunitReport() throws Exception {
        Path report = tmp.newFile("junit.xml").toPath();
        Files.write(report, ("<testsuites>"
                + "<testsuite name=\"tests\" tests=\"22\" failures=\"0\" errors=\"0\" skipped=\"1\"/>"
                + "</testsuites>").getBytes(StandardCharsets.UTF_8));

        Result result = YaxUnitSelfRunner.parseReport(report);

        assertEquals(22, result.tests);
        assertEquals(21, result.passed);
        assertEquals(1, result.skipped);
        assertEquals(0, result.failures);
        assertEquals(0, result.errors);
        assertTrue(result.isSuccessful());
    }

    @Test
    public void failuresCloseTheResult() throws Exception {
        Path report = tmp.newFile("junit.xml").toPath();
        Files.write(report, ("<testsuite tests=\"5\" failures=\"1\" errors=\"1\" skipped=\"0\"/>")
                .getBytes(StandardCharsets.UTF_8));

        Result result = YaxUnitSelfRunner.parseReport(report);
        assertEquals(3, result.passed);
        assertFalse(result.isSuccessful());
    }

    @Test
    public void missingReportIsAnError() throws Exception {
        Path report = tmp.getRoot().toPath().resolve("absent.xml");
        try {
            YaxUnitSelfRunner.parseReport(report);
            fail("отсутствующий отчёт должен считаться ошибкой");
        } catch (SelfTestException expected) {
            assertTrue(expected.getMessage().contains("отчёт"));
        }
    }

    @Test
    public void yaxUnitExtensionIsDetectedCaseInsensitively() {
        assertTrue(YaxUnitSelfRunner.containsYaxUnitExtension(List.of("YAXUNIT")));
        assertTrue(YaxUnitSelfRunner.containsYaxUnitExtension(List.of("yaxunit")));
        assertTrue(YaxUnitSelfRunner.containsYaxUnitExtension(List.of("МоёРасширение", " YaxUnit ")));
        assertFalse(YaxUnitSelfRunner.containsYaxUnitExtension(List.of("МоёРасширение")));
        assertFalse(YaxUnitSelfRunner.containsYaxUnitExtension(List.of()));
        assertFalse(YaxUnitSelfRunner.containsYaxUnitExtension(null));
    }
}
