package ru.rsv.edt.infostart.publisher.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

public class ApiUrlAndRedactorTest {

    private static final String URL = "https://api.example.test/update/SECRET-TOKEN-123?token=TOP-SECRET-456";

    @Test
    public void httpsUrlAcceptedAndMasked() {
        ApiUrl url = ApiUrl.parse(URL);
        assertEquals("https://api.example.test/…", url.masked());
        assertEquals(url.masked(), url.toString());
        assertFalse(url.toString().contains("SECRET"));
        assertFalse(url.toString().contains("TOP-SECRET"));
        assertEquals("https", url.toUri().getScheme());
    }

    @Test
    public void httpUrlRejected() {
        try {
            ApiUrl.parse("http://api.example.test/update/SECRET-TOKEN-123");
            fail("http должен отклоняться");
        } catch (InvalidApiUrlException e) {
            assertTrue(e.getMessage().contains("HTTPS"));
            assertFalse(e.getMessage().contains("SECRET-TOKEN"));
        }
    }

    @Test
    public void invalidAndEmptyUrlsRejectedWithoutEchoingValue() {
        for (String bad : new String[] {null, "", "   ", "not a url", "https://", "/relative/path", "ftp://host/x"}) {
            try {
                ApiUrl.parse(bad);
                fail("должно отклоняться: " + bad);
            } catch (InvalidApiUrlException e) {
                if (bad != null && !bad.trim().isEmpty()) {
                    assertFalse("сообщение не должно содержать исходную ссылку",
                            e.getMessage().contains("SECRET"));
                }
            }
        }
    }

    @Test
    public void redactorRemovesWholeUrlAndItsParts() {
        String message = "Ошибка запроса " + URL + ": неверный токен TOP-SECRET-456 и SECRET-TOKEN-123";
        String redacted = SecretRedactor.redact(message, URL);
        assertFalse(redacted.contains("SECRET-TOKEN-123"));
        assertFalse(redacted.contains("TOP-SECRET-456"));
        assertFalse(redacted.contains("https://api.example.test"));
        assertTrue(redacted.contains("Ошибка запроса"));
    }

    @Test
    public void redactorRemovesArbitraryUrls() {
        String redacted = SecretRedactor.redact("Сбой на https://secret.example/x?token=ABC, повторите позже.");
        assertFalse(redacted.contains("secret.example"));
        assertTrue(redacted.contains("повторите позже"));
    }

    @Test
    public void redactorIsSafeForNullAndTruncatesLongText() {
        assertEquals(null, SecretRedactor.redact(null, URL));
        String longText = "x".repeat(5000);
        assertTrue(SecretRedactor.redact(longText, URL).length() < 1000);
    }
}
