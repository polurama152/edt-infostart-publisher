package ru.rsv.edt.infostart.publisher.junit.internal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import ru.biatech.edt.junit.model.ITestCaseElement;
import ru.biatech.edt.junit.model.ITestElement;
import ru.biatech.edt.junit.model.ITestRunSession;
import ru.biatech.edt.junit.model.ITestSuiteElement;
import ru.biatech.edt.junit.model.TestResult;
import ru.biatech.edt.junit.model.TestStatus;
import ru.biatech.edt.junit.model.report.ErrorInfo;

import com._1c.g5.v8.dt.core.platform.IV8Project;

/** Тестовые реализации модели edt-test-runner (без запуска EDT). */
final class FakeTree {

    private FakeTree() {
    }

    static ITestCaseElement testCase(String name, TestResult result) {
        return new FakeCase(name, result);
    }

    static ITestSuiteElement suite(String name, ITestElement... children) {
        return new FakeSuite(name, children, null);
    }

    static ITestRunSession session(String name, IV8Project project, ITestElement... children) {
        return new FakeSession(name, project, children);
    }

    static final class FakeCase implements ITestCaseElement {
        private final String name;
        private final TestResult result;

        FakeCase(String name, TestResult result) {
            this.name = name;
            this.result = result;
        }

        @Override
        public ITestSuiteElement getParent() {
            return null;
        }

        @Override
        public TestStatus getStatus() {
            return TestStatus.OK;
        }

        @Override
        public String getClassName() {
            return "FakeTestClass";
        }

        @Override
        public TestResult getResultStatus(boolean includeChildren) {
            return result;
        }

        @Override
        public double getElapsedTimeInSeconds() {
            return 0;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Stream<ErrorInfo> getErrorsList() {
            return Stream.empty();
        }

        @Override
        public String getMethodName() {
            return name;
        }

        @Override
        public String getContext() {
            return "Server";
        }

        @Override
        public String getDisplayName() {
            return name;
        }
    }

    static final class FakeSuite implements ITestSuiteElement {
        private final String name;
        private final ITestElement[] children;
        private final TestResult ownFailure;

        FakeSuite(String name, ITestElement[] children, TestResult ownFailure) {
            this.name = name;
            this.children = children == null ? new ITestElement[0] : children;
            this.ownFailure = ownFailure;
        }

        @Override
        public ITestSuiteElement getParent() {
            return null;
        }

        @Override
        public TestStatus getStatus() {
            return TestStatus.OK;
        }

        @Override
        public String getClassName() {
            return "FakeSuiteClass";
        }

        @Override
        public TestResult getResultStatus(boolean includeChildren) {
            if (!includeChildren) {
                return ownFailure == null ? TestResult.OK : ownFailure;
            }
            if (ownFailure == TestResult.ERROR || ownFailure == TestResult.FAILURE) {
                return ownFailure;
            }
            for (ITestElement child : children) {
                TestResult childResult = child.getResultStatus(true);
                if (childResult == TestResult.ERROR) {
                    return TestResult.ERROR;
                }
                if (childResult == TestResult.FAILURE) {
                    return TestResult.FAILURE;
                }
            }
            return TestResult.OK;
        }

        @Override
        public double getElapsedTimeInSeconds() {
            return 0;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Stream<ErrorInfo> getErrorsList() {
            return Stream.empty();
        }

        @Override
        public ITestElement[] getChildren() {
            return children;
        }

        @Override
        public String getContext() {
            return "Server";
        }

        @Override
        public String getDisplayName() {
            return name;
        }
    }

    static class FakeSession implements ITestRunSession {
        private final String name;
        private final IV8Project project;
        private final ITestElement[] children;
        private final TestResult sessionResult;

        FakeSession(String name, IV8Project project, ITestElement[] children) {
            this(name, project, children, null);
        }

        FakeSession(String name, IV8Project project, ITestElement[] children, TestResult sessionResult) {
            this.name = name;
            this.project = project;
            this.children = children == null ? new ITestElement[0] : children;
            this.sessionResult = sessionResult;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public IV8Project getLaunchedProject() {
            return project;
        }

        @Override
        public ITestElement[] getChildren() {
            return children;
        }

        @Override
        public ITestSuiteElement getParent() {
            return null;
        }

        @Override
        public TestStatus getStatus() {
            return TestStatus.OK;
        }

        @Override
        public String getClassName() {
            return null;
        }

        @Override
        public TestResult getResultStatus(boolean includeChildren) {
            return sessionResult == null ? TestResult.OK : sessionResult;
        }

        @Override
        public double getElapsedTimeInSeconds() {
            return 0;
        }

        @Override
        public Stream<ErrorInfo> getErrorsList() {
            return Stream.empty();
        }
    }

    static ITestElement[] list(ITestElement... elements) {
        List<ITestElement> copy = new ArrayList<>(Arrays.asList(elements));
        return copy.toArray(new ITestElement[0]);
    }
}
