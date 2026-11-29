// Typed wrapper over the globals Graphene installs in a page. Framework-free; behaviour only.
// Copy this file (with graphene-bridge.d.ts) into a page's sources; VERSION tells stale copies apart.

export const VERSION = "1.0.0";

export const SURFACE_EVENT = "graphene:surface";
export const ENVIRONMENT_EVENT = "graphene:environment";
export const SOUND_CHANNEL = "graphene:sound";
export const TOOLTIP_CHANNEL = "graphene:tooltip";
export const ESCAPE_CHANNEL = "graphene:escape";

const MISSING_BRIDGE = "Graphene bridge is not installed (outside Graphene, call installGrapheneMock() first)";

/** True when the page bridge is present. */
export function isAvailable() {
    return typeof globalThis.grapheneBridge === "object" && globalThis.grapheneBridge !== null;
}

/** The raw page bridge; throws when it is missing. */
export function bridge() {
    if (!isAvailable()) {
        throw new Error(MISSING_BRIDGE);
    }

    return globalThis.grapheneBridge;
}

// Messaging

/** Listens for messages Java sends on `channel`. Returns an unsubscribe function. */
export function on(channel, listener) {
    return bridge().on(requireChannel(channel), requireFunction(listener, "listener"));
}

/** Removes a listener added with `on`. */
export function off(channel, listener) {
    return bridge().off(requireChannel(channel), listener);
}

/** Answers requests Java sends on `channel`; the handler may return a value or a Promise. Returns an unregister function. */
export function handle(channel, handler) {
    return bridge().handle(requireChannel(channel), requireFunction(handler, "handler"));
}

/** Sends a one-way message to Java. */
export function emit(channel, payload) {
    return bridge().emit(requireChannel(channel), payload === undefined ? null : payload);
}

/** Sends a request to Java and resolves with its answer. */
export function request(channel, payload) {
    return bridge().request(requireChannel(channel), payload === undefined ? null : payload);
}

/** True once Java has said the bridge is ready. */
export function isReady() {
    return isAvailable() && globalThis.grapheneBridge.isReady() === true;
}

/** Calls `listener` when the bridge becomes ready. Returns an unsubscribe function. */
export function onReady(listener) {
    return bridge().onReady(requireFunction(listener, "listener"));
}

/** Resolves when the bridge is ready. */
export function ready() {
    return bridge().ready();
}

// Surface and environment

/** The current surface `{width, height, zoom, rev}`, or null before Graphene has sent one. */
export function getSurface() {
    return snapshot(globalThis.grapheneSurface);
}

/** Calls `listener(surface)` on every surface change; with `{immediate: true}` also now, if a surface is known. Returns an unsubscribe function. */
export function onSurface(listener, options) {
    return listenWindow(SURFACE_EVENT, listener, options, getSurface);
}

/** The current environment `{guiScale, uiVolume, locale}`, or null before Graphene has sent one. */
export function getEnvironment() {
    return snapshot(globalThis.grapheneEnvironment);
}

/** Calls `listener(environment)` on every environment change; with `{immediate: true}` also now, if known. Returns an unsubscribe function. */
export function onEnvironment(listener, options) {
    return listenWindow(ENVIRONMENT_EVENT, listener, options, getEnvironment);
}

// Host services

/** Plays a game sound, for example "minecraft:ui.button.click". Volume and pitch default to 1. */
export function playSound(sound, options) {
    if (typeof sound !== "string" || sound.trim() === "") {
        throw new TypeError("sound must be a non-empty sound id");
    }

    const volume = options?.volume ?? 1.0;
    const pitch = options?.pitch ?? 1.0;
    return emit(SOUND_CHANNEL, {sound: sound, volume: requireNumber(volume, "volume"), pitch: requireNumber(pitch, "pitch")});
}

/** Shows a native tooltip. `tooltip` is `{kind: "text", lines, x, y}` or `{kind: "item", item, x, y}`; null hides it. x/y are CSS pixels of the viewport. */
export function showTooltip(tooltip) {
    if (tooltip === null || tooltip === undefined) {
        return hideTooltip();
    }

    return emit(TOOLTIP_CHANNEL, checkTooltip(tooltip));
}

/** Shows a text tooltip at viewport CSS pixel `x`, `y`. */
export function showTextTooltip(lines, x, y) {
    return showTooltip({kind: "text", lines: lines, x: x, y: y});
}

/** Shows an item tooltip, `item` = `{id, count}`, at viewport CSS pixel `x`, `y`. */
export function showItemTooltip(item, x, y) {
    return showTooltip({kind: "item", item: item, x: x, y: y});
}

