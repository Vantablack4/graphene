package tytoo.grapheneui.internal.bridge;

final class GrapheneBridgeProtocol {
    static final String NAME = "graphene-ui";
    static final int VERSION = 2;
    static final String KIND_READY = "ready";
    static final String KIND_LOCKED = "locked";
    static final String KIND_EVENT = "event";
    static final String KIND_REQUEST = "request";
    static final String KIND_RESPONSE = "response";
    static final String KIND_PING = "ping";
    static final String KIND_PONG = "pong";
    static final String KIND_STATE = "state";
    static final String EMPTY_RESPONSE_JSON = "{}";
    static final String EVALUATE_CHANNEL = "graphene:evaluate";
    static final String EVALUATE_FUNCTION_NAME = "__grapheneBridgeEvaluate";
    static final String RECEIVE_FUNCTION_NAME = "__grapheneBridgeReceiveFromJava";
    static final int REFUSED_CALLER_ERROR_CODE = 403;
    static final int STALE_DOCUMENT_ERROR_CODE = 409;

    private GrapheneBridgeProtocol() {
    }
}
