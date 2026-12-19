package ru.rsv.edt.infostart.publisher.core;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;

/**
 * Проверенная API-ссылка Инфостарта. Принимается только абсолютный HTTPS-URI с хостом.
 *
 * <p>Значение намеренно не раскрывается в {@link #toString()} и в сообщениях об ошибках:
 * в ссылке содержится секретный идентификатор публикации. Для интерфейса доступно
 * маскированное представление {@link #masked()}.</p>
 */
public final class ApiUrl {

    private final URI uri;

    private ApiUrl(URI uri) {
        this.uri = uri;
    }

    public static ApiUrl parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new InvalidApiUrlException("API-ссылка не задана.");
        }
        URI uri;
        try {
            uri = new URI(raw.trim());
        } catch (URISyntaxException e) {
            throw new InvalidApiUrlException("API-ссылка имеет недопустимый формат. Укажите полную HTTPS-ссылку.");
        }
        if (!uri.isAbsolute() || uri.getScheme() == null) {
            throw new InvalidApiUrlException("API-ссылка должна быть абсолютной HTTPS-ссылкой.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new InvalidApiUrlException("API-ссылка должна использовать HTTPS (схема https).");
        }
        if (uri.getHost() == null || uri.getHost().trim().isEmpty()) {
            throw new InvalidApiUrlException("В API-ссылке отсутствует хост.");
        }
        return new ApiUrl(uri);
    }

    /**
     * Только для unit-тестов HTTP-клиента против локального HTTP-сервера.
     * В рабочем коде ссылки проходят только через {@link #parse(String)} (HTTPS).
     */
    static ApiUrl insecureForTests(String raw) {
        try {
            return new ApiUrl(new URI(raw));
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Некорректный тестовый URL", e);
        }
    }

    /** Исходный URI для HTTP-клиента. Не выводить в интерфейс и журналы. */
    public URI toUri() {
        return uri;
    }

    /** Безопасное для интерфейса представление: только схема и хост. */
    public String masked() {
        return "https://" + uri.getHost() + "/…";
    }

    @Override
    public String toString() {
        return masked();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ApiUrl)) {
            return false;
        }
        return uri.equals(((ApiUrl) other).uri);
    }

    @Override
    public int hashCode() {
        return Objects.hash(uri);
    }
}
