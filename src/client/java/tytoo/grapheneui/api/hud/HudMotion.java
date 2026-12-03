package tytoo.grapheneui.api.hud;

import net.minecraft.client.Minecraft;

import java.util.function.LongSupplier;

/** The set's two animations. They stand still when the game's distortion effects are turned off. */
public final class HudMotion {
    private static final long PULSE_STEP = 250_000_000L;
    private static final double[] PULSE = {1.0D, 0.675D, 0.35D, 0.675D};
    private static final long TYPING = 1_200_000_000L;
    private static final long TYPING_DELAY = 300_000_000L;
    private static final double TYPING_DIM = 0.25D;
    private static volatile LongSupplier clock = System::nanoTime;

    private HudMotion() {
    }

    /** Nanoseconds that animations run by. */
    public static long now() {
        return clock.getAsLong();
    }

    /** Sets the time animations run by; null is real time. For GameTests. */
    public static void clockForTests(LongSupplier value) {
        clock = value == null ? System::nanoTime : value;
    }

    /** Vanilla has no reduced motion setting of its own; its distortion effects at 0 are the nearest. */
    public static boolean reduced() {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.options != null && client.options.screenEffectScale().get() <= 0.0D;
    }

    /** The opacity of a pulsing square: a second in four steps. */
    public static double pulse() {
        return reduced() ? 1.0D : pulseAt(now());
    }

    /** The opacity of one of the three typing squares, counted from 0. */
    public static double typing(int square) {
        return reduced() ? 1.0D : typingAt(now(), square);
    }

    static double pulseAt(long nanos) {
        return PULSE[(int) Math.floorMod(nanos / PULSE_STEP, (long) PULSE.length)];
    }

    static double typingAt(long nanos, int square) {
        return Math.floorMod(nanos - square * TYPING_DELAY, TYPING) < TYPING * 33 / 100 ? TYPING_DIM : 1.0D;
    }
}
