package tytoo.grapheneui.internal.cef;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The frame of a load event, for use after CEF's callback. CEF frees the frame it hands to a load callback the moment
 * that callback returns: used later from another thread it answers "not the main frame", or takes the game down when
 * the two meet. This one keeps what the callback knew, and looks the live frame up for everything else.
 */
final class GrapheneLoadedFrame implements CefFrame {
    private final CefBrowser browser;
    private final String identifier;
    private final String url;
    private final String name;
    private final boolean main;

    private GrapheneLoadedFrame(CefBrowser browser, CefFrame frame) {
        this.browser = Objects.requireNonNull(browser, "browser");
        this.identifier = frame.getIdentifier();
        this.url = frame.getURL();
        this.name = frame.getName();
        this.main = frame.isMain();
    }

    /**
     * Must run inside the CEF callback that received {@code frame}.
     */
    static CefFrame of(CefBrowser browser, CefFrame frame) {
        return frame == null ? null : new GrapheneLoadedFrame(browser, frame);
    }

    @Override
    public void dispose() {
        // Holds nothing native.
    }

    @Override
    public String getIdentifier() {
        return identifier;
    }

    @Override
    public String getURL() {
        return url;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public boolean isMain() {
        return main;
    }

    @Override
    public boolean isValid() {
        return ask(CefFrame::isValid, false);
    }

    @Override
    public boolean isFocused() {
        return ask(CefFrame::isFocused, false);
    }

    @Override
    public CefFrame getParent() {
        return ask(CefFrame::getParent, null);
    }

    @Override
    public void executeJavaScript(String code, String url, int line) {
        tell(frame -> frame.executeJavaScript(code, url, line));
    }

    @Override
    public void undo() {
        tell(CefFrame::undo);
    }

    @Override
    public void redo() {
        tell(CefFrame::redo);
    }

    @Override
    public void cut() {
        tell(CefFrame::cut);
    }

    @Override
    public void copy() {
        tell(CefFrame::copy);
    }

    @Override
    public void paste() {
        tell(CefFrame::paste);
    }

    @Override
    public void selectAll() {
        tell(CefFrame::selectAll);
    }

    private void tell(Consumer<CefFrame> action) {
        ask(frame -> {
            action.accept(frame);
            return null;
        }, null);
    }

    private <T> T ask(Function<CefFrame, T> question, T gone) {
        CefFrame frame = identifier == null ? null : browser.getFrameByIdentifier(identifier);
        if (frame == null) {
            return gone;
        }

        try {
            return question.apply(frame);
        } finally {
            frame.dispose();
        }
    }
}
