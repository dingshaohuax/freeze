package dev.local.ramreturn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Installation timestamps and elapsed sample times use separate clocks. */
public final class PolicyTest {
    private static final long ACTIVATED = 10000;
    private static final String A = "org.a 10001 100";
    private static final String B = "org.b 10002 200";
    private static final String C = "org.c 10003 300";
    private static final String FRESH = "org.new 10004 10001";
    private static final String REINSTALL = "org.a 10001 10002";

    private final Policy policy = new Policy();
    private Set<String> rows = set(A);
    private final Set<String> white = set();
    private final Set<String> frozen = set();
    private Set<String> cards = set();
    private Set<String> top = set("org.home");

    private static Set<String> set(String... values) {
        return new LinkedHashSet<>(Arrays.asList(values));
    }

    private void sample(long elapsed, String... expected) {
        List<String> actual = policy.evaluate(rows, white, frozen, cards, top, elapsed);
        String message = "At " + elapsed + " ms";
        assertEquals(message, set(expected), new HashSet<>(actual));
        assertEquals(message + " (including duplicates)", expected.length, actual.size());
    }

    @Test
    public void missedOldInstallRejectsTheEntireBatch() {
        Set<String> approved = set(A);
        assertTrue(Policy.admit(approved, set(A), ACTIVATED));
        assertFalse(Policy.admit(approved, set(A, FRESH, B), ACTIVATED));
        assertEquals(set(A), approved);
    }

    @Test
    public void admissionRejectsEqualAndMalformedInstallTimes() {
        Set<String> approved = set(A);
        assertFalse(Policy.admit(approved, set("org.edge 10005 10000"), ACTIVATED));
        assertFalse(Policy.admit(approved, set("org.bad 10006 unknown"), ACTIVATED));
        assertFalse(Policy.admit(approved, set("unknown"), ACTIVATED));
        assertEquals(set(A), approved);
    }

    @Test
    public void admissionRemembersApprovedInstallsAndChecksNewIdentities() {
        Set<String> approved = set(A);
        assertTrue(Policy.admit(approved, set(A, FRESH), ACTIVATED));
        assertEquals(set(A, FRESH), approved);
        assertTrue(Policy.admit(approved, set(FRESH), ACTIVATED));
        assertTrue(approved.contains(A));
        assertFalse(Policy.admit(approved, set("org.a 10020 100"), ACTIVATED));
        assertTrue(Policy.admit(approved, set(REINSTALL), ACTIVATED));
    }

    @Test
    public void secondSampleMustConfirmAbsenceForAtLeast390Millis() {
        sample(100);
        assertTrue(policy.confirming());
        sample(489);
        sample(490, A);
        frozen.add(A);
        sample(900);
        assertFalse(policy.confirming());
    }

    @Test
    public void exemptAndFrozenRowsCannotKeepPendingWork() {
        rows = set(A, B, C);
        white.add(A);
        frozen.add(B);
        sample(0);
        sample(500, C);
        white.add(C);
        sample(1200);
        assertFalse(policy.confirming());
        sample(5000);
        white.remove(C);
        sample(5001);
        sample(5391, C);
    }

    @Test
    public void lastCardAndForegroundProtectEachPackageIndependently() {
        rows = set(A, B, C);
        // RecentReader collapses multiple cards for a package into one set entry.
        cards = set("org.a", "org.a", "org.b");
        top = set("org.c", "org.home");
        sample(0);
        cards = set("org.a", "org.b");
        sample(900);
        assertFalse(policy.confirming());
        cards.remove("org.b");
        sample(1100);
        cards.remove("org.a");
        sample(1490, B);
        frozen.add(B);
        sample(1879);
        sample(1880, A);
    }

    @Test
    public void reappearingCardOrForegroundCancelsPriorConfirmation() {
        sample(0);
        cards.add("org.a");
        sample(500);
        cards.clear();
        sample(1000);
        top.add("org.a");
        sample(1500);
        top.remove("org.a");
        sample(2000);
        sample(2390, A);
    }

    @Test
    public void missingCardsInvalidatePriorSample() {
        sample(0);
        cards = null;
        assertConfirmationRestarts();
    }

    @Test
    public void missingForegroundInvalidatesPriorSample() {
        sample(0);
        top = null;
        assertConfirmationRestarts();
    }

    @Test
    public void emptyForegroundInvalidatesPriorSample() {
        sample(0);
        top.clear();
        assertConfirmationRestarts();
    }

    private void assertConfirmationRestarts() {
        sample(500);
        assertFalse(policy.confirming());
        cards = set();
        top = set("org.home");
        sample(1000);
        sample(1390, A);
    }

    @Test
    public void reinstallResetClockRollbackAndRemovalDiscardOldDeadlines() {
        sample(0);
        rows = set(REINSTALL);
        sample(500);
        policy.reset();
        assertFalse(policy.confirming());
        sample(1000);
        sample(900);
        sample(1289);
        sample(1290, REINSTALL);
        rows.clear();
        sample(1500);
        rows.add(REINSTALL);
        sample(2000);
    }
}
