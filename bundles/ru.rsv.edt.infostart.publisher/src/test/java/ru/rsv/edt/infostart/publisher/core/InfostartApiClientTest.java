package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

/**
 * Unit-тесты API-клиента против локального HTTP-сервера JDK.
 * HTTPS-политика проверяется отдельно (production-конструктор не принимает http).
 */
public class InfostartApiClientTest {

    private static final String SECRET_TAIL = "/api/SECRET-TOKEN-123?token=TOP-SECRET-456";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private HttpServer server;
    private int port;
    private final AtomicInteger requestCount = new AtomicInteger();
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> contentType = new AtomicReference<>();
    private final AtomicReference<byte[]> requestBody = new AtomicReference<>(new byte[0]);
    private volatile HttpHandler handler;

    private Path cfe;

    @Before
    public void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/", exchange -> {
            requestCount.incrementAndGet();
            method.set(exchange.getRequestMethod());
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            requestBody.set(exchange.getRequestBody().readAllBytes());
            HttpHandler current = handler;
            if (current != null) {
                current.handle(exchange);
            } else {
                respond(exchange, 500, "{\"SUCCESS\":false}");
            }
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        cfe = tmp.newFile("my-extension.cfe").toPath();
        Files.write(cfe, "CFE-BINARY-CONTENT-123".getBytes(StandardCharsets.UTF_8));
    }

    @After
    public void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private ApiUrl localUrl() {
        return ApiUrl.insecureForTests("http://127.0.0.1:" + port + SECRET_TAIL);
    }

    private InfostartApiClient client(long timeoutSeconds) {
        return new InfostartApiClient(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build(),
                Duration.ofSeconds(timeoutSeconds), true);
    }

    @Test
    public void postsMultipartWithFilePartAndVersionField() throws Exception {
        handler = exchange -> respond(exchange, 200, "{\"SUCCESS\":true}");

        PublishResult result = client(10).publish(localUrl(), "1.0.13.0", cfe);

        assertTrue(result.getMessage(), result.isSuccess());
        assertEquals(200, result.getHttpStatus());
        assertEquals("POST", method.get());
        assertEquals(1, requestCount.get());
        String type = contentType.get();
        assertNotNull(type);
        assertTrue(type.startsWith("multipart/form-data; boundary="));
        String boundary = type.substring(type.indexOf("boundary=") + "boundary=".length());
        String body = new String(requestBody.get(), StandardCharsets.UTF_8);
        assertTrue(body.startsWith("--" + boundary + "\r\n"));
        assertTrue(body.endsWith("\r\n--" + boundary + "--\r\n"));
        assertTrue(body.contains("Content-Disposition: form-data; name=\"file\"; filename=\"my-extension.cfe\""));
        assertTrue(body.contains("CFE-BINARY-CONTENT-123"));
        assertTrue(body.contains("Content-Disposition: form-data; name=\"v\"\r\n\r\n1.0.13.0\r\n"));
        assertTrue("содержимое файла должно быть в теле как есть",
                new String(requestBody.get(), StandardCharsets.ISO_8859_1).contains("CFE-BINARY-CONTENT-123"));
    }

    @Test
    public void nonAsciiFileNameIsEncodedInContentDisposition() throws Exception {
        handler = exchange -> respond(exchange, 200, "{\"SUCCESS\":true}");
        Path file = tmp.newFile("Расширение.cfe").toPath();
        Files.write(file, new byte[] {1, 2, 3});

        PublishResult result = client(10).publish(localUrl(), "1.0.0.0", file);
        assertTrue(result.isSuccess());
        String body = new String(requestBody.get(), StandardCharsets.UTF_8);
        assertTrue(body.contains("name=\"file\""));
        assertTrue(body.contains("filename*=UTF-8''"));
        assertTrue(body.contains("%D0%A0%D0%B0%D1%81%D1%88%D0%B8%D1%80%D0%B5%D0%BD%D0%B8%D0%B5.cfe"));
    }

    @Test
    public void falseSuccessIsFailureAndNoRetry() throws Exception {
        handler = exchange -> respond(exchange, 200, "{\"SUCCESS\":false,\"ERROR\":\"Файл не принят\"}");

        PublishResult result = client(10).publish(localUrl(), "1.0.13.0", cfe);

        assertFalse(result.isSuccess());
        assertEquals(200, result.getHttpStatus());
        assertTrue(result.getMessage().contains("SUCCESS"));
        assertTrue(result.getMessage().contains("Файл не принят"));
        assertEquals("автоматического повтора быть не должно", 1, requestCount.get());
    }

    @Test
    public void onlyBooleanTrueSuccessCounts() throws Exception {
        for (String body : new String[] {"{\"SUCCESS\":\"true\"}", "{\"SUCCESS\":1}", "{\"success\":true}",
                "{\"SUCCESS\":null}", "{}"}) {
            requestCount.set(0);
            handler = exchange -> respond(exchange, 200, body);
            PublishResult result = client(10).publish(localUrl(), "1.0.13.0", cfe);
            assertFalse("должно быть ошибкой: " + body, result.isSuccess());
            assertEquals(1, requestCount.get());
        }
    }

    @Test
    public void httpErrorIsFailureEvenIfBodyHasTrueSuccess() throws Exception {
        handler = exchange -> respond(exchange, 500, "{\"SUCCESS\":true}");

        PublishResult result = client(10).publish(localUrl(), "1.0.13.0", cfe);

        assertFalse(result.isSuccess());
        assertEquals(500, result.getHttpStatus());
        assertTrue(result.getMessage().contains("HTTP 500"));
        assertEquals(1, requestCount.get());
    }

    @Test
    public void nonJsonResponseIsFailure() throws Exception {
        handler = exchange -> respond(exchange, 200, "<html>not json</html>");
        PublishResult result = client(10).publish(localUrl(), "1.0.13.0", cfe);
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().contains("JSON"));
    }

    @Test
    public void jsonArrayOrEmptyIsFailure() throws Exception {
        for (String body : new String[] {"[]", "", "   ", "null", "\"SUCCESS\""}) {
            handler = exchange -> respond(exchange, 200, body);
            PublishResult result = client(10).publish(localUrl(), "1.0.13.0", cfe);
            assertFalse("должно быть ошибкой: " + body, result.isSuccess());
            assertTrue(result.getMessage().contains("JSON"));
        }
    }

    @Test
    public void serverMessageEchoingSecretIsRedacted() throws Exception {
        String echoed = "Неверная ссылка http://127.0.0.1:" + port + SECRET_TAIL
                + ", токен TOP-SECRET-456 и SECRET-TOKEN-123 отклонены";
        handler = exchange -> respond(exchange, 500,
                "{\"SUCCESS\":false,\"ERROR\":\"" + echoed.replace("\"", "\\\"") + "\"}");

        PublishResult result = client(10).publish(localUrl(), "1.0.13.0", cfe);

        assertFalse(result.isSuccess());
        assertFalse(result.getMessage(), result.getMessage().contains("SECRET-TOKEN-123"));
        assertFalse(result.getMessage(), result.getMessage().contains("TOP-SECRET-456"));
        assertFalse(result.getMessage(), result.getMessage().contains(SECRET_TAIL));
        assertTrue(result.getMessage().contains("HTTP 500"));
    }

    @Test
    public void networkErrorIsFailureWithoutSecretAndSingleAttempt() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        ApiUrl deadUrl = ApiUrl.insecureForTests("http://127.0.0.1:" + closedPort + SECRET_TAIL);
        InfostartApiClient networking = new InfostartApiClient(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build(),
                Duration.ofSeconds(2), true);

        PublishResult result = networking.publish(deadUrl, "1.0.13.0", cfe);

        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().toLowerCase().contains("сетев"));
        assertFalse(result.getMessage().contains("SECRET-TOKEN-123"));
        assertFalse(result.getMessage().contains("TOP-SECRET-456"));
    }

    @Test
    public void requestTimeoutParameterIsRespectedWithoutRetry() throws Exception {
        handler = exchange -> {
            try {
                Thread.sleep(1200);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            try {
                respond(exchange, 200, "{\"SUCCESS\":true}");
            } catch (IOException ignored) {
                // соединение закрыто клиентом
            }
        };
        InfostartApiClient shortTimeout = new InfostartApiClient(
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build(), Duration.ofMillis(250), true);

        PublishResult result = shortTimeout.publish(localUrl(), "1.0.13.0", cfe);

        assertFalse(result.isSuccess());
        assertTrue(result.getMessage(), result.getMessage().contains("Превышен таймаут"));
        assertEquals("повторной отправки быть не должно", 1, requestCount.get());
    }

    @Test
    public void productionClientRejectsPlainHttpWithoutSending() throws Exception {
        handler = exchange -> respond(exchange, 200, "{\"SUCCESS\":true}");
        InfostartApiClient production = new InfostartApiClient();

        PublishResult result = production.publish(localUrl(), "1.0.13.0", cfe);

        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().contains("HTTPS"));
        assertEquals(0, requestCount.get());
    }

    @Test
    public void invalidInputsDoNotSendRequest() throws Exception {
        handler = exchange -> respond(exchange, 200, "{\"SUCCESS\":true}");
        InfostartApiClient client = client(5);
        assertFalse(client.publish(null, "1.0.13.0", cfe).isSuccess());
        assertFalse(client.publish(localUrl(), " ", cfe).isSuccess());
        assertFalse(client.publish(localUrl(), "1.0.13.0", tmp.getRoot().toPath().resolve("нет.cfe")).isSuccess());
        Path empty = tmp.newFile("empty.cfe").toPath();
        assertFalse(client.publish(localUrl(), "1.0.13.0", empty).isSuccess());
        assertEquals(0, requestCount.get());
    }

    @Test
    public void defaultTimeoutIs120Seconds() {
        assertEquals(Duration.ofSeconds(120), InfostartApiClient.REQUEST_TIMEOUT);
    }

    @Test
    public void multipartEscapesQuotesInFileName() {
        byte[] body = InfostartApiClient.buildMultipart("BOUND", "a\"b\r\nc.cfe", new byte[] {1},
                "1.0.0.0");
        String text = new String(body, StandardCharsets.UTF_8);
        assertFalse("CRLF из имени файла не должен ломать заголовок", text.contains("a\"b\r\nc.cfe"));
        assertTrue(text.contains("name=\"file\""));
        assertTrue(text.contains("name=\"v\""));
        assertTrue(text.contains("1.0.0.0"));
    }
}
