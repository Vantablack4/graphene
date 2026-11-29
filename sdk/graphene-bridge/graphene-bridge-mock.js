// Browser mock of the Graphene page globals, so a page runs under a bundler's dev server.
// Install it before the page code runs, and only outside Graphene:
//   if (!globalThis.grapheneBridge) installGrapheneMock({responders: {"my-mod:load": () => ({...})}});

export const MOCK_VERSION = "1.0.0";

const SURFACE_EVENT = "graphene:surface";
const ENVIRONMENT_EVENT = "graphene:environment";
const SLOTS_VERSION = 1;
const SLOTS_FRAME_CHANNEL = "graphene:native-slots:v1:frame";
const SLOTS_RESET_CHANNEL = "graphene:native-slots:v1:reset";
const SLOTS_POINTER_CHANNEL = "graphene:native-slots:v1:pointer";

/**
 * Defines grapheneBridge, grapheneSurface, grapheneEnvironment and grapheneNativeSlots.
 * Returns a controller, or null when a bridge already exists and `options.force` is not set.
 */
export function installGrapheneMock(options = {}) {
    if (globalThis.grapheneBridge && !options.force) {
        return null;
    }

    const listeners = new Map();
    const handlers = new Map();
    const readyListeners = new Set();
    const responders = new Map(Object.entries(options.responders ?? {}));
    const emits = [];
    const requests = [];
    const log = options.log === true;
    let ready = options.ready !== false;
    let resolveReady;
    let readyPromise = new Promise(resolve => {
        resolveReady = resolve;
    });
    if (ready) {
        resolveReady();
    }

    const bridge = {
        on(channel, listener) {
            channelSet(listeners, channel).add(listener);
            return () => bridge.off(channel, listener);
        },
        off(channel, listener) {
            listeners.get(channel)?.delete(listener);
        },
        handle(channel, handler) {
            handlers.set(channel, handler);
            return () => {
                if (handlers.get(channel) === handler) {
                    handlers.delete(channel);
                }
            };
        },
        isReady() {
            return ready;
        },
        onReady(listener) {
            readyListeners.add(listener);
            if (ready) {
                queueMicrotask(() => {
                    if (readyListeners.has(listener)) {
                        listener();
                    }
                });
            }

            return () => readyListeners.delete(listener);
        },
        ready() {
            return readyPromise;
        },
        emit(channel, payload) {
            const entry = {channel: channel, payload: clone(payload), time: Date.now()};
            emits.push(entry);
            if (log) {
                console.debug("[graphene mock] emit", channel, entry.payload);
            }

            return Promise.resolve();
        },
        request(channel, payload) {
            const entry = {channel: channel, payload: clone(payload), time: Date.now()};
            requests.push(entry);
            if (log) {
                console.debug("[graphene mock] request", channel, entry.payload);
            }

            const responder = responders.get(channel);
            if (!responder) {
                return Promise.reject(new Error("No mock responder for channel " + channel));
            }

            return Promise.resolve().then(() => responder(entry.payload)).then(clone);
        }
    };

    let surface = {
        width: globalThis.innerWidth ?? 0,
        height: globalThis.innerHeight ?? 0,
        zoom: 1,
        rev: 1,
        ...options.surface
    };
    let environment = {
        guiScale: 2,
        uiVolume: 1,
        locale: "en_us",
        ...options.environment
    };

    const onResize = () => controller.setSurface({width: globalThis.innerWidth, height: globalThis.innerHeight});
    const trackResize = options.trackResize !== false && options.surface?.width === undefined;
    if (trackResize) {
        globalThis.addEventListener("resize", onResize);
    }

    const controller = {
        /** Every emit from the page, oldest first: {channel, payload, time}. */
        emits: emits,
        /** Every request from the page, oldest first. */
        requests: requests,
        /** Emits on one channel. */
        emitsOn(channel) {
            return emits.filter(entry => entry.channel === channel);
        },
        /** Sets (or with null removes) the answer function for a request channel; it may return a Promise. */
        setResponder(channel, responder) {
            if (responder) {
                responders.set(channel, responder);
            } else {
                responders.delete(channel);
            }
        },
        /** Delivers a message from "Java" to the page's `on` listeners. */
        send(channel, payload) {
            for (const listener of [...(listeners.get(channel) ?? [])]) {
                listener(clone(payload));
            }
        },
        /** Calls the page's `handle` handler for a channel, as a Java request would. */
        invoke(channel, payload) {
            const handler = handlers.get(channel);
            if (!handler) {
                return Promise.reject(new Error("The page has no handler for channel " + channel));
            }

            return Promise.resolve().then(() => handler(clone(payload))).then(clone);
        },
        /** Marks the bridge ready (when installed with `ready: false`). */
        setReady() {
            if (ready) {
                return;
            }

            ready = true;
            resolveReady();
            for (const listener of [...readyListeners]) {
                listener();
            }
        },
        /** Merges into the surface, bumps rev and fires "graphene:surface". */
        setSurface(partial) {
            surface = {...surface, ...partial, rev: surface.rev + 1};
            globalThis.grapheneSurface = surface;
            dispatch(SURFACE_EVENT, surface);
            return {...surface};
        },
        /** Merges into the environment and fires "graphene:environment". */
        setEnvironment(partial) {
            environment = {...environment, ...partial};
            globalThis.grapheneEnvironment = environment;
            dispatch(ENVIRONMENT_EVENT, environment);
            return {...environment};
        },
        /** Clears the emit and request logs. */
        clear() {
            emits.length = 0;
            requests.length = 0;
        },
        /** Removes the mock globals. */
        uninstall() {
            if (trackResize) {
                globalThis.removeEventListener("resize", onResize);
            }

            for (const name of ["grapheneBridge", "grapheneSurface", "grapheneEnvironment", "grapheneNativeSlots"]) {
                delete globalThis[name];
            }
        }
    };

    globalThis.grapheneBridge = bridge;
    globalThis.grapheneSurface = surface;
    globalThis.grapheneEnvironment = environment;
    if (options.nativeSlots !== false) {
        globalThis.grapheneNativeSlots = createNativeSlotsMock(bridge);
    }

    return controller;
}

