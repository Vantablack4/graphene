// Graphene bridge, page side. Java runs this as the body of
// (function (__grapheneInstall, __grapheneApplySurface) { ... })(install, applySurface):
//   install.source "bootstrap": spliced before the page's own scripts (no nonce yet; installs the API only);
//   install.source "installer": sent by Java when the main frame commits, carrying the document's nonce.
// A document talks to Java only after a three-step lock on that nonce: ready{nonce} -> Java confirms -> locked{nonce}.
// Everything Java sends carries the nonce, and the page drops what does not match the locked one.
"use strict";

var BRIDGE_NAME = "graphene-ui";
var PROTOCOL_VERSION = 2;
var KIND_EVENT = "event";
var KIND_REQUEST = "request";
var KIND_RESPONSE = "response";
var KIND_READY = "ready";
var KIND_LOCKED = "locked";
var KIND_PING = "ping";
var KIND_PONG = "pong";
var KIND_STATE = "state";
var ERROR_NO_HANDLER = "handler_not_found";
var ERROR_HANDLER_FAILURE = "js_handler_error";
var ERROR_INVALID_RESPONSE = "invalid_response";
var SHARED_STATE_NAME = "__grapheneBridgeSharedState";
var SHARED_STATE_VERSION = 2;
var RECEIVE_FN_NAME = "__grapheneBridgeReceiveFromJava";
var EVALUATE_FN_NAME = "__grapheneBridgeEvaluate";
var READY_RETRY_DELAY_MS = 50;
var STALE_NONCE_CODE = 409;
var REFUSED_CODE = 403;
var MAX_BUFFERED_EVENTS_PER_CHANNEL = 64;
var MAX_HELD_CALLS = 256;

var install = __grapheneInstall && typeof __grapheneInstall === "object" ? __grapheneInstall : {};
var installNonce = typeof install.nonce === "string" && install.nonce.length > 0 ? install.nonce : null;

function noop() {
}

function reportSuppressedError(context, error) {
    var consoleObject = globalThis.console;
    if (consoleObject && typeof consoleObject.debug === "function") {
        consoleObject.debug("[GrapheneBridge] " + context, error);
    }
}

function defer(callback) {
    if (typeof globalThis.queueMicrotask === "function") {
        globalThis.queueMicrotask(callback);
    } else {
        Promise.resolve().then(callback);
    }
}

function createSharedState() {
    var resolveReady = noop;
    var readyPromise = new Promise(function (resolve) {
        resolveReady = resolve;
    });

    return {
        version: SHARED_STATE_VERSION,
        announced: new Set(),
        readyInFlight: new Set(),
        lockedNonce: null,
        held: [],
        eventListeners: new Map(),
        requestHandlers: new Map(),
        eventBuffers: new Map(),
        listenedChannels: new Set(),
        readyListeners: new Set(),
        readyPromise: readyPromise,
        resolveReady: resolveReady,
        init: null,
        hasInit: false,
        applySurface: null,
        apiInstalled: false,
        popupFallbackInstalled: false,
        nextSequence: 0
    };
}

var shared = globalThis[SHARED_STATE_NAME];
if (!shared || typeof shared !== "object" || shared.version !== SHARED_STATE_VERSION) {
    shared = createSharedState();
    try {
        Object.defineProperty(globalThis, SHARED_STATE_NAME, {value: shared, configurable: false, enumerable: false, writable: false});
    } catch (error) {
        globalThis[SHARED_STATE_NAME] = shared;
    }
}

if (typeof __grapheneApplySurface === "function") {
    shared.applySurface = __grapheneApplySurface;
}

if (Object.prototype.hasOwnProperty.call(install, "init")) {
    shared.init = install.init === undefined ? null : install.init;
    shared.hasInit = true;
}

function resolveCefQuery() {
    var cefQuery = globalThis["cefQuery"];
    return typeof cefQuery === "function" ? cefQuery : null;
}

function baseMessage(kind, nonce) {
    return {bridge: BRIDGE_NAME, version: PROTOCOL_VERSION, kind: kind, nonce: nonce};
}

function normalizePayload(payload) {
    return payload === undefined ? null : payload;
}

function parseJsonOrNull(value) {
    try {
        return typeof value === "string" ? JSON.parse(value) : value;
    } catch (error) {
        reportSuppressedError("Failed to parse JSON payload", error);
        return null;
    }
}

