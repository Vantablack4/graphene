package tytoo.grapheneui.server.bundle.tool;

import tytoo.grapheneui.server.bundle.GrapheneBundleArchive;
import tytoo.grapheneui.server.bundle.GrapheneBundleSignature;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.NamedParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;

/**
 * Offline key and signing tool for Graphene server bundles. Needs only a JDK (25+):
 * <pre>
 * java -cp graphene-ui.jar tytoo.grapheneui.server.bundle.tool.GrapheneBundleTool keygen &lt;outDir&gt;
 * java -cp graphene-ui.jar tytoo.grapheneui.server.bundle.tool.GrapheneBundleTool sign &lt;bundle.zip&gt; &lt;privateKey&gt; &lt;bundleId&gt; &lt;version&gt; &lt;expiryDays&gt;
 * java -cp graphene-ui.jar tytoo.grapheneui.server.bundle.tool.GrapheneBundleTool verify &lt;bundle.zip&gt; &lt;bundle.zip.sig.json&gt; &lt;publicKey&gt;
 * </pre>
 * Keep the private key offline: never on a build host, deploy agent or game server, and never in a repository.
 */
public final class GrapheneBundleTool {
    private static final String ALGORITHM = "Ed25519";
    private static final String PRIVATE_KEY_FILE = "graphene-bundle-private.pk8.b64";
    private static final String PUBLIC_KEY_FILE = "graphene-bundle-public.x509.b64";
    private static final int ED25519_SEED_BYTES = 32;

    private GrapheneBundleTool() {
    }

    public static void main(String[] args) {
        try {
            int exitCode = run(args);
            if (exitCode != 0) {
                System.exit(exitCode);
            }
        } catch (IOException | GeneralSecurityException | IllegalArgumentException exception) {
            System.err.println("error: " + exception.getMessage());
            System.exit(1);
        }
    }

    static int run(String[] args) throws IOException, GeneralSecurityException {
        if (args.length == 0) {
            return usage();
        }

        return switch (args[0]) {
            case "keygen" -> args.length == 2 ? keygen(Path.of(args[1])) : usage();
            case "sign" -> args.length == 6
                    ? sign(Path.of(args[1]), Path.of(args[2]), args[3], args[4], Integer.parseInt(args[5]))
                    : usage();
            case "verify" -> args.length == 4 ? verify(Path.of(args[1]), Path.of(args[2]), Path.of(args[3])) : usage();
            default -> usage();
        };
    }

    private static int usage() {
        System.err.println("""
                usage:
                  keygen <outDir>
                      writes graphene-bundle-private.pk8.b64 (PKCS#8, keep offline) and graphene-bundle-public.x509.b64
                  sign <bundle.zip> <privateKey> <bundleId> <version> <expiryDays>
                      writes <bundle.zip>.sig.json; expiryDays is 1..30
                  verify <bundle.zip> <bundle.zip.sig.json> <publicKey>
                      checks the hash, the signature and the expiry""");
        return 2;
    }