function createNativeSlotsMock(bridge) {
    const records = new Map();
    const removed = new Set();
    const pageId = "mock-" + Math.random().toString(36).slice(2, 10);
    let seq = 0;
    let scheduled = 0;

    function schedule() {
        if (!scheduled) {
            scheduled = requestAnimationFrame(() => {
                scheduled = 0;
                flush("raf");
            });
        }
    }

    function measure(record) {
        const element = record.element;
        const connected = Boolean(element?.isConnected);
        const box = connected ? element.getBoundingClientRect() : null;
        const rect = box && {
            x: box.x, y: box.y, left: box.left, top: box.top,
            right: box.right, bottom: box.bottom, width: box.width, height: box.height
        };
        return {
            id: record.id,
            kind: record.kind,
            payload: record.payload,
            render: record.render,
            handoff: record.handoff,
            attached: Boolean(element),
            connected: connected,
            visible: Boolean(rect && rect.width > 0 && rect.height > 0),
            intersectionRatio: null,
            rect: rect,
            clip: null
        };
    }

    function flush(reason) {
        if (records.size === 0 && removed.size === 0) {
            return null;
        }

        const frame = {
            version: SLOTS_VERSION,
            pageId: pageId,
            seq: ++seq,
            reason: reason || "api",
            viewport: {
                width: globalThis.innerWidth, height: globalThis.innerHeight,
                offsetLeft: 0, offsetTop: 0, pageLeft: globalThis.scrollX, pageTop: globalThis.scrollY, scale: 1
            },
            slots: [...records.values()].map(measure).sort((a, b) => a.id.localeCompare(b.id)),
            removed: [...removed].sort()
        };
        removed.clear();
        bridge.emit(SLOTS_FRAME_CHANNEL, frame);
        return frame;
    }

    function apply(record, options) {
        for (const key of ["payload", "render", "handoff"]) {
            if (Object.hasOwn(options, key)) {
                record[key] = options[key] === undefined ? null : options[key];
            }
        }

        if (Object.hasOwn(options, "kind")) {
            record.kind = typeof options.kind === "string" && options.kind.trim() ? options.kind.trim() : "default";
        }

        if (Object.hasOwn(options, "element")) {
            record.element = options.element || null;
        }
    }

    function isUpdateOptions(value) {
        return Boolean(value) && typeof value === "object" && !Array.isArray(value)
            && ["kind", "payload", "render", "handoff", "element"].some(key => Object.hasOwn(value, key));
    }

    function slotApi(record) {
        return {
            id: record.id,
            attach(element) {
                record.element = element || null;
                schedule();
            },
            update(options) {
                return api.update(record.id, options);
            },
            unregister() {
                return api.unregister(record.id);
            },
            flush(reason) {
                return flush(reason || "slot");
            },
            measureNow() {
                return records.has(record.id) ? measure(record) : null;
            }
        };
    }

    const api = {
        __grapheneNativeSlotsInstalled: true,
        VERSION: SLOTS_VERSION,
        FRAME_CHANNEL: SLOTS_FRAME_CHANNEL,
        RESET_CHANNEL: SLOTS_RESET_CHANNEL,
        POINTER_CHANNEL: SLOTS_POINTER_CHANNEL,
        pageId: pageId,
        register(options) {
            const id = typeof options?.id === "string" ? options.id.trim() : "";
            if (!id) {
                console.warn("[graphene mock] register(options) requires a non-empty string id");
                return {id: null, attach() {}, update() { return this; }, unregister: () => false, flush: () => null, measureNow: () => null};
            }

            let record = records.get(id);
            if (!record) {
                record = {id: id, kind: "default", payload: null, render: null, handoff: null, element: null};
                record.api = slotApi(record);
                records.set(id, record);
                removed.delete(id);
            }

            apply(record, options);
            schedule();
            return record.api;
        },
        update(id, options) {
            const record = records.get(typeof id === "string" ? id.trim() : "");
            if (!record) {
                return null;
            }

            if (isUpdateOptions(options)) {
                apply(record, options);
            } else {
                record.payload = options === undefined ? null : options;
            }

            schedule();
            return record.api;
        },
        unregister(id) {
            const key = typeof id === "string" ? id.trim() : "";
            if (!records.delete(key)) {
                return false;
            }

            removed.add(key);
            schedule();
            return true;
        },
        reset() {
            records.clear();
            removed.clear();
            const payload = {version: SLOTS_VERSION, pageId: pageId, seq: ++seq, reason: "api"};
            bridge.emit(SLOTS_RESET_CHANNEL, payload);
            return payload;
        },
        flush(reason) {
            return flush(reason || "api");
        },
        measureNow(id) {
            const record = records.get(typeof id === "string" ? id.trim() : "");
            return record ? measure(record) : null;
        }
    };
    return api;
}

function channelSet(map, channel) {
    let set = map.get(channel);
    if (!set) {
        set = new Set();
        map.set(channel, set);
    }

    return set;
}

function dispatch(type, detail) {
    globalThis.dispatchEvent(new CustomEvent(type, {detail: {...detail}}));
}

function clone(value) {
    return value === undefined ? null : JSON.parse(JSON.stringify(value));
}
