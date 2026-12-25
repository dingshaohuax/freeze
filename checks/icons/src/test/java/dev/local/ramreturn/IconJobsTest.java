package dev.local.ramreturn;

import static dev.local.ramreturn.IconFixture.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.Handler;
import android.os.SystemClock;

import org.junit.After;
import org.junit.Test;

import java.util.Set;

/**
 * Each service scenario uses distinct installation IDs, since IconJobs remembers declined offers.
 */
public final class IconJobsTest {
    @After
    public void releaseQueue() {
        try {
            Handler.drain();
            assertFalse("Queue must finish", IconJobs.busy());
        } finally {
            IconJobs.stop();
            Control.current = null;
        }
    }

    @Test
    public void repairSnapshotsSelectionAndRechecksPinsBeforeRequesting() {
        IconFixture app = new IconFixture();
        app.pin("a");
        app.invalid.add("bad");
        Set<String> selection = rows("a", "b", "bad", "c");
        IconJobs.repair(app, selection);
        selection.add("outside");
        IconJobs.repair(app, rows("outside"));
        app.pin("b");
        Handler.tick();
        Handler.tick();
        Handler.tick();
        app.sent("c");

        IconJobs.confirm(app, "c");
        Handler.tick();
        assertTrue(IconJobs.busy());
        app.sent("c");
        app.pin("c");
        Handler.drain();
        app.sent("c");
        assertEquals(rows("a", "b", "c"), Freeze.links(app));
    }

    @Test
    public void existingPinsOnlyNeedLinks() {
        IconFixture app = new IconFixture();
        app.pin("a");
        app.pin("b");
        IconJobs.repair(app, rows("a", "b"));
        assertFalse(IconJobs.busy());
        app.sent();
        assertEquals(rows("a", "b"), Freeze.links(app));
    }

    @Test
    public void manualSkipAndLateCallbackCannotConfirmNextRow() {
        IconFixture app = new IconFixture();
        app.focus = false;
        app.reject.add("b");
        IconJobs.repair(app, rows("a", "b", "c"));
        Handler.tick();
        app.sent();
        app.focus = true;
        Handler.tick();
        app.sent("a");
        IconJobs.skip();
        Handler.tick();
        Handler.tick();
        app.sent("a", "b", "c");
        IconJobs.confirm(app, "a");
        Handler.tick();
        assertTrue(IconJobs.busy());
        app.pin("c");
        Handler.drain();
        assertEquals(rows("pin-c"), app.pins);
        app.sent("a", "b", "c");
    }

    @Test
    public void stopCancelsPendingWorkDespiteLateConfirmation() {
        IconFixture app = new IconFixture();
        IconJobs.repair(app, rows("a", "b"));
        Handler.tick();
        IconJobs.stop();
        IconJobs.confirm(app, "a");
        Handler.drain();
        app.sent("a");
    }

    @Test
    public void manualQueueAdvancesAfterLauncherTimeout() {
        IconFixture app = new IconFixture();
        IconJobs.repair(app, rows("a", "b"));
        Handler.drain();
        app.sent("a", "b");
        assertTrue(app.pins.isEmpty());
    }

    @Test
    public void repairDoesNotThawFrozenApp() {
        IconFixture app = new IconFixture();
        app.frozen.add("held");
        IconJobs.repair(app, rows("held", "live"));
        Handler.tick();
        app.sent("held");
        app.pin("held");
        Handler.tick();
        Handler.tick();
        app.sent("held", "live");
        app.pin("live");
        Handler.drain();
        assertEquals(rows("held"), app.frozen);
        assertEquals(rows("held", "live"), Freeze.links(app));
    }

    @Test
    public void unsupportedLauncherGetsNoRequests() {
        IconFixture app = new IconFixture();
        app.supported = false;
        IconJobs.repair(app, rows("unsupported"));
        Handler.drain();
        app.sent();
    }

    @Test
    public void destroyedActivityGetsNoRequests() {
        IconFixture app = new IconFixture();
        app.destroyed = true;
        IconJobs.repair(app, rows("gone"));
        Handler.drain();
        app.sent();
    }

    @Test
    public void serviceSerializesRequestsAndWaitsForVisiblePins() {
        IconFixture app = new IconFixture("s1", "s2");
        app.supply("s1", false);
        app.supply("s1", false);
        app.supply("s2", false);
        app.sent();
        Handler.tick();
        app.sent("s1");
        app.supply("s1", false);
        IconJobs.confirm(app.service, "s1");
        Handler.tick();
        app.sent("s1");
        app.supply("s1", false);
        app.pin("s1");
        Handler.tick();
        app.supply("s1", true);
        Handler.tick();
        app.sent("s1", "s2");
        app.pin("s2");
        Handler.drain();
        app.supply("s2", true);
        app.sent("s1", "s2");
    }

