package ru.rsv.edt.infostart.publisher.junit.internal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.stream.Stream;

import org.junit.Test;

import ru.biatech.edt.junit.model.ITestElement;
import ru.biatech.edt.junit.model.ITestRunSession;
import ru.biatech.edt.junit.model.TestResult;
import ru.rsv.edt.infostart.publisher.core.TestRunStatistics;

public class SessionResultAnalyzerTest {

    @Test
    public void countsAllResultKindsInTree() {
        ITestRunSession session = FakeTree.session("cfg", null,
                FakeTree.suite("suite1",
                        FakeTree.testCase("ok1", TestResult.OK),
                        FakeTree.testCase("ok2", TestResult.OK),
                        FakeTree.testCase("failure", TestResult.FAILURE)),
                FakeTree.suite("suite2",
                        FakeTree.testCase("error", TestResult.ERROR),
                        FakeTree.testCase("skipped", TestResult.SKIPPED),
                        FakeTree.testCase("undefined", TestResult.UNDEFINED)));

        TestRunStatistics stats = SessionResultAnalyzer.analyze(session);

        assertEquals(2, stats.passed);
        assertEquals(1, stats.skipped);
        assertEquals(1, stats.failures);
        assertEquals(1, stats.errors);
        assertEquals(1, stats.notRun);
        assertEquals(6, stats.total());
        assertEquals(4, stats.executed());
        assertFalse(stats.isSuccessful());
    }

    @Test
    public void successfulGreenTree() {
        ITestRunSession session = FakeTree.session("cfg", null,
                FakeTree.suite("suite",
                        FakeTree.testCase("ok1", TestResult.OK),
                        FakeTree.testCase("ok2", TestResult.OK)));
        TestRunStatistics stats = SessionResultAnalyzer.analyze(session);
        assertEquals(2, stats.passed);
        assertEquals(0, stats.failures);
        assertEquals(0, stats.errors);
        assertTrue(stats.isSuccessful());
    }

    @Test
    public void emptySessionHasNoExecutedTests() {
        TestRunStatistics stats = SessionResultAnalyzer.analyze(FakeTree.session("cfg", null));
        assertEquals(0, stats.total());
        assertEquals(0, stats.passed);
        assertFalse(stats.isSuccessful());
    }

    @Test
    public void allSkippedIsNotSuccess() {
        ITestRunSession session = FakeTree.session("cfg", null,
                FakeTree.testCase("s1", TestResult.SKIPPED),
                FakeTree.testCase("s2", TestResult.SKIPPED));
        TestRunStatistics stats = SessionResultAnalyzer.analyze(session);
        assertEquals(2, stats.skipped);
        assertEquals(0, stats.passed);
        assertFalse(stats.isSuccessful());
    }

    @Test
    public void nestedSuitesAreTraversed() {
        ITestElement deeplyNested = FakeTree.suite("outer",
                FakeTree.suite("inner",
                        FakeTree.suite("deepest", FakeTree.testCase("ok", TestResult.OK))));
        TestRunStatistics stats = SessionResultAnalyzer.analyze(FakeTree.session("cfg", null, deeplyNested));
        assertEquals(1, stats.passed);
        assertTrue(stats.isSuccessful());
    }

    @Test
    public void sessionLevelFailureWithoutFailedLeafStillBlocks() {
        ITestRunSession session = new FakeTree.FakeSession("cfg", null,
                new ITestElement[] {FakeTree.testCase("ok", TestResult.OK)}, TestResult.FAILURE);
        TestRunStatistics stats = SessionResultAnalyzer.analyze(session);
        assertEquals(1, stats.passed);
        assertEquals(1, stats.failures);
        assertFalse(stats.isSuccessful());
    }

    @Test
    public void sessionLevelErrorWithoutFailedLeafStillBlocks() {
        ITestRunSession session = new FakeTree.FakeSession("cfg", null,
                new ITestElement[] {FakeTree.testCase("ok", TestResult.OK)}, TestResult.ERROR);
        TestRunStatistics stats = SessionResultAnalyzer.analyze(session);
        assertEquals(1, stats.errors);
        assertFalse(stats.isSuccessful());
    }

    @Test
    public void nullSessionAndNullChildrenAreTolerated() {
        assertEquals(0, SessionResultAnalyzer.analyze(null).total());
        ITestElement[] children = new ITestElement[] {null, FakeTree.testCase("ok", TestResult.OK)};
        TestRunStatistics stats = SessionResultAnalyzer.analyze(new FakeTree.FakeSession("cfg", null, children));
        assertEquals(1, stats.passed);
        assertEquals(0, stats.notRun);
        assertEquals(1, stats.total());
    }

    @Test
    public void brokenChildrenAccessDoesNotThrow() {
        ITestRunSession broken = new FakeTree.FakeSession("cfg", null, new ITestElement[0]) {
            @Override
            public ITestElement[] getChildren() {
                return null;
            }
        };
        assertEquals(0, SessionResultAnalyzer.analyze(broken).total());
        // Stream<ErrorInfo> из интерфейса не используется анализатором — только дерево.
        assertTrue(broken.getErrorsList() != null);
        Stream.empty().close();
    }
}
