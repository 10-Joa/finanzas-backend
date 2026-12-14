package com.finanzas.identity.adapter.out.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Par de claves RSA (2048 bits o más) con las que se firma (privada) y se verifica (pública) el JWT con RS256.
 * Se leen de archivos PEM: privada en formato PKCS#8 ("BEGIN PRIVATE KEY") y pública en X.509 ("BEGIN PUBLIC KEY").
 * En desarrollo, si no existen y se permite, se generan y se guardan; en producción deben venir de los secretos.
 */
public final class JwtKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtKeyProvider.class);
    private static final int MIN_BITS = 2048;

    private final RSAPublicKey publicKey;
    private final RSAPrivateKey privateKey;
    private final String keyId;

    private JwtKeyProvider(RSAPublicKey publicKey, RSAPrivateKey privateKey, String keyId) {
        this.publicKey = publicKey;
        this.privateKey = privateKey;
        this.keyId = keyId;
    }

    public RSAPublicKey publicKey() {
        return publicKey;
    }

    public RSAPrivateKey privateKey() {
        return privateKey;
    }

    /** Identificador de la clave (huella de la pública): va en el encabezado del JWT y permite rotar claves. */
    public String keyId() {
        return keyId;
    }

    public static JwtKeyProvider load(Path privatePath, Path publicPath, boolean generateIfMissing) {
        boolean hasPrivate = Files.exists(privatePath);
        boolean hasPublic = Files.exists(publicPath);
        if (!hasPrivate && !hasPublic) {
            if (!generateIfMissing) {
                throw new IllegalStateException("No se encontraron las claves JWT (" + privatePath + " y " + publicPath
                        + "). Defínelas o activa JWT_GENERATE_KEYS_IF_MISSING solo en desarrollo");
            }
            generate(privatePath, publicPath);
        } else if (hasPrivate != hasPublic) {
            throw new IllegalStateException("Falta una de las dos claves JWT: " + (hasPrivate ? publicPath : privatePath));
        }
        RSAPrivateKey priv = (RSAPrivateKey) parse(readPem(privatePath, "PRIVATE KEY"), true);
        RSAPublicKey pub = (RSAPublicKey) parse(readPem(publicPath, "PUBLIC KEY"), false);
        validate(priv, pub);
        return new JwtKeyProvider(pub, priv, keyIdOf(pub));
    }

    private static void generate(Path privatePath, Path publicPath) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(MIN_BITS);
            KeyPair pair = generator.generateKeyPair();
            writePem(privatePath, "PRIVATE KEY", pair.getPrivate().getEncoded());
            writePem(publicPath, "PUBLIC KEY", pair.getPublic().getEncoded());
            try {
                Files.setPosixFilePermissions(privatePath, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException | IOException ignored) {
                // En Windows no hay permisos POSIX: se omite
            }
            log.warn("Se generaron claves JWT de DESARROLLO en {} y {}. En producción usa claves de tus secretos y JWT_GENERATE_KEYS_IF_MISSING=false",
                    privatePath, publicPath);
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("No se pudieron generar las claves JWT", e);
        }
    }

    private static void writePem(Path path, String label, byte[] der) throws IOException {
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der);
        Files.writeString(path, "-----BEGIN " + label + "-----\n" + body + "\n-----END " + label + "-----\n", StandardCharsets.US_ASCII);
    }

    private static byte[] readPem(Path path, String label) {
        try {
            String pem = Files.readString(path, StandardCharsets.US_ASCII);
            if (pem.contains("BEGIN RSA PRIVATE KEY")) {
                throw new IllegalStateException("La clave " + path + " está en formato PKCS#1. Conviértela a PKCS#8: "
                        + "openssl pkcs8 -topk8 -nocrypt -in clave.pem -out private.pem");
            }
            String begin = "-----BEGIN " + label + "-----";
            String end = "-----END " + label + "-----";
            int from = pem.indexOf(begin);
            int to = pem.indexOf(end);
            if (from < 0 || to < 0) {
                throw new IllegalStateException("El archivo " + path + " no es un PEM \"" + label + "\"");
            }
            String base64 = pem.substring(from + begin.length(), to).replaceAll("\\s", "");
            return Base64.getDecoder().decode(base64);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + path, e);
        }
    }

    private static Object parse(byte[] der, boolean isPrivate) {
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            return isPrivate ? factory.generatePrivate(new PKCS8EncodedKeySpec(der)) : factory.generatePublic(new X509EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("La clave JWT " + (isPrivate ? "privada" : "pública") + " no es una clave RSA válida", e);
        }
    }

    private static void validate(RSAPrivateKey priv, RSAPublicKey pub) {
        if (pub.getModulus().bitLength() < MIN_BITS) {
            throw new IllegalStateException("La clave RSA debe ser de al menos " + MIN_BITS + " bits");
        }
        try {
            byte[] data = "finanzas".getBytes(StandardCharsets.UTF_8);
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(priv);
            signer.update(data);
            byte[] signature = signer.sign();
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(pub);
            verifier.update(data);
            if (!verifier.verify(signature)) {
                throw new IllegalStateException("La clave JWT privada y la pública no son un par");
            }
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo comprobar el par de claves JWT", e);
        }
    }

    private static String keyIdOf(RSAPublicKey pub) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(pub.getEncoded());
            return HexFormat.of().formatHex(digest).substring(0, 16);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