    @Test
    public void serviceReconnectsExistingPin() {
        IconFixture app = new IconFixture("existing");
        app.pin("existing");
        app.supply("existing", true);
        assertEquals(rows("existing"), Freeze.links(app));
        Handler.drain();
        app.sent();
    }

    @Test
    public void serviceChecksEligibilityAndRechecksSelectionAfterEnqueue() {
        IconFixture app =
                new IconFixture("changed", "locked", "asleep", "disabled", "unknown", "queued");
        app.supply("other", false);
        app.online = false;
        app.supply("changed", false);
        app.online = true;
        app.service.lock.locked = true;
        app.supply("locked", false);
        app.service.lock.locked = false;
        app.service.power.interactive = false;
        app.supply("asleep", false);
        app.service.power.interactive = true;
        app.active = false;
        app.supply("disabled", false);
        app.active = true;
        app.invalid.add("unknown");
        app.supply("unknown", false);
        assertFalse(IconJobs.busy());
        app.supply("queued", false);
        app.selected.clear();
        Handler.drain();
        app.sent();
        assertTrue(Freeze.links(app).isEmpty());
    }

    @Test
    public void serviceStopsBeforeHandoff() {
        IconFixture app = new IconFixture("stopped");
        app.supply("stopped", false);
        app.online = false;
        Handler.drain();
        app.sent();
    }

    @Test
    public void deviceLocksBeforeHandoff() {
        IconFixture app = new IconFixture("sleep");
        app.supply("sleep", false);
        app.service.lock.locked = true;
        Handler.drain();
        app.sent();
    }

    @Test
    public void manualRepairOwnsQueueUntilDone() {
        IconFixture app = new IconFixture("parallel");
        IconJobs.repair(app, rows("manual"));
        app.supply("parallel", false);
        Handler.tick();
        app.pin("manual");
        Handler.drain();
        app.sent("manual");
    }

    @Test
    public void timeoutSuppressesAutomaticOffersButManualRepairCanRetry() {
        IconFixture app = new IconFixture("timeout", "next");
        app.supply("timeout", false);
        app.supply("next", false);
        Handler.drain();
        app.sent("timeout");
        app.supply("timeout", false);
        app.supply("next", false);
        SystemClock.advance(60_000);
        app.supply("timeout", false);
        assertFalse(IconJobs.busy());
        IconJobs.repair(app, rows("timeout"));
        Handler.tick();
        app.sent("timeout", "timeout");
        app.pin("timeout");
        Handler.drain();
        app.supply("timeout", true);
    }

    @Test
    public void rejectionDoesNotCauseRepeatedServicePrompts() {
        IconFixture app = new IconFixture("rejected");
        app.reject.add("rejected");
        app.supply("rejected", false);
        Handler.drain();
        SystemClock.advance(60_000);
        app.supply("rejected", false);
        Handler.drain();
        app.sent("rejected");
    }

    @Test
    public void linkWriteFailureBlocksSupplyEvenAfterPinAppears() {
        IconFixture app = new IconFixture("persist");
        app.service.prefs.writable = false;
        app.supply("persist", false);
        Handler.drain();
        app.pin("persist");
        app.supply("persist", false);
        Handler.drain();
        app.sent();
        assertTrue(Freeze.links(app).isEmpty());
    }

    @Test
    public void failedLauncherReadDoesNotPrompt() {
        IconFixture app = new IconFixture("read");
        app.failRead = true;
        app.supply("read", false);
        Handler.drain();
        app.sent();
    }

    @Test
    public void pinAppearingBeforeServiceHandoffIsNotDuplicated() {
        IconFixture app = new IconFixture("before");
        app.supply("before", false);
        app.pin("before");
        Handler.drain();
        app.supply("before", true);
        app.sent();
    }

    @Test
    public void serviceCanRestoreFrozenPinWithoutThawing() {
        IconFixture app = new IconFixture("frozen");
        app.frozen.add("frozen");
        app.supply("frozen", false);
        Handler.tick();
        app.sent("frozen");
        app.pin("frozen");
        Handler.drain();
        app.supply("frozen", true);
        assertEquals(rows("frozen"), app.frozen);
    }
}
