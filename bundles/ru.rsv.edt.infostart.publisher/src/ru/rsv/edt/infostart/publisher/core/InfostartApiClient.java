package ru.rsv.edt.infostart.publisher.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * API-клиент Инфостарта: один HTTPS POST (multipart: часть {@code file} + поле {@code v}).
 *
 * <p>Требования: таймаут 120 с, без автоматического повтора, проверка JSON-поля {@code SUCCESS}.
 * API-ссылка (в ней секретный идентификатор) никогда не пишется в журнал и не попадает в текст
 * результата/ошибки: все сообщения проходят через {@link SecretRedactor}.</p>
 */
public final class InfostartApiClient implements PublicationGateway {

    public static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(120);
    public static final String FILE_PART_NAME = "file";
    public static final String VERSION_FIELD_NAME = "v";

    private static final String BOUNDARY_PREFIX = "----InfostartPublisher";
    private static final int MAX_SERVER_MESSAGE_LENGTH = 400;

    private final HttpClient httpClient;
    private final Duration requestTimeout;
    private final boolean allowInsecureHttpForTests;

    public InfostartApiClient() {
        this(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build(), REQUEST_TIMEOUT, false);
    }

    /** Конструктор для unit-тестов (локальный HTTP-сервер без TLS). */
    InfostartApiClient(HttpClient httpClient, Duration requestTimeout, boolean allowInsecureHttpForTests) {
        this.httpClient = httpClient;
        this.requestTimeout = requestTimeout;
        this.allowInsecureHttpForTests = allowInsecureHttpForTests;
    }

    /**
     * Единственная попытка отправки. Никаких повторов при ошибке/таймауте.
     */
    @Override
    public PublishResult publish(ApiUrl apiUrl, String version, Path cfeFile) {
        if (apiUrl == null) {
            return PublishResult.failure(0, "API-ссылка цели публикации не задана.");
        }
        URI uri = apiUrl.toUri();
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.ROOT);
        if (!"https".equals(scheme) && !allowInsecureHttpForTests) {
            return PublishResult.failure(0, "API-ссылка должна использовать HTTPS.");
        }
        if (version == null || version.trim().isEmpty()) {
            return PublishResult.failure(0, "Версия расширения не задана.");
        }
        if (cfeFile == null || !Files.isRegularFile(cfeFile)) {
            return PublishResult.failure(0, "Файл .cfe не найден.");
        }
        byte[] content;
        try {
            content = Files.readAllBytes(cfeFile);
        } catch (IOException e) {
            return PublishResult.failure(0, "Не удалось прочитать файл .cfe: " + e.getMessage());
        }
        if (content.length == 0) {
            return PublishResult.failure(0, "Файл .cfe пуст.");
        }

