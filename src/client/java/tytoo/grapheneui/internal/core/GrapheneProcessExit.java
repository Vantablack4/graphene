package tytoo.grapheneui.internal.core;

/**
 * Ends the process with the game. Minecraft only returns from {@code main} and, when something still runs 15 seconds
 * later, writes a crash report. JCEF pumps Chromium on AWT's event thread, which is no daemon and never stops where CEF
 * is left to the end of the process.
 */
public final class GrapheneProcessExit {
    private static final long POLL_MILLIS = 20L;

    private GrapheneProcessExit() {
    }

    /** Call on the game's thread while it stops. Threads other than AWT's are waited for: they may be saving something. */
    public static void afterGameThread() {
        Thread gameThread = Thread.currentThread();
        Thread exitThread = new Thread(() -> {
            try {
                gameThread.join();
                while (Thread.getAllStackTraces().keySet().stream()
                        .anyMatch(thread -> holdsProcess(thread.getName(), thread.isDaemon()))) {
                    Thread.sleep(POLL_MILLIS);
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }

            System.exit(0);
        }, "graphene-exit");
        exitThread.setDaemon(true);
        exitThread.start();
    }

    /** The JVM itself waits for the last thread in "DestroyJavaVM". */
    static boolean holdsProcess(String threadName, boolean daemon) {
        return !daemon && !threadName.startsWith("AWT-") && !threadName.equals("DestroyJavaVM");
    }
}
