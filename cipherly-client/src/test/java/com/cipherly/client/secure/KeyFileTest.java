package com.cipherly.client.secure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cipherly.client.crypto.CryptoException;
import com.cipherly.client.crypto.DeviceKeys;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class KeyFileTest {

    private static final int FAST_FOR_TESTS = 1_000; // the app uses 600,000

    private final JsonMapper json = JsonMapper.builder().build();

    @TempDir
    Path folder;

    @Test
    void keysSavedWithAPasswordComeBackWithTheSamePassword() {
        Path path = folder.resolve("me.keys");
        DeviceKeys keys = DeviceKeys.generate();
        KeyFile.unlock(path, "correct horse", FAST_FOR_TESTS, json).save(KeyStoreContents.fresh(keys));

        KeyFile reopened = KeyFile.unlock(path, "correct horse", FAST_FOR_TESTS, json);

        assertThat(reopened.contents()).hasValueSatisfying(contents -> assertThat(contents.device()).isEqualTo(keys));
    }

    @Test
    void aNewFileStartsEmpty() {
        assertThat(KeyFile.unlock(folder.resolve("new.keys"), "pw", FAST_FOR_TESTS, json).contents()).isEmpty();
    }

    @Test
    void theWrongPasswordCannotOpenIt() {
        Path path = folder.resolve("me.keys");
        KeyFile.unlock(path, "correct horse", FAST_FOR_TESTS, json).save(KeyStoreContents.fresh(DeviceKeys.generate()));

        assertThatThrownBy(() -> KeyFile.unlock(path, "wrong", FAST_FOR_TESTS, json))
                .isInstanceOf(CryptoException.class)
                .hasMessageContaining("different password");
    }

    @Test
    void thePrivateKeysAreNotReadableInTheFile() throws Exception {
        Path path = folder.resolve("me.keys");
        DeviceKeys keys = DeviceKeys.generate();
        KeyFile.unlock(path, "pw", FAST_FOR_TESTS, json).save(KeyStoreContents.fresh(keys));

        String onDisk = Files.readString(path);

        assertThat(onDisk).doesNotContain(keys.identityPrivateKey()).doesNotContain(keys.signingPrivateKey())
                .doesNotContain("identityPrivateKey");
    }
}
