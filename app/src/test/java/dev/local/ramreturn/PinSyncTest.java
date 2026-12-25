package dev.local.ramreturn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Pure JVM regression tests for the two post-thaw refresh opportunities. */
public final class PinSyncTest {
    private static final String A = "org.a 10001 100";
    private static final String A_NEW = "org.a 10001 200";
    private static final String B = "org.b 10002 150";

    private static void batch(Set<String> actual, String... rows) {
        Set<String> expected = new HashSet<>(Arrays.asList(rows));
        assertEquals(expected, actual);
    }

    @Test
    public void homeAndDelayedBatchesCanBeDrainedInEitherOrder() {
        PinSync sync = new PinSync();
        batch(sync.delayed());
        batch(sync.home());
        sync.thaw(A, true);
        batch(sync.delayed(), A);
        batch(sync.delayed());
        batch(sync.home(), A);
        batch(sync.home());

        // A fast trip home may precede the delayed callback.
        sync.thaw(B, true);
        batch(sync.home(), B);
        batch(sync.home());
        batch(sync.delayed(), B);
        batch(sync.delayed());
    }

    @Test
    public void refreezingCancelsOnlyOutstandingWorkForThatRow() {
        PinSync sync = new PinSync();
        sync.thaw(A, true);
        sync.thaw(B, true);
        sync.frozen(A);
        sync.frozen(A);
        batch(sync.delayed(), B);
        batch(sync.home(), B);

        sync.thaw(A, true);
        batch(sync.delayed(), A);
        sync.frozen(A);
        batch(sync.home());
        sync.thaw(A, true);
        batch(sync.home(), A);
        sync.frozen(A);
        batch(sync.delayed());
    }

    @Test
    public void deduplicationAndCancellationAreScopedToOneInstallation() {
        PinSync sync = new PinSync();
        sync.thaw(A, true);
        sync.thaw(A, true);
        sync.thaw(A_NEW, true);
        sync.thaw(B, false);
        sync.thaw(B, false);
        Set<String> first = sync.delayed();
        batch(first, A, A_NEW, B);
        batch(sync.home(), A, A_NEW);

        sync.thaw(A, true);
        sync.thaw(A_NEW, true);
        sync.frozen(A);
        batch(sync.delayed(), A_NEW);
        batch(sync.home(), A_NEW);
        batch(first, A, A_NEW, B); // A drained batch must not alias either queue.

        sync.thaw(A, true);
        sync.thaw(A, false);
        sync.thaw(B, false);
        sync.thaw(B, true);
        batch(sync.delayed(), A, B);
        batch(sync.home(), B);
    }

    @Test
    public void upgradeRepaintsOnlyOldFrozenIconsOnce() {
        String frozenFormat = PinSync.formatKey(true);
        String colorFormat = PinSync.formatKey(false);
        assertTrue(PinSync.repaint(true, true, true, "colorSync".equals(frozenFormat), false));
        assertFalse(PinSync.repaint(false, true, false, "colorSync".equals(colorFormat), false));
        assertFalse(PinSync.repaint(true, true, true, "grayOnly".equals(frozenFormat), false));
    }

    @Test
    public void repaintCoversEveryCombinationOfStateFormatAndForce() {
        // Only an unchanged pin in the current format may skip a normal refresh.
        for (int i = 0; i < 32; i++) {
            boolean frozen = (i & 16) != 0, hasState = (i & 8) != 0;
            boolean savedFrozen = (i & 4) != 0, currentFormat = (i & 2) != 0;
            boolean forced = (i & 1) != 0;
            boolean skip = hasState && !forced && currentFormat && frozen == savedFrozen;
            boolean actual = PinSync.repaint(frozen, hasState, savedFrozen, currentFormat, forced);
            String condition =
                    "frozen="
                            + frozen
                            + ", hasState="
                            + hasState
                            + ", savedFrozen="
                            + savedFrozen
                            + ", currentFormat="
                            + currentFormat
                            + ", forced="
                            + forced;
            assertEquals(condition, !skip, actual);
        }
    }
}
