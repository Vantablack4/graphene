package tytoo.grapheneui.internal.mc;

public final class McWindowScale {
    private McWindowScale() {
    }

    public static double getScaleX() {
        return McClient.windowWidth() / (double) McClient.guiScaledWidth();
    }

    /** The window pixels per GUI pixel: the GUI Scale in effect. */
    public static double guiScale() {
        return McClient.mc().getWindow().getGuiScale();
    }

    public static double getScaleY() {
        return McClient.windowHeight() / (double) McClient.guiScaledHeight();
    }
}