function rawQuery(message, onSuccess, onFailure) {
    var cefQuery = resolveCefQuery();
    if (!cefQuery) {
        onFailure(0, "cefQuery is unavailable");
        return;
    }

    cefQuery({
        request: JSON.stringify(message),
        onSuccess: onSuccess,
        onFailure: onFailure
    });
}

function sendStamped(message) {
    return new Promise(function (resolve, reject) {
        rawQuery(message, resolve, function (code, errorMessage) {
            var error = new Error(errorMessage || "Bridge call failed");
            error.code = code;
            reject(error);
        });
    });
}

// Calls made before the document is locked wait here and leave, stamped with the nonce, in the order they were made.
function sendOrHold(message) {
    var locked = shared.lockedNonce;
    if (locked !== null) {
        message.nonce = locked;
        return sendStamped(message);
    }

    return new Promise(function (resolve, reject) {
        if (shared.held.length >= MAX_HELD_CALLS) {
            reject(new Error("Graphene bridge is not ready and too many calls are waiting"));
            return;
        }

        shared.held.push({message: message, resolve: resolve, reject: reject});
    });
}

function flushHeld(nonce) {
    var held = shared.held;
    shared.held = [];
    for (var index = 0; index < held.length; index += 1) {
        var entry = held[index];
        entry.message.nonce = nonce;
        sendStamped(entry.message).then(entry.resolve, entry.reject);
    }
}

function notifyReadyListeners() {
    var listeners = Array.from(shared.readyListeners);
    shared.readyListeners.clear();
    for (var index = 0; index < listeners.length; index += 1) {
        try {
            listeners[index]();
        } catch (error) {
            reportSuppressedError("Ready listener failed", error);
        }
    }
}

function lock(nonce) {
    if (shared.lockedNonce === nonce) {
        return;
    }

    shared.lockedNonce = nonce;
    rawQuery(baseMessage(KIND_LOCKED, nonce), noop, function (code, errorMessage) {
        reportSuppressedError("Lock acknowledgement failed: " + code, errorMessage);
    });
    flushHeld(nonce);
    shared.resolveReady();
    notifyReadyListeners();
}

function announce(nonce) {
    if (shared.lockedNonce === nonce || shared.readyInFlight.has(nonce)) {
        return;
    }

    shared.announced.add(nonce);
    shared.readyInFlight.add(nonce);
    rawQuery(baseMessage(KIND_READY, nonce), function (responseText) {
        shared.readyInFlight.delete(nonce);
        var response = parseJsonOrNull(responseText);
        if (!response || response.confirmed !== nonce) {
            return;
        }

        lock(nonce);
    }, function (code, errorMessage) {
        shared.readyInFlight.delete(nonce);
        if (code === STALE_NONCE_CODE || code === REFUSED_CODE) {
            return;
        }

        reportSuppressedError("Ready handshake failed: " + code, errorMessage);
        if (typeof globalThis.setTimeout === "function") {
            globalThis.setTimeout(function () {
                if (shared.lockedNonce === null) {
                    announce(nonce);
                }
            }, READY_RETRY_DELAY_MS);
        }
    });
}

function responseMessage(nonce, id, channel, ok, payload, code, errorMessage) {
    var message = baseMessage(KIND_RESPONSE, nonce);
    message.id = id;
    message.channel = channel;
    message.ok = ok;
    message.payload = ok ? normalizePayload(payload) : null;
    if (!ok) {
        message.error = {code: code, message: errorMessage};
    }

    return message;
}

function replyToJava(nonce, id, channel, run) {
    Promise.resolve()
        .then(run)
        .then(function (result) {
            if (shared.lockedNonce !== nonce) {
                return undefined;
            }

            return sendStamped(responseMessage(nonce, id, channel, true, result));
        }, function (error) {
            if (shared.lockedNonce !== nonce) {
                return undefined;
            }

            var text = error && error.message ? error.message : String(error);
            return sendStamped(responseMessage(nonce, id, channel, false, null, ERROR_HANDLER_FAILURE, text));
        })
        .catch(noop);
}

function deliverEvent(channel, payload) {
    var listeners = shared.eventListeners.get(channel);
    if (!listeners || listeners.size === 0) {
        return false;
    }

    Array.from(listeners).forEach(function (listener) {
        try {
            listener(payload);
        } catch (error) {
            reportSuppressedError("Event listener failed for channel '" + channel + "'", error);
        }
    });
    return true;
}

