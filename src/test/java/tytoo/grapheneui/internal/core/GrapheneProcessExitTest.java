package tytoo.grapheneui.internal.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GrapheneProcessExitTest {
    @Test
    void onlyAwtDoesNotHoldTheProcess() {
        assertFalse(GrapheneProcessExit.holdsProcess("AWT-EventQueue-0", false));
        assertFalse(GrapheneProcessExit.holdsProcess("AWT-Shutdown", false));
        assertFalse(GrapheneProcessExit.holdsProcess("DestroyJavaVM", false));
        assertFalse(GrapheneProcessExit.holdsProcess("graphene-cef-startup", true));
    }

    @Test
    void aThreadThatMayStillSaveIsWaitedFor() {
        assertTrue(GrapheneProcessExit.holdsProcess("Server thread", false));
        assertTrue(GrapheneProcessExit.holdsProcess("IO-Worker-1", false));
    }
}
