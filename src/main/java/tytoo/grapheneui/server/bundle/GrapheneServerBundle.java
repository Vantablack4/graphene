package tytoo.grapheneui.server.bundle;

import java.time.Instant;
import java.util.Objects;

/**
 * A registered, signed bundle the server can offer to players. Created by
 * {@link GrapheneServerBundles#register(byte[], String)}.
 */
public final class GrapheneServerBundle {
    private final byte[] bytes;
    private final GrapheneBundleSignature signature;
    private final String signatureJson;

    GrapheneServerBundle(byte[] bytes, GrapheneBundleSignature signature, String signatureJson) {
        this.bytes = Objects.requireNonNull(bytes, "bytes");
        this.signature = Objects.requireNonNull(signature, "signature");
        this.signatureJson = Objects.requireNonNull(signatureJson, "signatureJson");
    }

    public String id() {
        return signature.bundleId();
    }

    public String version() {
        return signature.version();
    }

    public String sha256() {
        return signature.sha256();
    }

    public int size() {
        return bytes.length;
    }

    public Instant expiry() {
        return Instant.ofEpochSecond(signature.expiry());
    }

    public boolean isExpired() {
        return Instant.now().getEpochSecond() >= signature.expiry();
    }

    public GrapheneBundleSignature signature() {
        return signature;
    }

    String signatureJson() {
        return signatureJson;
    }

    byte[] bytes() {
        return bytes;
    }

    @Override
    public String toString() {
        return "GrapheneServerBundle[" + id() + " " + version() + " sha256=" + sha256() + "]";
    }
}
