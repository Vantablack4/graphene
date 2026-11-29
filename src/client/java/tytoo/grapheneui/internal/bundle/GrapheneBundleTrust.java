package tytoo.grapheneui.internal.bundle;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.server.bundle.GrapheneBundleSignature;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The bundle signing keys Graphene trusts ({@code assets/graphene-ui/bundle-keys.json}) and its revocation list
 * ({@code assets/graphene-ui/bundle-revocations.json}), both shipped inside the Graphene jar. A broken or missing file
 * trusts nothing.
 */
final class GrapheneBundleTrust {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneBundleTrust.class);
    private static final String KEYS_RESOURCE = "assets/graphene-ui/bundle-keys.json";
    private static final String REVOCATIONS_RESOURCE = "assets/graphene-ui/bundle-revocations.json";
    private static volatile GrapheneBundleTrust instance;

    private final Map<String, TrustedKey> keysById;
    private final Set<String> revokedKeyIds;
    private final Set<String> revokedSha256;

    private GrapheneBundleTrust(Map<String, TrustedKey> keysById, Set<String> revokedKeyIds, Set<String> revokedSha256) {
        this.keysById = keysById;
        this.revokedKeyIds = revokedKeyIds;
        this.revokedSha256 = revokedSha256;
    }

    static GrapheneBundleTrust get() {
        GrapheneBundleTrust trust = instance;
        if (trust == null) {
            synchronized (GrapheneBundleTrust.class) {
                trust = instance;
                if (trust == null) {
                    trust = load();
                    instance = trust;
                }
            }
        }
        return trust;
    }

    /**
     * Checks a signature against the offer and the trust store. Returns {@code null} when it is acceptable, else the
     * reason it is refused.
     */
    String refusal(GrapheneBundleSignature signature, String bundleId, String version, String sha256, long nowSeconds) {
        if (!signature.bundleId().equals(bundleId) || !signature.version().equals(version) || !signature.sha256().equals(sha256)) {
            return "signature does not match the offer";
        }
        if (!signature.validityWithinLimit()) {
            return "signature valid for more than 30 days";
        }
        if (!signature.currentAt(nowSeconds)) {
            return "signature expired or not yet valid";
        }
        if (revokedKeyIds.contains(signature.keyId()) || revokedSha256.contains(signature.sha256())) {
            return "revoked";
        }
        TrustedKey key = keysById.get(signature.keyId());
        if (key == null) {
            return "unknown signing key " + signature.keyId();
        }
        if (nowSeconds > key.notAfter() + GrapheneBundleSignature.CLOCK_SKEW_SECONDS || signature.signedAt() > key.notAfter()) {
            return "signing key expired";
        }
        if (!signature.verifies(key.publicKey())) {
            return "bad signature";
        }
        return null;
    }

    private static GrapheneBundleTrust load() {
        Map<String, TrustedKey> keys = new HashMap<>();
        Set<String> revokedKeys = new HashSet<>();
        Set<String> revokedHashes = new HashSet<>();
        try {
            JsonElement keysJson = readResource(KEYS_RESOURCE);
            JsonArray keyArray = keysJson.getAsJsonArray();
            KeyFactory keyFactory = KeyFactory.getInstance("Ed25519");
            for (JsonElement element : keyArray) {
                JsonObject object = element.getAsJsonObject();
                PublicKey publicKey = keyFactory.generatePublic(
                        new X509EncodedKeySpec(Base64.getDecoder().decode(object.get("publicKeyBase64").getAsString()))
                );
                String keyId = object.get("keyId").getAsString();
                if (!keyId.equals(GrapheneBundleSignature.keyIdOf(publicKey))) {
                    LOGGER.error("Bundle key {} does not match its public key; ignoring it", keyId);
                    continue;
                }
                keys.put(keyId, new TrustedKey(publicKey, object.get("notAfter").getAsLong()));
            }

            JsonObject revocations = readResource(REVOCATIONS_RESOURCE).getAsJsonObject();
            revocations.getAsJsonArray("keyIds").forEach(element -> revokedKeys.add(element.getAsString()));
            revocations.getAsJsonArray("sha256").forEach(element -> revokedHashes.add(element.getAsString()));
        } catch (Exception exception) {
            LOGGER.error("Could not load Graphene's bundle trust store; server bundles are refused", exception);
            return new GrapheneBundleTrust(Map.of(), Set.of(), Set.of());
        }
        return new GrapheneBundleTrust(Map.copyOf(keys), Set.copyOf(revokedKeys), Set.copyOf(revokedHashes));
    }

    private static JsonElement readResource(String path) throws IOException {
        try (InputStream stream = GrapheneBundleTrust.class.getClassLoader().getResourceAsStream(path)) {
            if (stream == null) {
                throw new IOException("Missing " + path);
            }
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private record TrustedKey(PublicKey publicKey, long notAfter) {
    }
}
