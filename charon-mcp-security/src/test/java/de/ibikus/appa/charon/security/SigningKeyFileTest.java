package de.ibikus.appa.charon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import com.nimbusds.jose.jwk.RSAKey;

class SigningKeyFileTest {

	@TempDir
	private Path directory;

	@Test
	void theKeySurvivesARestart() {
		Path file = directory.resolve("new/keys/jwt.json");

		RSAKey first = SigningKeyFile.loadOrCreate(file);

		assertThat(first.isPrivate()).isTrue();
		assertThat(SigningKeyFile.loadOrCreate(file)).isEqualTo(first);
		assertThat(file.getParent()).isDirectoryContaining(file::equals).isDirectoryNotContaining("glob:**.tmp");
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void onlyTheOwnerCanReadTheKey() throws IOException {
		Path file = directory.resolve("jwt.json");
		SigningKeyFile.loadOrCreate(file);

		assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
	}

	@Test
	void instancesThatStartTogetherUseTheSameKey() throws Exception {
		Path file = directory.resolve("jwt.json");
		Callable<RSAKey> start = () -> SigningKeyFile.loadOrCreate(file);
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			var keys = executor.invokeAll(List.of(start, start, start, start));
			RSAKey stored = SigningKeyFile.loadOrCreate(file);
			for (var key : keys) {
				assertThat(key.get()).isEqualTo(stored);
			}
		}
	}

	@Test
	void aFileWithoutAPrivateKeyIsReportedAndKept() throws Exception {
		Path file = directory.resolve("jwt.json");
		String publicOnly = SigningKeyFile.loadOrCreate(directory.resolve("other.json")).toPublicJWK().toJSONString();
		for (String content : List.of("", "secret nonsense", publicOnly)) {
			Files.writeString(file, content);

			assertThatThrownBy(() -> SigningKeyFile.loadOrCreate(file)).isInstanceOf(IllegalStateException.class)
					.hasMessageContaining(file.toString()).hasMessageNotContaining("nonsense");
			assertThat(file).hasContent(content);
		}
	}
}