        String boundary = BOUNDARY_PREFIX + UUID.randomUUID().toString().replace("-", "");
        byte[] body = buildMultipart(boundary, cfeFile.getFileName().toString(), content, version.trim());
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(uri)
                    .timeout(requestTimeout)
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
        } catch (RuntimeException e) {
            return failure(0, "Не удалось сформировать запрос к API Инфостарта: " + safeDetail(e, apiUrl));
        }

        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            return parseResponse(response.statusCode(), response.body(), apiUrl);
        } catch (HttpTimeoutException e) {
            return failure(0, "Превышен таймаут запроса к API Инфостарта (" + requestTimeout.toSeconds()
                    + " с). Публикация не подтверждена; повторите вручную после проверки публикации.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failure(0, "Запрос к API Инфостарта был прерван. Публикация не подтверждена.");
        } catch (IOException e) {
            return failure(0, "Сетевая ошибка при обращении к API Инфостарта: " + safeDetail(e, apiUrl));
        } catch (RuntimeException e) {
            return failure(0, "Ошибка при обращении к API Инфостарта: " + safeDetail(e, apiUrl));
        }
    }

    private PublishResult parseResponse(int status, byte[] responseBody, ApiUrl apiUrl) {
        String body = responseBody == null ? "" : new String(responseBody, StandardCharsets.UTF_8);
        if (body.startsWith("\uFEFF")) {
            body = body.substring(1);
        }
        String secret = apiUrl.toUri().toString();
        JsonElement parsed = null;
        boolean parsedAsJson = false;
        try {
            parsed = JsonParser.parseString(body);
            parsedAsJson = parsed != null;
        } catch (RuntimeException e) {
            parsedAsJson = false;
        }

        if (status < 200 || status >= 300) {
            String detail = extractServerMessage(parsed);
            StringBuilder message = new StringBuilder("API Инфостарта вернул HTTP ").append(status).append('.');
            if (detail != null) {
                message.append(' ').append(detail);
            }
            return PublishResult.failure(status, SecretRedactor.redact(message.toString(), secret));
        }
        if (!parsedAsJson) {
            return PublishResult.failure(status, "Ответ API Инфостарта не является корректным JSON.");
        }
        if (!parsed.isJsonObject()) {
            return PublishResult.failure(status, "Ответ API Инфостарта не является JSON-объектом.");
        }
        JsonObject object = parsed.getAsJsonObject();
        JsonElement success = object.get("SUCCESS");
        if (success != null && success.isJsonPrimitive()) {
            JsonPrimitive primitive = success.getAsJsonPrimitive();
            if (primitive.isBoolean() && primitive.getAsBoolean()) {
                return PublishResult.success(status, "API Инфостарта подтвердил публикацию (SUCCESS=true).");
            }
        }
        String detail = extractServerMessage(parsed);
        StringBuilder message = new StringBuilder("API Инфостарта сообщил об ошибке публикации (SUCCESS не равен true).");
        if (detail != null) {
            message.append(' ').append(detail);
        }
        return PublishResult.failure(status, SecretRedactor.redact(message.toString(), secret));
    }

    private static PublishResult failure(int status, String message) {
        return PublishResult.failure(status, message);
    }

    private static String safeDetail(Throwable error, ApiUrl apiUrl) {
        String detail = error.getClass().getSimpleName();
        String message = error.getMessage();
        if (message != null && !message.trim().isEmpty()) {
            detail = detail + ": " + message;
        }
        return SecretRedactor.redact(detail, apiUrl.toUri().toString());
    }

    private static String extractServerMessage(JsonElement parsed) {
        if (parsed == null || !parsed.isJsonObject()) {
            return null;
        }
        JsonObject object = parsed.getAsJsonObject();
        for (String key : new String[] {"ERROR", "MESSAGE", "ERROR_MESSAGE", "DESCRIPTION", "error", "message"}) {
            JsonElement element = object.get(key);
            if (element != null && element.isJsonPrimitive()) {
                JsonPrimitive primitive = element.getAsJsonPrimitive();
                if (primitive.isString()) {
                    String value = primitive.getAsString().trim();
                    if (!value.isEmpty()) {
                        return value.length() > MAX_SERVER_MESSAGE_LENGTH
                                ? value.substring(0, MAX_SERVER_MESSAGE_LENGTH) + "…"
                                : value;
                    }
                }
            }
        }
        return null;
    }

    /** multipart/form-data: file (filename + content) и v (версия). */
    static byte[] buildMultipart(String boundary, String fileName, byte[] content, String version) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(content.length + 512);
        writeAscii(out, "--" + boundary + "\r\n");
        writeAscii(out, "Content-Disposition: form-data; name=\"" + FILE_PART_NAME + "\"; " + dispositionFileName(fileName) + "\r\n");
        writeAscii(out, "Content-Type: application/octet-stream\r\n\r\n");
        out.write(content, 0, content.length);
        writeAscii(out, "\r\n--" + boundary + "\r\n");
        writeAscii(out, "Content-Disposition: form-data; name=\"" + VERSION_FIELD_NAME + "\"\r\n\r\n");
        byte[] versionBytes = version.getBytes(StandardCharsets.UTF_8);
        out.write(versionBytes, 0, versionBytes.length);
        writeAscii(out, "\r\n--" + boundary + "--\r\n");
        return out.toByteArray();
    }

    private static String dispositionFileName(String fileName) {
        String safe = fileName == null ? "file.cfe" : fileName;
        StringBuilder plain = new StringBuilder();
        for (int i = 0; i < safe.length(); i++) {
            char c = safe.charAt(i);
            if (c == '"' || c == '\\' || c == '\r' || c == '\n' || c < 0x20) {
                plain.append('_');
            } else if (c < 0x80) {
                plain.append(c);
            }
        }
        boolean asciiOnly = true;
        for (int i = 0; i < safe.length(); i++) {
            if (safe.charAt(i) >= 0x80) {
                asciiOnly = false;
                break;
            }
        }
        if (asciiOnly) {
            return "filename=\"" + plain + "\"";
        }
        String fallback = plain.toString().replaceAll("[^A-Za-z0-9._-]", "_");
        if (fallback.isEmpty() || ".".equals(fallback) || "..".equals(fallback)) {
            fallback = "file.cfe";
        }
        String encoded = java.net.URLEncoder.encode(safe, StandardCharsets.UTF_8).replace("+", "%20");
        return "filename=\"" + fallback + "\"; filename*=UTF-8''" + encoded;
    }

    private static void writeAscii(ByteArrayOutputStream out, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        out.write(bytes, 0, bytes.length);
    }
}
