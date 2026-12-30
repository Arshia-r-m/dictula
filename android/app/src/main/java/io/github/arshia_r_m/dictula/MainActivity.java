package io.github.arshia_r_m.dictula;

import android.Manifest;
import android.app.Activity;
import android.app.StatusBarManager;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.widget.Toast;
import java.util.TimeZone;
import org.json.JSONException;
import org.json.JSONObject;

/** The app's screens, which `blood/core/src/screens.blood` lists and `page.blood` draws. This does what Blood orders after a tap. */
public final class MainActivity extends Activity {
    private Stage stage;
    private Recorder trying;
    private boolean resumed;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        behindBars(getWindow());
        stage = new Stage(this, false, this::tap);
        setContentView(stage.view);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, () -> tap("back"));
    }

    /** Lets a window reach under the phone's bars. Blood is told how tall they are and keeps clear of them. */
    @SuppressWarnings("deprecation") static void behindBars(Window w) {
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        else w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @SuppressWarnings("deprecation") @Override public void onBackPressed() { tap("back"); }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        BubbleService.watcher = () -> { if (resumed) draw(); };
        if (Core.wantsBubble()) startBubble();
        draw();
    }

    @Override protected void onPause() {
        resumed = false;
        BubbleService.step(false);
        if (trying != null && trying.state == Recorder.State.LISTENING) { trying.cancel(); trying = null; }
        super.onPause();
    }

    private void startBubble() {
        if (!BubbleService.running && Recorder.allowed() && Settings.canDrawOverlays(this)) BubbleService.start(this);
    }

    private String facts() {
        try {
            long now = System.currentTimeMillis();
            Recorder r = trying;
            RoleManager roles = getSystemService(RoleManager.class);
            return new JSONObject().put("now", now).put("zone", TimeZone.getDefault().getOffset(now)).put("mic", Recorder.allowed())
                    .put("overlay", Settings.canDrawOverlays(this)).put("assistant", roles.isRoleHeld(RoleManager.ROLE_ASSISTANT))
                    .put("tile", getSharedPreferences("bubble", 0).getBoolean("tile", false)).put("running", BubbleService.running)
                    .put("state", Stage.state(r)).put("text", r == null ? "" : r.text).put("lang", r == null ? 0 : r.lang).put("took", r == null ? 0 : r.seconds).put("why", r == null ? 0 : r.why).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private void tap(String act) {
        if (act.isEmpty()) return;
        String order = Core.tap(act, facts());
        draw();
        if (order.startsWith("copy:")) {
            Core.copy(Core.note(Long.parseLong(order.substring(5))));
            Core.feel(true);
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
            return;
        }
        switch (order) {
            case "mic": askMicrophone(); break;
            case "overlay": open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); break;
            case "assistant": open(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)); break;
            case "tile": addTile(); break;
            case "bubble": startBubble(); break;
            case "unbubble": BubbleService.stop(this); break;
            case "dictate": startActivity(new Intent(this, SheetActivity.class)); break;
            case "try":
                if (trying != null && trying.state == Recorder.State.LISTENING) trying.stop();
                else if (trying == null || trying.state != Recorder.State.WORKING) {
                    trying = Recorder.start(() -> { if (resumed) draw(); });
                    stage.follow(trying);
                }
                draw();
                break;
            case "leave": moveTaskToBack(true); break;
            default:
        }
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Open Android's settings to change this.", Toast.LENGTH_LONG).show();
        }
    }

    private void askMicrophone() {
        String[] wants = Build.VERSION.SDK_INT >= 33
                ? new String[] {Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS} : new String[] {Manifest.permission.RECORD_AUDIO};
        requestPermissions(wants, 1);
    }

    @Override public void onRequestPermissionsResult(int code, String[] asked, int[] answers) {
        if (Recorder.allowed()) {
            if (Core.screen() == Core.MIC) tap("triggers");
            else if (Core.wantsBubble() && !Settings.canDrawOverlays(this))
                open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } else if (asked.length > 0 && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            // Android no longer asks after two refusals. Its page for the app is the only way left.
            open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
        draw();
    }

    private void addTile() {
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, "Pull down the shade, tap the pencil and drag Dictate up.", Toast.LENGTH_LONG).show();
            return;
        }
        getSystemService(StatusBarManager.class).requestAddTileService(new ComponentName(this, DictateTile.class), "Dictate",
                Icon.createWithResource(this, R.drawable.ic_mic), getMainExecutor(), result -> {
                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
                        getSharedPreferences("bubble", 0).edit().putBoolean("tile", true).apply();
                    draw();
                });
    }

    private void draw() {
        // It would lie on this page's buttons and take their taps.
        if (resumed) BubbleService.step(Core.screen() == Core.TRIGGERS);
        stage.show(Stage.PAGE, Core.draw(facts()));
    }
}
