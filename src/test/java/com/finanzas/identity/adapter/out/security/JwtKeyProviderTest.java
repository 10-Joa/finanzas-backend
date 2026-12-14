package com.finanzas.identity.adapter.out.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.Signature;
import org.junit.jupiter.api.Test;

class JwtKeyProviderTest {

    private Path tempDir() throws IOException {
        return Files.createTempDirectory("jwt-keys-");
    }

    @Test
    void en_desarrollo_genera_un_par_rsa_2048_con_formato_pem_y_lo_reutiliza() throws Exception {
        Path dir = tempDir();
        Path priv = dir.resolve("keys/private.pem");
        Path pub = dir.resolve("keys/public.pem");

        JwtKeyProvider first = JwtKeyProvider.load(priv, pub, true);

        assertThat(first.publicKey().getModulus().bitLength()).isEqualTo(2048);
        assertThat(Files.readString(priv)).contains("-----BEGIN PRIVATE KEY-----");
        assertThat(Files.readString(pub)).contains("-----BEGIN PUBLIC KEY-----");
        assertThat(first.keyId().length()).isEqualTo(16);
        // al volver a cargar con las claves existentes se obtiene la misma clave (mismo kid)
        JwtKeyProvider again = JwtKeyProvider.load(priv, pub, false);
        assertThat(again.keyId()).isEqualTo(first.keyId());
    }

    @Test
    void la_clave_privada_firma_y_la_publica_verifica_con_rs256() throws Exception {
        Path dir = tempDir();
        JwtKeyProvider keys = JwtKeyProvider.load(dir.resolve("p.pem"), dir.resolve("q.pem"), true);
        byte[] data = "header.payload".getBytes(StandardCharsets.UTF_8);

        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(keys.privateKey());
        signer.update(data);
        byte[] signature = signer.sign();

        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(keys.publicKey());
        verifier.update(data);
        assertThat(verifier.verify(signature)).isTrue();
        // una firma alterada no verifica
        signature[0] ^= 1;
        verifier.initVerify(keys.publicKey());
        verifier.update(data);
        assertThat(verifier.verify(signature)).isFalse();
    }

    @Test
    void en_produccion_no_genera_claves_y_falla_si_faltan() throws Exception {
        Path dir = tempDir();
        IllegalStateException e = Expect.thrown(IllegalStateException.class,
                () -> JwtKeyProvider.load(dir.resolve("p.pem"), dir.resolve("q.pem"), false));
        assertThat(e.getMessage()).contains("No se encontraron las claves JWT");
    }

    @Test
    void falla_si_solo_existe_una_de_las_dos_claves() throws Exception {
        Path dir = tempDir();
        Path priv = dir.resolve("p.pem");
        Path pub = dir.resolve("q.pem");
        JwtKeyProvider.load(priv, pub, true);
        Files.delete(pub);
        IllegalStateException e = Expect.thrown(IllegalStateException.class, () -> JwtKeyProvider.load(priv, pub, true));
        assertThat(e.getMessage()).contains("Falta una de las dos claves");
    }

    @Test
    void rechaza_un_par_que_no_corresponde() throws Exception {
        Path dir = tempDir();
        Path priv = dir.resolve("p.pem");
        Path pub = dir.resolve("q.pem");
        JwtKeyProvider.load(priv, pub, true);
        // reemplaza la pública por la de otro par
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        byte[] otherPublic = generator.generateKeyPair().getPublic().getEncoded();
        String body = java.util.Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(otherPublic);
        Files.writeString(pub, "-----BEGIN PUBLIC KEY-----\n" + body + "\n-----END PUBLIC KEY-----\n");
        IllegalStateException e = Expect.thrown(IllegalStateException.class, () -> JwtKeyProvider.load(priv, pub, false));
        assertThat(e.getMessage()).contains("no son un par");
    }

    @Test
    void rechaza_claves_menores_a_2048_bits() throws Exception {
        Path dir = tempDir();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(1024);
        var pair = generator.generateKeyPair();
        String label = "-----BEGIN PRIVATE KEY-----\n" + java.util.Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(pair.getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----\n";
        String pubLabel = "-----BEGIN PUBLIC KEY-----\n" + java.util.Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(pair.getPublic().getEncoded()) + "\n-----END PUBLIC KEY-----\n";
        Path priv = dir.resolve("p.pem");
        Path pub = dir.resolve("q.pem");
        Files.writeString(priv, label);
        Files.writeString(pub, pubLabel);
        IllegalStateException e = Expect.thrown(IllegalStateException.class, () -> JwtKeyProvider.load(priv, pub, false));
        assertThat(e.getMessage()).contains("2048");
    }
}
