// Types for graphene-bridge.js. Keep VERSION in step with the .js file.

export declare const VERSION: "1.0.0";

export declare const SURFACE_EVENT: "graphene:surface";
export declare const ENVIRONMENT_EVENT: "graphene:environment";
export declare const SOUND_CHANNEL: "graphene:sound";
export declare const TOOLTIP_CHANNEL: "graphene:tooltip";
export declare const ESCAPE_CHANNEL: "graphene:escape";

/** JSON-compatible data carried over the bridge. */
export type GrapheneJson = null | boolean | number | string | GrapheneJson[] | { [key: string]: GrapheneJson };

export type Unsubscribe = () => void;

/** The page bridge Graphene installs as `globalThis.grapheneBridge`. */
export interface GrapheneBridge {
    on<T = any>(channel: string, listener: (payload: T) => void): Unsubscribe;
    off(channel: string, listener: (payload: any) => void): void;
    handle<T = any, R = any>(channel: string, handler: (payload: T) => R | Promise<R>): Unsubscribe;
    isReady(): boolean;
    onReady(listener: () => void): Unsubscribe;
    ready(): Promise<void>;
    emit(channel: string, payload?: unknown): Promise<void>;
    request<R = any>(channel: string, payload?: unknown): Promise<R>;
}

/** `globalThis.grapheneSurface`; also the detail of the window event "graphene:surface". */
export interface GrapheneSurface {
    width: number;
    height: number;
    zoom: number;
    rev: number;
}

/** `globalThis.grapheneEnvironment`; also the detail of the window event "graphene:environment". */
export interface GrapheneEnvironment {
    guiScale: number;
    uiVolume: number;
    locale: string;
}

export interface ListenOptions {
    /** Also call the listener now with the current value, if one is known. */
    immediate?: boolean;
}

export interface SoundOptions {
    /** Default 1. */
    volume?: number;
    /** Default 1. */
    pitch?: number;
}

export interface GrapheneItem {
    /** Item id, for example "minecraft:diamond". */
    id: string;
    /** Default 1. */
    count?: number;
}

/** x/y are CSS pixels of the viewport. */
export type GrapheneTooltip =
    | { kind: "text"; lines: string[]; x: number; y: number }
    | { kind: "item"; item: GrapheneItem; x: number; y: number };

export type EscapeMode = "close" | "page";

export declare function isAvailable(): boolean;
export declare function bridge(): GrapheneBridge;

export declare function on<T = any>(channel: string, listener: (payload: T) => void): Unsubscribe;
export declare function off(channel: string, listener: (payload: any) => void): void;
export declare function handle<T = any, R = any>(channel: string, handler: (payload: T) => R | Promise<R>): Unsubscribe;
export declare function emit(channel: string, payload?: unknown): Promise<void>;
export declare function request<R = any>(channel: string, payload?: unknown): Promise<R>;
export declare function isReady(): boolean;
export declare function onReady(listener: () => void): Unsubscribe;
export declare function ready(): Promise<void>;

export declare function getSurface(): GrapheneSurface | null;
export declare function onSurface(listener: (surface: GrapheneSurface) => void, options?: ListenOptions): Unsubscribe;
export declare function getEnvironment(): GrapheneEnvironment | null;
export declare function onEnvironment(listener: (environment: GrapheneEnvironment) => void, options?: ListenOptions): Unsubscribe;

export declare function playSound(sound: string, options?: SoundOptions): Promise<void>;
export declare function showTooltip(tooltip: GrapheneTooltip | null): Promise<void>;
export declare function showTextTooltip(lines: string[], x: number, y: number): Promise<void>;
export declare function showItemTooltip(item: GrapheneItem, x: number, y: number): Promise<void>;
export declare function hideTooltip(): Promise<void>;
export declare function setEscapeMode(mode: EscapeMode): Promise<void>;

export interface NativeSlotRect {
    x: number;
    y: number;
    left: number;
    top: number;
    right: number;
    bottom: number;
    width: number;
    height: number;
}

export interface NativeSlotMeasurement {
    id: string;
    kind: string;
    payload: unknown;
    render: unknown;
    handoff: unknown;
    attached: boolean;
    connected: boolean;
    visible: boolean;
    intersectionRatio: number | null;
    rect: NativeSlotRect | null;
    /** The clipping ancestors' padding boxes intersected; null when nothing clips the slot. */
    clip: NativeSlotRect | null;
}

export interface NativeSlotViewport {
    width: number;
    height: number;
    offsetLeft: number;
    offsetTop: number;
    pageLeft: number;
    pageTop: number;
    scale: number;
}

export interface NativeSlotFrame {
    version: number;
    pageId: string;
    seq: number;
    reason: string;
    viewport: NativeSlotViewport;
    slots: NativeSlotMeasurement[];
    removed: string[];
}

export interface NativeSlotReset {
    version: number;
    pageId: string;
    seq: number;
    reason: string;
}

export interface NativeSlotOptions {
    /** Default "default". */
    kind?: string;
    payload?: unknown;
    render?: unknown;
    handoff?: unknown;
    /** The element whose box the slot follows; null detaches it. */
    element?: Element | null;
}

export interface NativeSlotRegistration extends NativeSlotOptions {
    id: string;
}

/** Handle returned by `register`; id is null when registration was refused. */
export interface NativeSlot {
    readonly id: string | null;
    attach(element: Element | null): void;
    update(options: NativeSlotOptions | unknown): NativeSlot | null;
    unregister(): boolean;
    flush(reason?: string): NativeSlotFrame | null;
    measureNow(): NativeSlotMeasurement | null;
}

/** The raw `globalThis.grapheneNativeSlots` API. */
export interface GrapheneNativeSlotsApi {
    readonly VERSION: number;
    readonly FRAME_CHANNEL: string;
    readonly RESET_CHANNEL: string;
    readonly POINTER_CHANNEL: string;
    readonly pageId: string;
    register(options: NativeSlotRegistration): NativeSlot;
    /** Options with kind/payload/render/handoff/element update those fields; any other value replaces the payload. */
    update(id: string, options: NativeSlotOptions | unknown): NativeSlot | null;
    unregister(id: string): boolean;
    reset(): NativeSlotReset | null;
    flush(reason?: string): NativeSlotFrame | null;
    measureNow(id: string): NativeSlotMeasurement | null;
}

export declare const nativeSlots: Readonly<{
    isAvailable(): boolean;
    api(): GrapheneNativeSlotsApi;
    version(): number;
    pageId(): string;
    channels(): { frame: string; reset: string; pointer: string };
    register(options: NativeSlotRegistration): NativeSlot;
    update(id: string, options: NativeSlotOptions | unknown): NativeSlot | null;
    unregister(id: string): boolean;
    reset(): NativeSlotReset | null;
    flush(reason?: string): NativeSlotFrame | null;
    measureNow(id: string): NativeSlotMeasurement | null;
}>;

declare global {
    // eslint-disable-next-line no-var
    var grapheneBridge: GrapheneBridge | undefined;
    // eslint-disable-next-line no-var
    var grapheneSurface: GrapheneSurface | undefined;
    // eslint-disable-next-line no-var
    var grapheneEnvironment: GrapheneEnvironment | undefined;
    // eslint-disable-next-line no-var
    var grapheneNativeSlots: GrapheneNativeSlotsApi | undefined;

    interface WindowEventMap {
        "graphene:surface": CustomEvent<GrapheneSurface>;
        "graphene:environment": CustomEvent<GrapheneEnvironment>;
    }
}
