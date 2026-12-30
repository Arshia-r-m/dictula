package io.github.arshia_r_m.dictula;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** One tap closes the shade and starts listening. */
public final class DictateTile extends TileService {
    @Override public void onTileAdded() { remember(true); }
    @Override public void onTileRemoved() { remember(false); }

    private void remember(boolean added) { getSharedPreferences("bubble", 0).edit().putBoolean("tile", added).apply(); }

    @Override public void onStartListening() {
        remember(true);
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = Recorder.current != null && Recorder.current.state == Recorder.State.LISTENING;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }

    @Override public void onClick() {
        if (isLocked()) unlockAndRun(this::open); else open();
    }

    @SuppressWarnings("deprecation")
    private void open() {
        Intent i = new Intent(this, SheetActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE));
        else startActivityAndCollapse(i);
    }
}