// Events for a channel nobody has listened to yet wait until its first listener, so a page that subscribes late
// still sees what Java sent at ready. A coalesced event keeps only its latest value.
function bufferEvent(channel, payload, coalesce) {
    if (shared.listenedChannels.has(channel)) {
        return;
    }

    var buffer = shared.eventBuffers.get(channel);
    if (!buffer) {
        buffer = [];
        shared.eventBuffers.set(channel, buffer);
    }

    if (typeof coalesce === "string") {
        for (var index = 0; index < buffer.length; index += 1) {
            if (buffer[index].coalesce === coalesce) {
                buffer[index].payload = payload;
                return;
            }
        }
    }

    if (buffer.length >= MAX_BUFFERED_EVENTS_PER_CHANNEL) {
        buffer.shift();
    }

    buffer.push({payload: payload, coalesce: typeof coalesce === "string" ? coalesce : null});
}

function replayBufferedEvents(channel) {
    var buffer = shared.eventBuffers.get(channel);
    if (!buffer) {
        return;
    }

    shared.eventBuffers.delete(channel);
    defer(function () {
        for (var index = 0; index < buffer.length; index += 1) {
            deliverEvent(channel, buffer[index].payload);
        }
    });
}

function handleRequestFromJava(nonce, message) {
    var handler = shared.requestHandlers.get(message.channel);
    if (!handler) {
        sendStamped(responseMessage(
            nonce,
            message.id,
            message.channel,
            false,
            null,
            ERROR_NO_HANDLER,
            "No JS bridge handler for channel '" + message.channel + "'"
        )).catch(noop);
        return;
    }

    replyToJava(nonce, message.id, message.channel, function () {
        return handler(message.payload);
    });
}

function applySurfaceState(state, force) {
    var apply = shared.applySurface;
    if (typeof apply !== "function" || !state || typeof state !== "object") {
        return;
    }

    try {
        apply(state, force === true);
    } catch (error) {
        reportSuppressedError("Surface state apply failed", error);
    }
}

function receiveFromJava(nonce, messageJson) {
    if (nonce !== shared.lockedNonce || nonce === null) {
        return;
    }

    var message = parseJsonOrNull(messageJson);
    if (!message || message.bridge !== BRIDGE_NAME) {
        return;
    }

    switch (message.kind) {
        case KIND_EVENT:
            if (!deliverEvent(message.channel, message.payload)) {
                bufferEvent(message.channel, message.payload, message.coalesce);
            }
            return;
        case KIND_REQUEST:
            handleRequestFromJava(nonce, message);
            return;
        case KIND_PING:
            rawQuery(Object.assign(baseMessage(KIND_PONG, nonce), {id: message.id}), noop, noop);
            return;
        case KIND_STATE:
            applySurfaceState(message.payload, message.force === true);
            return;
        default:
            return;
    }
}

function evaluateFromJava(nonce, id, channel, evaluation) {
    if (nonce !== shared.lockedNonce || nonce === null) {
        return;
    }

    replyToJava(nonce, id, channel, evaluation);
}

function nextRequestId() {
    shared.nextSequence += 1;
    return "js-" + Date.now() + "-" + shared.nextSequence;
}

function parseResponse(responseText) {
    if (!responseText) {
        return {ok: true, payload: null};
    }

    var parsed = parseJsonOrNull(responseText);
    if (parsed !== null) {
        return parsed;
    }

    return {ok: false, error: {code: ERROR_INVALID_RESPONSE, message: "Bridge returned invalid JSON"}};
}

function toError(response) {
    var error = new Error(response && response.error && response.error.message ? response.error.message : "Bridge request failed");
    if (response && response.error && response.error.code) {
        error.code = response.error.code;
    }

    return error;
}

function validateChannel(channel) {
    if (typeof channel !== "string" || channel.length === 0) {
        throw new TypeError("channel must be a non-empty string");
    }

    return channel;
}

function addEventListener(channel, listener) {
    var listeners = shared.eventListeners.get(channel);
    if (!listeners) {
        listeners = new Set();
        shared.eventListeners.set(channel, listeners);
    }

    listeners.add(listener);
    shared.listenedChannels.add(channel);
    replayBufferedEvents(channel);
}

function removeEventListener(channel, listener) {
    var listeners = shared.eventListeners.get(channel);
    if (!listeners) {
        return;
    }

    listeners.delete(listener);
    if (listeners.size === 0) {
        shared.eventListeners.delete(channel);
    }
}

