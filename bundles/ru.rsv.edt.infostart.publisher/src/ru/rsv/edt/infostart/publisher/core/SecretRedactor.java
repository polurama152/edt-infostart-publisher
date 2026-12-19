package ru.rsv.edt.infostart.publisher.core;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Удаление секретной API-ссылки (и её заметных частей) из текста сообщений и логов.
 * Применяется ко всем сообщениям об ошибках сети/API до показа пользователю.
 */
public final class SecretRedactor {

    public static final String MASK = "‹ссылка скрыта›";

    private static final Pattern URL_PATTERN = Pattern.compile("(?i)https?://[^\\s\"'<>\\\\]+");
    private static final int MIN_PART_LENGTH = 4;
    private static final int MAX_MESSAGE_LENGTH = 800;

    private SecretRedactor() {
    }

    /** Убирает любые URL из текста. */
    public static String redact(String text) {
        if (text == null) {
            return null;
        }
        return URL_PATTERN.matcher(text).replaceAll(MASK);
    }

    /**
     * Убирает конкретную секретную ссылку, её query-значения и последний сегмент пути,
     * а также любые URL в оставшемся тексте. Результат ограничивается по длине.
     */
    public static String redact(String text, String secretUrl) {
        if (text == null) {
            return null;
        }
        String result = text;
        if (secretUrl != null && !secretUrl.isEmpty()) {
            result = result.replace(secretUrl, MASK);
            URI uri = tryParse(secretUrl);
            if (uri != null) {
                String rawPath = uri.getRawPath();
                if (rawPath != null) {
                    String[] segments = rawPath.split("/");
                    for (String segment : segments) {
                        result = replacePart(result, segment);
                    }
                }
                String rawQuery = uri.getRawQuery();
                if (rawQuery != null) {
                    for (String pair : rawQuery.split("&")) {
                        int eq = pair.indexOf('=');
                        String value = eq >= 0 ? pair.substring(eq + 1) : pair;
                        result = replacePart(result, value);
                        result = replacePart(result, decode(value));
                    }
                }
                String authority = uri.getRawAuthority();
                if (authority != null && authority.contains("@")) {
                    String userInfo = authority.substring(0, authority.indexOf('@'));
                    result = replacePart(result, userInfo);
                }
            }
        }
        result = redact(result);
        if (result.length() > MAX_MESSAGE_LENGTH) {
            result = result.substring(0, MAX_MESSAGE_LENGTH) + "…";
        }
        return result;
    }

    private static String replacePart(String text, String part) {
        if (part == null || part.length() < MIN_PART_LENGTH) {
            return text;
        }
        return text.replace(part, MASK);
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (RuntimeException | java.io.UnsupportedEncodingException e) {
            return value;
        }
    }

    private static URI tryParse(String value) {
        try {
            return new URI(value);
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
