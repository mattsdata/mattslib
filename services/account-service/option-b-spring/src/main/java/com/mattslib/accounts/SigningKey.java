package com.mattslib.accounts;

import com.nimbusds.jose.jwk.RSAKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;

/**
 * Loads the RSA key that signs tokens, creating it on first start.
 *
 * <p>The key is kept on disk so tokens and app sessions survive a restart. The file is the most
 * sensitive thing this service has: it lives in the data folder, which git ignores.
 */
final class SigningKey {

    private SigningKey() {}

    static RSAKey loadOrCreate(Path dataDir) {
        Path file = dataDir.resolve("signing-key.txt");
        try {
            KeyPair pair;
            if (Files.exists(file)) {
                List<String> lines = Files.readAllLines(file);
                KeyFactory kf = KeyFactory.getInstance("RSA");
                var pub = kf.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(lines.get(1))));
                var priv = kf.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(lines.get(2))));
                pair = new KeyPair(pub, priv);
                return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                        .privateKey((RSAPrivateKey) pair.getPrivate()).keyID(lines.get(0)).build();
            }
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            pair = gen.generateKeyPair();
            String kid = java.util.UUID.randomUUID().toString();
            Files.createDirectories(dataDir);
            Files.write(file, List.of(kid,
                    Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),
                    Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded())));
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey((RSAPrivateKey) pair.getPrivate()).keyID(kid).build();
        } catch (IOException | java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Could not load or create the signing key in " + file, e);
        }
    }
}
