package dev.local.ramreturn;

import static org.junit.Assert.assertEquals;

import android.app.Activity;
import android.content.Context;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** A fresh activity and a distinct application context for service requests. */
final class IconFixture extends Activity {
    final Context service = new Context();
    final Set<String> pins = rows();
    final Set<String> invalid = rows();
    final Set<String> frozen = rows();
    final Set<String> reject = rows();
    final Set<String> selected;
    final List<String> requests = new ArrayList<>();
    boolean supported = true;
    boolean online = true;
    boolean active = true;
    boolean failRead;

    IconFixture(String... selectedRows) {
        Control.current = this;
        selected = rows(selectedRows);
        SystemClock.advance(60_000);
    }

    static Set<String> rows(String... values) {
        return new LinkedHashSet<>(Arrays.asList(values));
    }

    @Override
    public Context getApplicationContext() {
        return service;
    }

    void supply(String row, boolean ready) {
        assertEquals("Readiness for " + row, ready, IconJobs.supply(service, row));
    }

    void pin(String row) {
        pins.add(GrayPin.id(row));
        IconJobs.confirm(service, row);
    }

    void sent(String... expected) {
        assertEquals(Arrays.asList(expected), requests);
    }
}
