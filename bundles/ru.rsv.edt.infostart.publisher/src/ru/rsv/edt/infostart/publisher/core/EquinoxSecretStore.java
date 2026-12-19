package ru.rsv.edt.infostart.publisher.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.eclipse.equinox.security.storage.ISecurePreferences;
import org.eclipse.equinox.security.storage.SecurePreferencesFactory;
import org.eclipse.equinox.security.storage.StorageException;

/**
 * Хранение API-ссылок в Eclipse Secure Storage (Equinox Security).
 *
 * <p>В окружении EDT 2026.1.3 используется актуальный API
 * {@link SecurePreferencesFactory#getDefault()} / {@link ISecurePreferences}
 * (устаревший SecureStorage удалён из Equinox Security 1.4.x).
 * Значение шифруется, ключ узла состоит только из имён проекта и цели.</p>
 */
public final class EquinoxSecretStore implements SecretStore {

    private static final String ROOT_NODE = "ru.rsv.edt.infostart.publisher";
    private static final String TARGETS_NODE = "target-api";

    @Override
    public String get(String projectName, String targetName) {
        try {
            return node().get(key(projectName, targetName), null);
        } catch (StorageException e) {
            throw failure("Не удалось прочитать API-ссылку из защищённого хранилища Eclipse", e);
        } catch (RuntimeException e) {
            throw new SecretStorageException("Защищённое хранилище Eclipse недоступно.");
        }
    }

    @Override
    public void put(String projectName, String targetName, String apiUrl) {
        try {
            node().put(key(projectName, targetName), apiUrl, true);
            node().flush();
        } catch (StorageException e) {
            throw failure("Не удалось сохранить API-ссылку в защищённом хранилище Eclipse", e);
        } catch (IOException e) {
            throw new SecretStorageException("Не удалось сохранить API-ссылку в защищённом хранилище Eclipse.");
        } catch (RuntimeException e) {
            throw new SecretStorageException("Защищённое хранилище Eclipse недоступно.");
        }
    }

    @Override
    public void remove(String projectName, String targetName) {
        try {
            node().remove(key(projectName, targetName));
            node().flush();
        } catch (IOException e) {
            throw new SecretStorageException("Не удалось удалить API-ссылку из защищённого хранилища Eclipse.");
        } catch (RuntimeException e) {
            throw new SecretStorageException("Защищённое хранилище Eclipse недоступно.");
        }
    }

    private static ISecurePreferences node() {
        ISecurePreferences root = SecurePreferencesFactory.getDefault();
        if (root == null) {
            throw new SecretStorageException("Защищённое хранилище Eclipse недоступно.");
        }
        return root.node(ROOT_NODE).node(TARGETS_NODE);
    }

    private static SecretStorageException failure(String prefix, StorageException e) {
        return new SecretStorageException(prefix + " (код " + e.getErrorCode() + ").");
    }

    private static String key(String projectName, String targetName) {
        return encode(projectName) + "." + encode(targetName);
    }

    private static String encode(String value) {
        String safe = value == null ? "" : value;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(safe.getBytes(StandardCharsets.UTF_8));
    }
}