function onReady(listener) {
    if (typeof listener !== "function") {
        throw new TypeError("listener must be a function");
    }

    if (shared.lockedNonce !== null) {
        defer(listener);
        return noop;
    }

    shared.readyListeners.add(listener);
    return function () {
        shared.readyListeners.delete(listener);
    };
}

function installApi() {
    if (shared.apiInstalled && globalThis.grapheneBridge && globalThis.grapheneBridge.__grapheneInstalled) {
        return;
    }

    shared.apiInstalled = true;
    globalThis[RECEIVE_FN_NAME] = receiveFromJava;
    globalThis[EVALUATE_FN_NAME] = evaluateFromJava;

    var api = {
        __grapheneInstalled: true,
        protocolVersion: PROTOCOL_VERSION,
        on: function (channel, listener) {
            validateChannel(channel);
            if (typeof listener !== "function") {
                throw new TypeError("listener must be a function");
            }

            addEventListener(channel, listener);
            return function () {
                removeEventListener(channel, listener);
            };
        },
        off: function (channel, listener) {
            removeEventListener(channel, listener);
        },
        handle: function (channel, handler) {
            validateChannel(channel);
            if (typeof handler !== "function") {
                throw new TypeError("handler must be a function");
            }

            shared.requestHandlers.set(channel, handler);
            return function () {
                if (shared.requestHandlers.get(channel) === handler) {
                    shared.requestHandlers.delete(channel);
                }
            };
        },
        isReady: function () {
            return shared.lockedNonce !== null;
        },
        onReady: onReady,
        ready: function () {
            return shared.readyPromise;
        },
        emit: function (channel, payload) {
            var message = baseMessage(KIND_EVENT, null);
            message.channel = validateChannel(channel);
            message.payload = normalizePayload(payload);
            return sendOrHold(message);
        },
        request: function (channel, payload) {
            var message = baseMessage(KIND_REQUEST, null);
            message.id = nextRequestId();
            message.channel = validateChannel(channel);
            message.payload = normalizePayload(payload);
            return sendOrHold(message).then(function (responseText) {
                var response = parseResponse(responseText);
                if (response.ok === false) {
                    throw toError(response);
                }

                return response.payload;
            });
        },
        hasInit: function () {
            return shared.hasInit;
        },
        init: function () {
            return shared.init;
        }
    };

    globalThis.grapheneBridge = api;
}

function findAnchorFromClick(event) {
    var target = event && event.target;
    if (target && typeof target.closest === "function") {
        var directMatch = target.closest("a[href]");
        if (directMatch) {
            return directMatch;
        }
    }

    if (!event || typeof event.composedPath !== "function") {
        return null;
    }

    var path = event.composedPath();
    for (var index = 0; index < path.length; index += 1) {
        var node = path[index];
        if (node && typeof node.closest === "function") {
            var pathMatch = node.closest("a[href]");
            if (pathMatch) {
                return pathMatch;
            }
        }
    }

    return null;
}

function installPopupFallback() {
    if (shared.popupFallbackInstalled || typeof document === "undefined" || !document) {
        return;
    }

    shared.popupFallbackInstalled = true;
    document.addEventListener("click", function (event) {
        var anchor = findAnchorFromClick(event);
        if (!anchor) {
            return;
        }

        var target = String(anchor.getAttribute("target") || "").toLowerCase();
        if (target !== "_blank" || !anchor.href) {
            return;
        }

        event.preventDefault();
        event.stopPropagation();
        if (globalThis.location && typeof globalThis.location.assign === "function") {
            globalThis.location.assign(anchor.href);
        }
    }, true);

    var originalOpen = typeof globalThis.open === "function" ? globalThis.open.bind(globalThis) : null;
    globalThis.open = function (url, target, features) {
        var hasUrl = typeof url === "string" && url.length > 0;
        var normalizedTarget = typeof target === "string" ? target.toLowerCase() : "";
        if (hasUrl && (normalizedTarget === "_blank" || normalizedTarget === "")) {
            if (globalThis.location && typeof globalThis.location.assign === "function") {
                globalThis.location.assign(url);
            }
            return globalThis;
        }

        return originalOpen ? originalOpen(url, target, features) : null;
    };
}

installApi();
installPopupFallback();

if (install.surface && typeof install.surface === "object") {
    applySurfaceState(install.surface, true);
}

if (installNonce !== null) {
    announce(installNonce);
}
