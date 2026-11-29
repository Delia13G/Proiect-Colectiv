package com.proiect.testsupport;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;

/**
 * Generates an ephemeral RSA-2048 keypair in a temporary directory for %test runs so that
 * no private keys ever need to be committed to Git, while keeping ./mvnw test self-contained in CI.
 */
public class JwtTestKeyResource implements QuarkusTestResourceLifecycleManager {

    private Path tempDir;

    @Override
    public Map<String, String> start() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keyPair = generator.generateKeyPair();

            tempDir = Files.createTempDirectory("cliq-jwt-test-");
            Path privateKeyPath = tempDir.resolve("privateKey.pkcs8.pem");
            Path publicKeyPath = tempDir.resolve("publicKey.pem");

            Files.writeString(privateKeyPath, toPem("PRIVATE KEY", keyPair.getPrivate().getEncoded()), StandardCharsets.UTF_8);
            Files.writeString(publicKeyPath, toPem("PUBLIC KEY", keyPair.getPublic().getEncoded()), StandardCharsets.UTF_8);

            return Map.of(
                "smallrye.jwt.sign.key.location", "file:" + privateKeyPath.toAbsolutePath(),
                "mp.jwt.verify.publickey.location", "file:" + publicKeyPath.toAbsolutePath()
            );
        } catch (NoSuchAlgorithmException | IOException e) {
            throw new IllegalStateException("Failed to generate ephemeral JWT test keypair", e);
        }
    }

    @Override
    public void stop() {
        if (tempDir != null) {
            try (var stream = Files.walk(tempDir)) {
                stream.sorted((a, b) -> b.compareTo(a)).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                    }
                });
            } catch (IOException ignored) {
            }
        }
    }

    private static String toPem(String type, byte[] encoded) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8)).encodeToString(encoded);
        return "-----BEGIN " + type + "-----\n" + base64 + "\n-----END " + type + "-----\n";
    }
}