/** Hides the native tooltip. */
export function hideTooltip() {
    return emit(TOOLTIP_CHANNEL, null);
}

/** "close": Escape closes the screen. "page": Escape goes to the page as a key event. */
export function setEscapeMode(mode) {
    if (mode !== "close" && mode !== "page") {
        throw new TypeError("escape mode must be \"close\" or \"page\"");
    }

    return emit(ESCAPE_CHANNEL, {mode: mode});
}

// Native slots

/** Wrapper over `globalThis.grapheneNativeSlots`, which Graphene installs with the bridge. */
export const nativeSlots = Object.freeze({
    /** True when the native slot API is present. */
    isAvailable() {
        return slotsAvailable();
    },
    /** The raw API; throws when it is missing. */
    api() {
        return slotsApi();
    },
    /** Protocol version of the installed API. */
    version() {
        return slotsApi().VERSION;
    },
    /** Page id the installed API reports frames under. */
    pageId() {
        return slotsApi().pageId;
    },
    /** Frame, reset and pointer channel names. */
    channels() {
        const api = slotsApi();
        return {frame: api.FRAME_CHANNEL, reset: api.RESET_CHANNEL, pointer: api.POINTER_CHANNEL};
    },
    /** Registers (or updates) slot `options.id`; `options.element` attaches it. Returns the slot handle. */
    register(options) {
        return slotsApi().register(options);
    },
    /** Updates a slot with `{kind, payload, render, handoff, element}`, or replaces its payload with any other value. */
    update(id, options) {
        return slotsApi().update(id, options);
    },
    /** Removes a slot. Returns false when it was unknown. */
    unregister(id) {
        return slotsApi().unregister(id);
    },
    /** Removes every slot and tells Java. */
    reset() {
        return slotsApi().reset();
    },
    /** Sends a frame now instead of on the next animation frame. */
    flush(reason) {
        return slotsApi().flush(reason);
    },
    /** Measures one slot without sending anything. */
    measureNow(id) {
        return slotsApi().measureNow(id);
    }
});

// Helpers

function requireChannel(channel) {
    if (typeof channel !== "string" || channel.trim() === "") {
        throw new TypeError("channel must be a non-empty string");
    }

    return channel;
}

function requireFunction(value, name) {
    if (typeof value !== "function") {
        throw new TypeError(name + " must be a function");
    }

    return value;
}

function requireNumber(value, name) {
    if (typeof value !== "number" || !Number.isFinite(value)) {
        throw new TypeError(name + " must be a finite number");
    }

    return value;
}

function checkTooltip(tooltip) {
    if (typeof tooltip !== "object") {
        throw new TypeError("tooltip must be an object or null");
    }

    const x = requireNumber(tooltip.x, "tooltip.x");
    const y = requireNumber(tooltip.y, "tooltip.y");
    if (tooltip.kind === "text") {
        if (!Array.isArray(tooltip.lines) || tooltip.lines.some(line => typeof line !== "string")) {
            throw new TypeError("text tooltip lines must be an array of strings");
        }

        return {kind: "text", lines: tooltip.lines.slice(), x: x, y: y};
    }

    if (tooltip.kind === "item") {
        const item = tooltip.item;
        if (!item || typeof item.id !== "string" || item.id.trim() === "") {
            throw new TypeError("item tooltip needs item.id");
        }

        const count = item.count ?? 1;
        if (!Number.isInteger(count) || count < 1) {
            throw new TypeError("item.count must be a positive integer");
        }

        return {kind: "item", item: {id: item.id, count: count}, x: x, y: y};
    }

    throw new TypeError("tooltip.kind must be \"text\" or \"item\"");
}

function snapshot(value) {
    return value && typeof value === "object" ? {...value} : null;
}

function listenWindow(type, listener, options, current) {
    requireFunction(listener, "listener");
    const onEvent = event => listener(snapshot(event.detail));
    globalThis.addEventListener(type, onEvent);
    if (options?.immediate) {
        const value = current();
        if (value !== null) {
            listener(value);
        }
    }

    return () => globalThis.removeEventListener(type, onEvent);
}

function slotsAvailable() {
    return typeof globalThis.grapheneNativeSlots === "object" && globalThis.grapheneNativeSlots !== null;
}

function slotsApi() {
    if (!slotsAvailable()) {
        throw new Error("Graphene native slots are not installed");
    }

    return globalThis.grapheneNativeSlots;
}
