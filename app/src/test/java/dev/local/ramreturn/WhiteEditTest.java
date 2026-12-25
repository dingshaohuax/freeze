package dev.local.ramreturn;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

public final class WhiteEditTest {
    private static final String A = "org.a 10001 100";
    private static final String A_OLD = "org.a 10007 50";
    private static final String A_NEW = "org.a 10001 200";
    private static final String B = "org.b 10002 102";
    private static final String C = "org.c 10003 103";
    private static final String HISTORY = "org.absent 10004 104";
    private static final String NEW = "org.new 10005 105";

    private static Set<String> set(String... rows) {
        return new LinkedHashSet<>(Arrays.asList(rows));
    }

    @Test
    public void filteredEditsCountOnlyNetChangesAndUndoPreservesOthers() {
        WhiteEdit draft = new WhiteEdit(set(A, C, HISTORY), set(A, B, C));
        assertEquals(set(A, C), draft.pending());
        assertFalse(draft.has(HISTORY));
        draft.setAll(Arrays.asList(B, B, NEW), true);
        assertEquals(1, draft.added());
        assertEquals(0, draft.removed());
        assertEquals(set(A, B, C), draft.pending());
        draft.setAll(set(A), false);
        assertEquals(set(B, C), draft.pending());
        assertEquals(1, draft.added());
        assertEquals(1, draft.removed());
        draft.setAll(set(), false);
        assertEquals(set(B, C, HISTORY), draft.commit(set(A, C, HISTORY), set(A, B, C)));
        draft.set(B, false);
        draft.set(A, true);
        assertEquals(0, draft.added());
        assertEquals(0, draft.removed());
        assertEquals(set(A, C), draft.pending());
        // Reverted changes must not overwrite another editor's decisions.
        assertEquals(set(B, C, NEW), draft.commit(set(B, C, NEW), set(B, C, NEW)));
    }

    @Test
    public void commitMergesOnlyTouchedRowsIntoLatestWhitelist() {
        WhiteEdit draft = new WhiteEdit(set(A, C), set(A, B, C));
        draft.set(A, false);
        draft.set(B, true);
        Set<String> latest = set(A, NEW, HISTORY); // C removed and NEW added independently.
        Set<String> merged = draft.commit(latest, set(A, B, NEW));
        assertEquals(set(B, NEW, HISTORY), merged);
        assertEquals(set(A, NEW, HISTORY), latest);
        assertEquals(merged, draft.commit(merged, set(A, B, NEW)));
        assertEquals(set(B, C), draft.commit(set(A, C), set(A, B, C)));
    }

    @Test
    public void commitRejectsMissingReinstalledOrAmbiguousTargets() {
        WhiteEdit add = new WhiteEdit(set(), set(A, B));
        add.set(A, true);
        assertNull(add.commit(set(), set(B)));
        assertNull(add.commit(set(), set(A_NEW, B)));
        assertNull(add.commit(set(), set("org.a 10099 100", B)));
        assertNull(add.commit(set(), set(A_NEW, A, B)));
        assertEquals(set(A), add.commit(set(), set(A, B)));
        WhiteEdit remove = new WhiteEdit(set(A), set(A, B));
        remove.set(A, false);
        remove.set(B, true);
        assertNull(remove.commit(set(A), set(B)));
        assertNull(remove.commit(set(A_NEW), set(A_NEW, B)));
        assertNull(remove.commit(set(A), null));
        assertNull(remove.commit(null, set(A, B)));
    }

    @Test
    public void duplicateRowsCollapseAndHistoricalMembershipFollowsPackage() {
        WhiteEdit draft = new WhiteEdit(set(A_OLD, HISTORY), Arrays.asList(A, A, B));
        assertTrue(draft.has(A));
        assertFalse(draft.has(A_OLD));
        assertEquals(set(A), draft.pending());
        draft.set(A_OLD, false);
        draft.set(A_NEW, false);
        assertEquals(0, draft.removed());
        assertEquals(set(A, HISTORY), draft.commit(set(A_OLD, A, HISTORY), Arrays.asList(A, B, A)));
        draft.setAll(Arrays.asList(A, A), false);
        assertEquals(1, draft.removed());
        assertEquals(set(HISTORY), draft.commit(set(A_OLD, A, HISTORY), set(A, B)));
    }

    @Test
    public void inputsAndReturnedSetsDoNotAliasDraftState() {
        Set<String> baseline = set(A), catalog = set(A, B);
        WhiteEdit draft = new WhiteEdit(baseline, catalog);
        baseline.clear();
        catalog.clear();
        draft.pending().clear();
        assertEquals(set(A), draft.pending());
        draft.setAll(Arrays.asList(null, "broken", A_NEW, "org.b bad 102", B), true);
        assertEquals(set(A, B), draft.pending());
        Set<String> merged = draft.commit(set(A), set(A, B));
        merged.clear();
        assertEquals(set(A, B), draft.commit(set(A), set(A, B)));
    }
}
