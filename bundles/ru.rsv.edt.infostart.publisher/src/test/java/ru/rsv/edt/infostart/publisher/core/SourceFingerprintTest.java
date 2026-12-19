package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class SourceFingerprintTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private final SourceFingerprint fingerprint = new SourceFingerprint();

    private Path projectWithSources() throws Exception {
        Path root = tmp.newFolder("extension").toPath();
        write(root, "src/Configuration/Configuration.mdo", "<configuration><version>1.0.13.0</version></configuration>");
        write(root, "src/CommonModules/МойМодуль/Module.bsl", "Процедура Тест() КонецПроцедуры");
        write(root, ".project", "<projectDescription/>");
        write(root, ".classpath", "<classpath/>");
        write(root, ".settings/org.eclipse.core.resources.prefs", "encoding=UTF-8");
        write(root, "bin/МойМодуль.class", "compiled");
        write(root, "target/generated.txt", "build output");
        write(root, "build/out.txt", "build output");
        write(root, "out/out.txt", "build output");
        write(root, "output/out.txt", "build output");
        write(root, ".git/config", "[core]");
        write(root, "dist/Расширение.cfe", "cfe-binary-old");
        write(root, "sub/dir/ignored.cfe", "cfe-binary-old-2");
        return root;
    }

    private static void write(Path root, String relative, String content) throws Exception {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void excludedFilesDoNotAffectFingerprint() throws Exception {
        Path root = projectWithSources();
        String before = fingerprint.compute(root);

        write(root, ".project", "<projectDescription>changed</projectDescription>");
        write(root, ".classpath", "<classpath>changed</classpath>");
        write(root, ".settings/another.prefs", "changed");
        write(root, "bin/New.class", "changed");
        write(root, "target/new.txt", "changed");
        write(root, "build/out.txt", "changed");
        write(root, "out/New.txt", "changed");
        write(root, "output/New.txt", "changed");
        write(root, ".git/HEAD", "ref: changed");
        write(root, "dist/Расширение.cfe", "new-cfe-bytes");
        write(root, "dist/Другое.cfe", "new-cfe-bytes-2");
        write(root, "docs/статья.md", "документация не является исходником");

        assertEquals("служебные/сборочные файлы и .cfe не входят в отпечаток", before, fingerprint.compute(root));
    }

    @Test
    public void sourceChangeChangesFingerprint() throws Exception {
        Path root = projectWithSources();
        String before = fingerprint.compute(root);
        write(root, "src/CommonModules/МойМодуль/Module.bsl", "Процедура Тест() Сообщить(1); КонецПроцедуры");
        String after = fingerprint.compute(root);
        assertNotEquals(before, after);
        assertEquals(64, before.length());
        assertTrue(before.matches("[0-9a-f]{64}"));
    }

    @Test
    public void metadataChangeChangesFingerprint() throws Exception {
        Path root = projectWithSources();
        String before = fingerprint.compute(root);
        write(root, "src/Configuration/Configuration.mdo", "<configuration><version>1.0.14.0</version></configuration>");
        assertNotEquals(before, fingerprint.compute(root));
    }

    @Test
    public void renameFileChangesFingerprint() throws Exception {
        Path root = projectWithSources();
        String before = fingerprint.compute(root);
        Files.move(root.resolve("src/CommonModules/МойМодуль/Module.bsl"),
                root.resolve("src/CommonModules/МойМодуль/Renamed.bsl"));
        assertNotEquals(before, fingerprint.compute(root));
    }

    @Test
    public void fingerprintIsStableBetweenCallsAndOrderIndependent() throws Exception {
        Path root = projectWithSources();
        String first = fingerprint.compute(root);
        String second = fingerprint.compute(root);
        assertEquals(first, second);

        // Тот же набор файлов в другом проекте, созданном в обратном порядке.
        Path other = tmp.newFolder("extension-copy").toPath();
        List<String> files = Arrays.asList(
                "sub/dir/ignored.cfe",
                "src/Configuration/Configuration.mdo",
                "src/CommonModules/МойМодуль/Renamed.bsl");
        Path original = root;
        Files.move(original.resolve("src/CommonModules/МойМодуль/Module.bsl"),
                original.resolve("src/CommonModules/МойМодуль/Renamed.bsl"));
        String renamed = fingerprint.compute(root);
        for (String relative : files) {
            write(other, relative, new String(Files.readAllBytes(root.resolve(relative)), StandardCharsets.UTF_8));
        }
        assertEquals("одинаковые исходники дают одинаковый отпечаток", renamed, fingerprint.compute(other));
    }

    @Test
    public void missingProjectDirectoryGivesFingerprintException() throws Exception {
        try {
            fingerprint.compute(tmp.getRoot().toPath().resolve("does-not-exist"));
            org.junit.Assert.fail();
        } catch (FingerprintException e) {
            assertTrue(e.getMessage().contains("отпечаток"));
        }
    }

    @Test
    public void sourceTreeRules() {
        assertTrue(SourceTree.isExcluded(Path.of(".project")));
        assertTrue(SourceTree.isExcluded(Path.of(".classpath")));
        assertTrue(SourceTree.isExcluded(Path.of(".settings", "x.prefs")));
        assertTrue(SourceTree.isExcluded(Path.of("bin", "x.class")));
        assertTrue(SourceTree.isExcluded(Path.of("target", "classes")));
        assertTrue(SourceTree.isExcluded(Path.of("build", "output.txt")));
        assertTrue(SourceTree.isExcluded(Path.of("out", "x")));
        assertTrue(SourceTree.isExcluded(Path.of("output", "x")));
        assertTrue(SourceTree.isExcluded(Path.of("dist", "x.CFE")));
        assertTrue(SourceTree.isExcluded(Path.of(".git", "config")));
        assertFalse(SourceTree.isExcluded(Path.of("src", "x.bsl")));
        assertFalse(SourceTree.isExcluded(Path.of("DT-INF", "MANIFEST.MF")));
        assertTrue(SourceTree.isExcluded(Path.of("docs", "readme.md")));
        // Файл с именем .project во вложенной папке — обычный исходник, не исключается.
        assertFalse(SourceTree.isExcluded(Path.of("src", ".project")));
    }

    @Test
    public void newestModifiedIgnoresExcludedFiles() throws Exception {
        Path root = projectWithSources();
        long oldTime = 1_500_000_000_000L;
        for (Path file : (Iterable<Path>) Files.walk(root).filter(Files::isRegularFile)::iterator) {
            Files.setLastModifiedTime(file, FileTime.fromMillis(oldTime));
        }
        write(root, ".settings/new.prefs", "x");
        write(root, "target/new.txt", "x");
        write(root, "dist/new.cfe", "x");
        Files.setLastModifiedTime(root.resolve(".settings/new.prefs"), FileTime.fromMillis(oldTime + 10_000));
        Files.setLastModifiedTime(root.resolve("target/new.txt"), FileTime.fromMillis(oldTime + 20_000));
        Files.setLastModifiedTime(root.resolve("dist/new.cfe"), FileTime.fromMillis(oldTime + 30_000));
        assertEquals(oldTime, SourceTree.newestModifiedEpochMillis(root));

        Path source = root.resolve("src/CommonModules/МойМодуль/Module.bsl");
        Files.setLastModifiedTime(source, FileTime.fromMillis(oldTime + 40_000));
        assertEquals(oldTime + 40_000, SourceTree.newestModifiedEpochMillis(root));
    }
}
