package io.github.arshia_r_m.dictula;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import org.json.JSONException;
import org.json.JSONObject;

/** Dictation in a sheet over whatever is on screen: hold home, the tile and "Dictate now". It also edits a finished text. `sheet.blood` draws it. */
public final class SheetActivity extends Activity {
    private static final String TEXT = "text", LANG = "lang";
    private static final int STAYS = 6000;
    private Stage stage;
    private Recorder recorder;
    private final Runnable leave = this::finish;

    static Intent edit(Context c, String text, int lang) {
        return new Intent(c, SheetActivity.class).putExtra(TEXT, text).putExtra(LANG, lang).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        MainActivity.behindBars(getWindow());
        stage = new Stage(this, true, this::tapped);
        setContentView(stage.view);
        begin(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        begin(i);
    }

    @Override protected void onStart() {
        super.onStart();
        BubbleService.step(true);
    }

    private void begin(Intent i) {
        Core.main.removeCallbacks(leave);
        if (i.getStringExtra(TEXT) == null) {
            recorder = Recorder.start(this::draw);
            draw();
            stage.follow(recorder);
        } else {
            if (recorder != null) { Recorder r = recorder; recorder = null; r.cancel(); }
            draw();
        }
    }

    private void draw() {
        Recorder r = recorder;
        Core.main.removeCallbacks(leave);
        if (r != null && r.state == Recorder.State.GONE) { finish(); return; }
        try {
            JSONObject talk = Stage.talk(r);
            if (r == null) {
                talk.put("edit", true).put("text", getIntent().getStringExtra(TEXT)).put("lang", getIntent().getIntExtra(LANG, 1));
            } else if (r.state == Recorder.State.DONE) {
                // Since Android 13 a preview of what was copied covers the bottom of the screen for some seconds, and no app can turn it off.
                talk.put("lift", Build.VERSION.SDK_INT >= 33);
                Core.main.postDelayed(leave, STAYS);
            }
            stage.show(Stage.SHEET, talk.toString());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private void tapped(String act) {
        Recorder r = recorder;
        switch (act) {
            case "close": finish(); break;
            case "stop": if (r != null) r.stop(); break;
            case "again": begin(new Intent()); break;
            case "redo": if (r != null) r.redo(3 - r.lang); break;
            case "edit": if (r != null) onNewIntent(edit(this, r.text, r.lang)); break;
            case "open":
                startActivity(new Intent(this, MainActivity.class));
                finish();
                break;
            default:
                if (act.startsWith("save:")) save(act.substring(5));
        }
    }

    private void save(String text) {
        if (!text.isEmpty()) {
            Core.copy(text);
            Core.keep(text, getIntent().getIntExtra(LANG, 1), true);
            Core.feel(true);
        }
        finish();
    }

    /** Whoever touches the sheet is still using it. */
    @Override public void onUserInteraction() {
        super.onUserInteraction();
        Core.main.removeCallbacks(leave);
    }

    /** Leaving for another app ends it: nothing should record behind someone's back. */
    @Override protected void onStop() {
        super.onStop();
        BubbleService.step(false);
        if (!isChangingConfigurations()) finish();
    }

    @Override protected void onDestroy() {
        Core.main.removeCallbacks(leave);
        if (recorder != null) { Recorder r = recorder; recorder = null; r.cancel(); }
        super.onDestroy();
    }
}
