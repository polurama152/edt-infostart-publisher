package ru.rsv.edt.infostart.publisher.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Состав исходников/метаданных проекта расширения для отпечатка и оценки свежести .cfe.
 *
 * <p>Исключаются: {@code .project}, {@code .classpath}, каталог {@code .settings},
 * каталоги сборки/вывода ({@code bin}, {@code target}, {@code build}, {@code out}, {@code output},
 * {@code .gradle}, {@code .metadata}), VCS-каталоги ({@code .git}, {@code .svn}, {@code .hg}, {@code .idea})
 * , каталог документации {@code docs} и любые файлы {@code *.cfe}. Документация не является
 * исходниками/метаданными расширения и не должна закрывать тестовый гейт. Символические ссылки
 * пропускаются.</p>
 */
public final class SourceTree {

    private static final Set<String> EXCLUDED_DIRECTORIES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            ".settings", ".git", ".svn", ".hg", ".idea", "bin", "target", "build", "out", "output", ".metadata", ".gradle", "docs")));

    private static final Set<String> EXCLUDED_ROOT_FILES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            ".project", ".classpath")));

    private SourceTree() {
    }

    /** Все учитываемые файлы проекта, отсортированные по переносимому относительному пути. */
    public static List<Path> sourceFiles(Path projectRoot) throws IOException {
        if (projectRoot == null || !Files.isDirectory(projectRoot)) {
            throw new IOException("Каталог проекта недоступен.");
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(projectRoot)) {
            walk.forEach(path -> {
                if (path.equals(projectRoot)) {
                    return;
                }
                Path relative = projectRoot.relativize(path);
                if (isExcluded(relative)) {
                    return;
                }
                if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    files.add(path);
                }
            });
        }
        files.sort((left, right) -> portablePath(projectRoot.relativize(left))
                .compareTo(portablePath(projectRoot.relativize(right))));
        return files;
    }

    /** Проверка относительного пути на исключение (правила не зависят от ОС). */
    public static boolean isExcluded(Path relative) {
        int count = relative.getNameCount();
        if (count == 0) {
            return true;
        }
        for (int i = 0; i < count; i++) {
            String segment = relative.getName(i).toString();
            boolean last = i == count - 1;
            if (!last) {
                if (EXCLUDED_DIRECTORIES.contains(segment)) {
                    return true;
                }
            } else {
                if (count == 1 && EXCLUDED_ROOT_FILES.contains(segment)) {
                    return true;
                }
                if (segment.toLowerCase(Locale.ROOT).endsWith(".cfe")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Относительный путь с разделителями '/'. */
    public static String portablePath(Path relative) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < relative.getNameCount(); i++) {
            if (i > 0) {
                result.append('/');
            }
            result.append(relative.getName(i).toString());
        }
        return result.toString();
    }

    /** Максимальное время изменения учитываемых файлов (0, если файлов нет). */
    public static long newestModifiedEpochMillis(Path projectRoot) throws IOException {
        long newest = 0L;
        for (Path file : sourceFiles(projectRoot)) {
            newest = Math.max(newest, Files.getLastModifiedTime(file).toMillis());
        }
        return newest;
    }
}
