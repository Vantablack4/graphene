// Types for graphene-bridge-mock.js.

import type { GrapheneEnvironment, GrapheneSurface } from "./graphene-bridge";

export declare const MOCK_VERSION: "1.0.0";

export interface GrapheneMockEntry {
    channel: string;
    payload: unknown;
    time: number;
}

export type GrapheneMockResponder = (payload: any) => unknown | Promise<unknown>;

export interface GrapheneMockOptions {
    /** Answers for `request(channel, payload)`, by channel. A request with no responder rejects. */
    responders?: Record<string, GrapheneMockResponder>;
    /** Initial surface; width/height default to the window and follow resizes unless set here. */
    surface?: Partial<GrapheneSurface>;
    /** Initial environment; defaults guiScale 2, uiVolume 1, locale "en_us". */
    environment?: Partial<GrapheneEnvironment>;
    /** Start ready (default true). With false, call `setReady()`. */
    ready?: boolean;
    /** Install grapheneNativeSlots too (default true). */
    nativeSlots?: boolean;
    /** Keep the surface size in step with window resizes (default true unless surface.width is given). */
    trackResize?: boolean;
    /** Log emits and requests with console.debug. */
    log?: boolean;
    /** Replace an existing grapheneBridge. */
    force?: boolean;
}

export interface GrapheneMockController {
    readonly emits: GrapheneMockEntry[];
    readonly requests: GrapheneMockEntry[];
    emitsOn(channel: string): GrapheneMockEntry[];
    setResponder(channel: string, responder: GrapheneMockResponder | null): void;
    send(channel: string, payload?: unknown): void;
    invoke<R = any>(channel: string, payload?: unknown): Promise<R>;
    setReady(): void;
    setSurface(partial: Partial<GrapheneSurface>): GrapheneSurface;
    setEnvironment(partial: Partial<GrapheneEnvironment>): GrapheneEnvironment;
    clear(): void;
    uninstall(): void;
}

/** Returns null when a bridge already exists and `force` is not set. */
export declare function installGrapheneMock(options?: GrapheneMockOptions): GrapheneMockController | null;
