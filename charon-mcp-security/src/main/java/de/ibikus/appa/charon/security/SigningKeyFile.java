package de.ibikus.appa.charon.security;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.text.ParseException;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;

/**
 * The key that signs the tokens, kept as a JWK in a file so that tokens survive a restart. Whoever can read the
 * file can issue tokens: only its owner may do so. To replace the key, delete the file and restart.
 */
final class SigningKeyFile {

	private static final Logger log = LoggerFactory.getLogger(SigningKeyFile.class);

	private SigningKeyFile() {
	}

	/** @throws IllegalStateException if the file exists but holds no private RSA key; it is never overwritten */
	static RSAKey loadOrCreate(Path file) {
		try {
			if (Files.notExists(file)) {
				create(file);
			}
			if (JWK.parse(Files.readString(file)) instanceof RSAKey key && key.isPrivate()) {
				return key;
			}
			throw new IllegalStateException("No private RSA key in " + file);
		} catch (ParseException e) {
			// The message of the parser could quote the content
			throw new IllegalStateException("Not a JWK: " + file);
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read or create the signing key " + file, e);
		}
	}

	/** Writes to a temporary file first: another instance must never see half a key. */
	private static void create(Path file) throws IOException {
		Path directory = file.toAbsolutePath().getParent();
		Files.createDirectories(directory);
		Path temporary = Files.createTempFile(directory, "jwt-", ".tmp", ownerOnly(directory));
		try {
			Files.writeString(temporary, generate().toJSONString());
			// A hard link fails if the file exists, unlike an atomic move
			Files.createLink(file, temporary);
			log.info("Created a new signing key: {}", file);
		} catch (FileAlreadyExistsException e) {
			log.debug("Another instance has created the signing key");
		} catch (UnsupportedOperationException e) {
			Files.move(temporary, file);
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	private static FileAttribute<?>[] ownerOnly(Path directory) {
		boolean posix = directory.getFileSystem().supportedFileAttributeViews().contains("posix");
		return posix
				? new FileAttribute<?>[] { PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")) }
				: new FileAttribute<?>[0];
	}

	private static RSAKey generate() {
		try {
			return new RSAKeyGenerator(2048).keyUse(KeyUse.SIGNATURE).keyID(UUID.randomUUID().toString()).generate();
		} catch (JOSEException e) {
			throw new IllegalStateException("Cannot generate an RSA key", e);
		}
	}
}