    private static int keygen(Path outDir) throws IOException, GeneralSecurityException {
        Files.createDirectories(outDir);
        Path privatePath = outDir.resolve(PRIVATE_KEY_FILE);
        Path publicPath = outDir.resolve(PUBLIC_KEY_FILE);
        if (Files.exists(privatePath) || Files.exists(publicPath)) {
            throw new IOException("Refusing to overwrite an existing key in " + outDir);
        }

        KeyPair keyPair = KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair();
        writeSecret(privatePath, Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded()) + "\n");
        Files.writeString(publicPath, Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded()) + "\n",
                StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);

        String keyId = GrapheneBundleSignature.keyIdOf(keyPair.getPublic());
        long notAfter = Instant.now().getEpochSecond() + 365L * 24L * 60L * 60L;
        System.out.println("private key: " + privatePath + "  (keep offline)");
        System.out.println("public key:  " + publicPath);
        System.out.println("keyId:       " + keyId);
        System.out.println("bundle-keys.json entry (notAfter is the key's hard expiry, epoch seconds; adjust):");
        System.out.println("  {\"keyId\": \"" + keyId + "\", \"publicKeyBase64\": \""
                + Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded())
                + "\", \"notAfter\": " + notAfter + "}");
        return 0;
    }

    private static int sign(Path bundlePath, Path privateKeyPath, String bundleId, String version, int expiryDays)
            throws IOException, GeneralSecurityException {
        if (expiryDays < 1 || expiryDays > 30) {
            throw new IllegalArgumentException("expiryDays must be 1..30");
        }
        GrapheneBundleSignature.requireValidBundleId(bundleId);
        GrapheneBundleSignature.requireValidVersion(version);

        byte[] bundle = Files.readAllBytes(bundlePath);
        GrapheneBundleArchive.read(bundle);
        PrivateKey privateKey = readPrivateKey(privateKeyPath);
        PublicKey publicKey = publicKeyOf(privateKey);
        String keyId = GrapheneBundleSignature.keyIdOf(publicKey);

        long signedAt = Instant.now().getEpochSecond();
        long expiry = signedAt + expiryDays * 24L * 60L * 60L;
        GrapheneBundleSignature signature = GrapheneBundleSignature.sign(
                privateKey,
                keyId,
                bundleId,
                version,
                GrapheneBundleSignature.sha256Hex(bundle),
                signedAt,
                expiry
        );
        if (!signature.verifies(publicKey)) {
            throw new GeneralSecurityException("The new signature does not verify; is the private key an Ed25519 PKCS#8 key?");
        }

        Path signaturePath = bundlePath.resolveSibling(bundlePath.getFileName() + ".sig.json");
        Files.writeString(signaturePath, signature.toJson(), StandardCharsets.UTF_8);
        System.out.println("signed " + bundleId + " " + version + " sha256=" + signature.sha256()
                + " keyId=" + keyId + " expires " + Instant.ofEpochSecond(expiry));
        System.out.println("wrote " + signaturePath);
        return 0;
    }

    private static int verify(Path bundlePath, Path signaturePath, Path publicKeyPath) throws IOException, GeneralSecurityException {
        byte[] bundle = Files.readAllBytes(bundlePath);
        GrapheneBundleArchive.read(bundle);
        GrapheneBundleSignature signature = GrapheneBundleSignature.parse(Files.readString(signaturePath, StandardCharsets.UTF_8));
        PublicKey publicKey = KeyFactory.getInstance(ALGORITHM)
                .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(Files.readString(publicKeyPath).trim())));
        boolean hashMatches = signature.sha256().equals(GrapheneBundleSignature.sha256Hex(bundle));
        boolean keyMatches = signature.keyId().equals(GrapheneBundleSignature.keyIdOf(publicKey));
        boolean verifies = signature.verifies(publicKey);
        boolean current = signature.currentAt(Instant.now().getEpochSecond());
        boolean validity = signature.validityWithinLimit();
        System.out.println("hash " + ok(hashMatches) + ", key " + ok(keyMatches) + ", signature " + ok(verifies)
                + ", current " + ok(current) + ", validity <= 30 days " + ok(validity)
                + "; expires " + Instant.ofEpochSecond(signature.expiry()));
        return hashMatches && keyMatches && verifies && current && validity ? 0 : 1;
    }

    private static String ok(boolean value) {
        return value ? "ok" : "FAILED";
    }

    private static PrivateKey readPrivateKey(Path path) throws IOException, GeneralSecurityException {
        byte[] encoded = Base64.getDecoder().decode(Files.readString(path, StandardCharsets.US_ASCII).trim());
        return KeyFactory.getInstance(ALGORITHM).generatePrivate(new PKCS8EncodedKeySpec(encoded));
    }

    /**
     * Derives the public key: an Ed25519 private key is a 32-byte seed, and the JDK generator turns the seed it draws
     * into the same key pair, so feeding it the seed regenerates the pair.
     */
    private static PublicKey publicKeyOf(PrivateKey privateKey) throws GeneralSecurityException {
        byte[] encoded = privateKey.getEncoded();
        byte[] seed = Arrays.copyOfRange(encoded, encoded.length - ED25519_SEED_BYTES, encoded.length);
        KeyPairGenerator generator = KeyPairGenerator.getInstance(ALGORITHM);
        generator.initialize(NamedParameterSpec.ED25519, new SecureRandom() {
            @Override
            public void nextBytes(byte[] bytes) {
                if (bytes.length != ED25519_SEED_BYTES) {
                    throw new IllegalStateException("Unexpected Ed25519 seed request");
                }
                System.arraycopy(seed, 0, bytes, 0, ED25519_SEED_BYTES);
            }
        });
        KeyPair keyPair = generator.generateKeyPair();
        if (!Arrays.equals(keyPair.getPrivate().getEncoded(), encoded)) {
            throw new GeneralSecurityException("Could not derive the public key from the private key");
        }
        return keyPair.getPublic();
    }

    private static void writeSecret(Path path, String content) throws IOException {
        Files.writeString(path, content, StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) {
            // Windows: rely on the directory's ACL.
        }
    }
}
