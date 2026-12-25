package dev.local.ramreturn;

import android.app.*;
import android.os.Bundle;

public final class ThawActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String row = getIntent().getStringExtra("row");
        if (!Freeze.allowedLink(this, row)) {
            Freeze.say(this, "此入口已失效");
            finish();
            return;
        }
        Freeze.open(this, row);
    }

    @Override
    protected void onStop() {
        super.onStop();
        finish();
    }
}
