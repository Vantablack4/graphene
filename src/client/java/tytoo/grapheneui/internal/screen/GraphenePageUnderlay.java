package tytoo.grapheneui.internal.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import tytoo.grapheneui.internal.browser.GraphenePremultipliedBlit;
import tytoo.grapheneui.api.surface.BrowserSurface;
import tytoo.grapheneui.api.surface.BrowserSurfaceTextureFrame;
import tytoo.grapheneui.api.widget.GrapheneWebViewWidget;

import java.util.concurrent.TimeUnit;

/**
 * The outgoing page of a hand-off, kept open after its screen went down so its last texture can be drawn under the
 * incoming page until that page has painted. Closed once the incoming page shows content, after a time limit, or
 * when the incoming screen goes away first.
 */
public final class GraphenePageUnderlay {
    static final long LIMIT_NANOS = TimeUnit.MILLISECONDS.toNanos(1500);

    private final GrapheneWebViewWidget outgoing;
    private final long createdAtNanos = System.nanoTime();
    private BrowserSurfaceTextureFrame lastFrame;
    private boolean closed;

    public GraphenePageUnderlay(GrapheneWebViewWidget outgoing, BrowserSurfaceTextureFrame lastFrame) {
        this.outgoing = outgoing;
        this.lastFrame = lastFrame;
    }

    /**
     * Draws the outgoing page's last texture where it was drawn, unless the incoming page is already showing.
     *
     * @return {@code false} once the underlay is done and has been closed
     */
    public boolean draw(GuiGraphicsExtractor graphics, BrowserSurface incoming) {
        if (closed) {
            return false;
        }

        boolean incomingShows = incoming != null && incoming.hasVisibleContent();
        if (incomingShows || System.nanoTime() - createdAtNanos >= LIMIT_NANOS) {
            close();
            return false;
        }

        BrowserSurfaceTextureFrame frame = lastFrame;
        if (frame == null) {
            try {
                frame = outgoing.getSurface().prepareTextureFrame();
            } catch (RuntimeException exception) {
                frame = null;
            }

            lastFrame = frame;
        }

        if (frame != null) {
            GraphenePremultipliedBlit.blit(
                    graphics,
                    frame.textureId(),
                    outgoing.getX(),
                    outgoing.getY(),
                    outgoing.getX() + outgoing.getWidth(),
                    outgoing.getY() + outgoing.getHeight(),
                    frame.u0(),
                    frame.u1(),
                    frame.v0(),
                    frame.v1()
            );
        }

        return true;
    }

    public void close() {
        if (closed) {
            return;
        }

        closed = true;
        outgoing.close();
    }
}
