package tytoo.grapheneui.internal.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.bridge.GrapheneBridgeSubscription;
import tytoo.grapheneui.api.widget.GrapheneWebViewWidget;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * One screen opened over a page screen without a blank frame: the incoming screen is built off screen at the
 * window's size while the outgoing page stays up, its page is driven every tick, and it goes up once its page is
 * ready (bridge ready or first visible content), or after {@link #WAIT_NANOS} at the latest.
 *
 * <p>An incoming screen goes up only while it is still wanted: the outgoing screen is still on screen, in the same
 * connection, and no newer hand-off has begun since. Otherwise it is discarded with its pages, never shown.</p>
 */
public final class GraphenePageHandoff {
    static final long WAIT_NANOS = TimeUnit.MILLISECONDS.toNanos(1500);
    private static GraphenePageHandoff latest;

    private final Minecraft minecraft;
    private final Screen outgoing;
    private final Screen incoming;
    private final Runnable swap;
    private final Object session;
    private final long startedAtNanos = System.nanoTime();
    private final List<GrapheneWebViewWidget> incomingViews = new ArrayList<>();
    private final List<GrapheneBridgeSubscription> subscriptions = new ArrayList<>();
    private volatile boolean bridgeReady;
    private boolean done;

    private GraphenePageHandoff(Minecraft minecraft, Screen outgoing, Screen incoming, Runnable swap) {
        this.minecraft = Objects.requireNonNull(minecraft, "minecraft");
        this.outgoing = Objects.requireNonNull(outgoing, "outgoing");
        this.incoming = Objects.requireNonNull(incoming, "incoming");
        this.swap = Objects.requireNonNull(swap, "swap");
        this.session = minecraft.getConnection();
    }

    /**
     * Client thread. Starts building {@code incoming} off screen; {@code swap} puts it up later, once.
     */
    public static GraphenePageHandoff begin(Minecraft minecraft, Screen outgoing, Screen incoming, Runnable swap) {
        GraphenePageHandoff handoff = new GraphenePageHandoff(minecraft, outgoing, incoming, swap);
        GraphenePageHandoff before = latest;
        latest = handoff;
        if (before != null) {
            before.cancel();
        }

        handoff.start();
        return handoff;
    }

    /**
     * Cancels the hand-off under way, if any, discarding its incoming screen.
     */
    public static void cancelPending() {
        GraphenePageHandoff pending = latest;
        if (pending != null) {
            pending.cancel();
        }
    }

    public boolean isDone() {
        return done;
    }

    private void start() {
        incoming.init(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
        if (incoming instanceof GrapheneScreenBridge screenBridge) {
            incomingViews.addAll(screenBridge.graphene$webViewWidgets());
        }

        if (incomingViews.isEmpty()) {
            go();
            return;
        }

        for (GrapheneWebViewWidget view : incomingViews) {
            subscriptions.add(view.bridge().onReady(() -> {
                bridgeReady = true;
                minecraft.execute(this::poll);
            }));
        }

        poll();
    }

    /**
     * Client thread: drives the incoming pages and puts the incoming screen up once it is ready or the wait is over.
     * The outgoing screen calls this every tick while the hand-off is pending; a ready bridge calls it at once.
     */
    public void poll() {
        if (done) {
            return;
        }

        if (!wanted()) {
            cancel();
            return;
        }

        boolean ready = bridgeReady;
        for (GrapheneWebViewWidget view : List.copyOf(incomingViews)) {
            try {
                view.getSurface().prepareTextureFrame();
                ready |= view.getSurface().hasVisibleContent();
            } catch (RuntimeException closed) {
                incomingViews.remove(view);
            }
        }

        if (ready || System.nanoTime() - startedAtNanos >= WAIT_NANOS) {
            go();
        }
    }

    private boolean wanted() {
        return latest == this && minecraft.gui.screen() == outgoing && minecraft.getConnection() == session;
    }

    private void go() {
        if (done) {
            return;
        }

        if (!wanted()) {
            cancel();
            return;
        }

        finish();
        swap.run();
    }

    /**
     * Client thread: the incoming screen will not go up; its pages are closed.
     */
    public void cancel() {
        if (done) {
            return;
        }

        finish();
        if (incoming instanceof GrapheneScreenBridge screenBridge) {
            for (GrapheneWebViewWidget view : List.copyOf(screenBridge.graphene$webViewWidgets())) {
                view.close();
            }
        }

        GrapheneCore.closeOwnedSurfaces(incoming);
    }

    private void finish() {
        done = true;
        if (latest == this) {
            latest = null;
        }

        for (GrapheneBridgeSubscription subscription : subscriptions) {
            subscription.unsubscribe();
        }

        subscriptions.clear();
    }
}
