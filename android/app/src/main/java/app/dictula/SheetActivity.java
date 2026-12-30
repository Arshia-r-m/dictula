package app.dictula;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Dictation in a sheet over whatever is on screen: hold home, the tile and "Dictate now". It also edits a finished text. */
public final class SheetActivity extends Activity {
    private static final String TEXT = "text", LANG = "lang";
    private LinearLayout sheet;
    private Recorder recorder;
    private boolean editing;
    private final Runnable leave = this::finish;

    static Intent edit(Context c, String text, int lang) {
        return new Intent(c, SheetActivity.class).putExtra(TEXT, text).putExtra(LANG, lang).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        FrameLayout all = new FrameLayout(this);
        all.setOnClickListener(v -> finish());
        sheet = Ui.column(this);
        sheet.setClickable(true);
        sheet.setBackground(Ui.outlined(Ui.PAGE, 20, Ui.EDGE));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        p.setMargins(Ui.dp(8), 0, Ui.dp(8), Ui.dp(8));
        sheet.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(20));
        all.addView(sheet, p);
        all.setOnApplyWindowInsetsListener((v, in) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                all.setPadding(i.left, i.top, i.right, i.bottom);
            } else {
                all.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            }
            return in;
        });
        setContentView(all);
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
        Ui.main.removeCallbacks(leave);
        String text = i.getStringExtra(TEXT);
        editing = text != null;
        if (editing) {
            if (recorder != null) { recorder.cancel(); recorder = null; }
            editor(text, i.getIntExtra(LANG, 1));
        } else {
            recorder = Recorder.start(this::draw);
            draw();
        }
    }

    private void draw() {
        Recorder r = recorder;
        if (r == null || editing) return;
        Ui.main.removeCallbacks(leave);
        sheet.removeAllViews();
        lift(r.state == Recorder.State.DONE);
        switch (r.state) {
            case LISTENING: {
                int lang = Core.lang();
                head("Listening", lang == 0 ? "Auto" : Ui.name(lang), Ui.dot(this, Ui.RED));
                LinearLayout box = Ui.line(this);
                box.setPadding(Ui.dp(12), 0, Ui.dp(16), 0);
                box.setBackground(Ui.outlined(Ui.DEEP, 12, Ui.HAIR));
                box.addView(new Ui.Scope(this, r, 0), Ui.rest());
                TextView clock = Ui.clock(this, r, 20, Ui.INK);
                clock.setPadding(Ui.dp(12), 0, 0, 0);
                box.addView(clock);
                sheet.addView(box, Ui.at(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(72), 12));
                sheet.addView(Ui.text(this, Core.onPause() ? "Speak in Persian or English. It stops when you pause." : "Speak in Persian or English. Tap Stop when you are done.", 14, Ui.QUIET, 400), Ui.wide(16));
                buttons("Cancel", this::finish, "Stop and copy", r::stop);
                break;
            }
            case WORKING:
                head("Transcribing…", "", null);
                sheet.addView(Ui.text(this, "Usually under a second.", 14, Ui.QUIET, 400), Ui.wide(16));
                buttons("Cancel", this::finish, null, null);
                break;
            case DONE: {
                head("Copied", Ui.tag(r.text, r.lang), Ui.icon(this, R.drawable.ic_check, Ui.GREEN, 18));
                TextView said = Ui.said(this, r.text, r.lang, 17);
                said.setMaxLines(8);
                said.setEllipsize(android.text.TextUtils.TruncateAt.END);
                sheet.addView(said, Ui.wide(16));
                sheet.addView(Ui.text(this, "Paste it anywhere. This sheet closes by itself unless you touch it.", 14, Ui.QUIET, 400), Ui.wide(12));
                LinearLayout two = Ui.line(this);
                two.addView(BubbleService.redo(this, r, 48, 12), Ui.rest());
                LinearLayout.LayoutParams p = Ui.rest();
                p.leftMargin = Ui.dp(8);
                two.addView(Ui.button(this, "Edit", Ui.RAISED, Ui.INK, 48, 12, () -> begin(edit(this, r.text, r.lang))), p);
                sheet.addView(two, Ui.wide(20));
                sheet.addView(Ui.button(this, "Done", Ui.INK, Ui.DEEP, 52, 12, this::finish), Ui.wide(8));
                Ui.main.postDelayed(leave, 6000);
                break;
            }
            case NOTHING:
                head("Didn't catch that", "", null);
                sheet.addView(Ui.text(this, "No speech was heard. Your clipboard is as it was.", 14, Ui.QUIET, 400), Ui.wide(16));
                buttons("Close", this::finish, "Retry", () -> begin(new Intent()));
                break;
            case BLOCKED:
                head("Microphone is off", "", Ui.dot(this, Ui.ORANGE));
                sheet.addView(Ui.text(this, "Permission is missing, or a call is using the microphone.", 14, Ui.QUIET, 400), Ui.wide(16));
                buttons("Close", this::finish, "Open Dictula", () -> { startActivity(new Intent(this, MainActivity.class)); finish(); });
                break;
            default:
                finish();
        }
    }

    private void head(String title, String side, View mark) {
        LinearLayout l = Ui.line(this);
        l.setMinimumHeight(Ui.dp(32));
        if (mark != null) {
            ((LinearLayout.LayoutParams) mark.getLayoutParams()).rightMargin = Ui.dp(10);
            l.addView(mark);
        }
        TextView t = Ui.text(this, title, 18, Ui.INK, 600);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        t.setAccessibilityHeading(true);
        l.addView(t, Ui.rest());
        if (!side.isEmpty()) l.addView(Ui.tag(this, side));
        sheet.addView(l, Ui.wide(0));
    }

    private void buttons(String quiet, Runnable first, String loud, Runnable second) {
        LinearLayout l = Ui.line(this);
        l.addView(Ui.button(this, quiet, Ui.RAISED, Ui.INK, 52, 12, first), Ui.rest());
        if (loud != null) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f);
            p.leftMargin = Ui.dp(8);
            l.addView(Ui.button(this, loud, Ui.INK, Ui.DEEP, 52, 12, second), p);
        }
        sheet.addView(l, Ui.wide(20));
    }

    /** Since Android 13 a preview of what was copied covers the bottom of the screen for some seconds, and no app can turn it off. */
    private void lift(boolean up) {
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) sheet.getLayoutParams();
        p.bottomMargin = Ui.dp(up && android.os.Build.VERSION.SDK_INT >= 33 ? 112 : 8);
        sheet.setLayoutParams(p);
    }

    /** Whoever touches the sheet is still using it. */
    @Override public void onUserInteraction() {
        super.onUserInteraction();
        Ui.main.removeCallbacks(leave);
    }

    private void editor(String text, int lang) {
        lift(false);
        sheet.removeAllViews();
        head("Edit", Ui.tag(text, lang), null);
        EditText e = new EditText(this);
        e.setText(text);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        e.setTextColor(Ui.INK);
        e.setTypeface(Ui.said(this, "", lang, 17).getTypeface());
        e.setTextDirection(lang == 2 ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        e.setGravity(Gravity.TOP | Gravity.START);
        e.setMinLines(3);
        e.setMaxLines(8);
        e.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12));
        e.setBackground(Ui.outlined(Ui.DEEP, 12, Ui.RULE));
        e.setContentDescription("Dictated text");
        sheet.addView(e, Ui.wide(16));
        buttons("Cancel", this::finish, "Copy", () -> {
            String now = e.getText().toString().trim();
            if (!now.isEmpty()) {
                Core.copy(now);
                Core.keep(now, lang, true);
                Core.feel(true);
            }
            finish();
        });
        e.requestFocus();
        e.setSelection(e.length());
        e.postDelayed(() -> getSystemService(InputMethodManager.class).showSoftInput(e, 0), 250);
    }

    /** Leaving for another app ends it: nothing should record behind someone's back. */
    @Override protected void onStop() {
        super.onStop();
        BubbleService.step(false);
        if (!isChangingConfigurations()) finish();
    }

    @Override protected void onDestroy() {
        Ui.main.removeCallbacks(leave);
        if (recorder != null) { Recorder r = recorder; recorder = null; r.cancel(); }
        super.onDestroy();
    }
}
