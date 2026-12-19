package ru.rsv.edt.infostart.publisher.junit.internal;

import ru.biatech.edt.junit.model.ITestCaseElement;
import ru.biatech.edt.junit.model.ITestElement;
import ru.biatech.edt.junit.model.ITestElementContainer;
import ru.biatech.edt.junit.model.ITestRunSession;
import ru.biatech.edt.junit.model.TestResult;
import ru.rsv.edt.infostart.publisher.core.TestRunStatistics;

/**
 * Обход дерева {@link ITestRunSession} и подсчёт результатов тестовых случаев.
 * Ссылки на элементы дерева не сохраняются.
 */
final class SessionResultAnalyzer {

    private SessionResultAnalyzer() {
    }

    static TestRunStatistics analyze(ITestRunSession session) {
        Counter counter = new Counter();
        if (session == null) {
            return TestRunStatistics.empty();
        }
        for (ITestElement child : safeChildren(session)) {
            visit(child, counter);
        }
        // Страховка: если сессия/набор сообщает FAILURE/ERROR, но листовых падений не найдено,
        // не открываем гейт как зелёный.
        TestResult sessionResult = safeResult(session);
        if (sessionResult == TestResult.FAILURE && counter.failures == 0 && counter.errors == 0) {
            counter.failures++;
        } else if (sessionResult == TestResult.ERROR && counter.failures == 0 && counter.errors == 0) {
            counter.errors++;
        }
        return new TestRunStatistics(counter.passed, counter.skipped, counter.failures, counter.errors, counter.notRun);
    }

    private static void visit(ITestElement element, Counter counter) {
        if (element == null) {
            return;
        }
        if (element instanceof ITestCaseElement) {
            TestResult result = safeResult(element);
            if (result == TestResult.OK) {
                counter.passed++;
            } else if (result == TestResult.FAILURE) {
                counter.failures++;
            } else if (result == TestResult.ERROR) {
                counter.errors++;
            } else if (result == TestResult.SKIPPED) {
                counter.skipped++;
            } else {
                counter.notRun++;
            }
            return;
        }
        if (element instanceof ITestElementContainer) {
            for (ITestElement child : safeChildren((ITestElementContainer) element)) {
                visit(child, counter);
            }
            return;
        }
        counter.notRun++;
    }

    private static TestResult safeResult(ITestElement element) {
        try {
            return element.getResultStatus(false);
        } catch (RuntimeException e) {
            return TestResult.UNDEFINED;
        }
    }

    private static ITestElement[] safeChildren(ITestElementContainer container) {
        try {
            ITestElement[] children = container.getChildren();
            return children == null ? new ITestElement[0] : children;
        } catch (RuntimeException e) {
            return new ITestElement[0];
        }
    }

    private static final class Counter {
        int passed;
        int skipped;
        int failures;
        int errors;
        int notRun;
    }
}
