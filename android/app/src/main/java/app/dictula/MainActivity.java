package app.dictula;

import android.Manifest;
import android.app.Activity;
import android.app.StatusBarManager;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.TimeZone;
import java.util.function.IntConsumer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Draws the screens that Blood describes (`blood/src/screens.blood`), and does what Blood orders after a tap. */
public final class MainActivity extends Activity {
    private LinearLayout page;
    private ScrollView scroll;
    private String screen = "";
    private Recorder trying;
    private boolean resumed;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.PAGE);
        page = Ui.column(this);
        page.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), Ui.dp(20));
        scroll.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(0, in.getSystemWindowInsetTop(), 0, in.getSystemWindowInsetBottom());
            return in;
        });
        setContentView(scroll);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, () -> tap("back"));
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
            int state = r == null ? 0 : r.state == Recorder.State.GONE ? 0 : r.state.ordinal() + 1;
            RoleManager roles = getSystemService(RoleManager.class);
            return new JSONObject().put("now", now).put("zone", TimeZone.getDefault().getOffset(now)).put("mic", Recorder.allowed())
                    .put("overlay", Settings.canDrawOverlays(this)).put("assistant", roles.isRoleHeld(RoleManager.ROLE_ASSISTANT))
                    .put("tile", getSharedPreferences("bubble", 0).getBoolean("tile", false)).put("running", BubbleService.running)
                    .put("state", state).put("text", r == null ? "" : r.text).put("lang", r == null ? 0 : r.lang).put("took", r == null ? 0 : r.seconds).toString();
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
                else if (trying == null || trying.state != Recorder.State.WORKING) trying = Recorder.start(() -> { if (resumed) draw(); });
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
            if (screen.equals("mic")) tap("triggers");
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

    // Drawing.

    private void draw() {
        try {
            JSONObject all = new JSONObject(Core.draw(facts()));
            String now = all.getString("screen");
            if (!now.equals(screen)) scroll.scrollTo(0, 0);
            screen = now;
            // It would lie on this page's buttons and take their taps.
            if (resumed) BubbleService.step(now.equals("triggers"));
            page.removeAllViews();
            JSONArray parts = all.getJSONArray("parts");
            String before = "";
            for (int i = 0; i < parts.length(); i++) {
                add(parts.getJSONObject(i), before);
                before = parts.getJSONObject(i).getString("k");
            }
        } catch (JSONException e) {
            Log.e("Dictula", "screen", e);
        }
    }

    private void add(JSONObject o, String after) throws JSONException {
        String text = o.optString("text"), act = o.optString("act");
        switch (o.getString("k")) {
            case "grow": page.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1)); break;
            case "brand": {
                LinearLayout l = Ui.line(this);
                l.setMinimumHeight(Ui.dp(44));
                l.addView(name(20));
                TextView fa = Ui.text(this, "دیکتولا", 15, Ui.QUIET, 400);
                fa.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
                fa.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); // beside the name, though it reads from the right
                fa.setSingleLine(true);
                l.addView(fa, Ui.rest());
                l.addView(Ui.mono(this, text, 12, Ui.QUIET));
                page.addView(l, Ui.wide(0));
                break;
            }
            case "fangs": {
                ImageView v = new ImageView(this);
                v.setImageResource(R.drawable.fangs_dots);
                page.addView(v, middle(Ui.at(Ui.dp(150), Ui.dp(97), 24)));
                break;
            }
            case "badge": {
                LinearLayout l = Ui.line(this);
                l.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
                l.setBackground(Ui.shape(Ui.RAISED, 8));
                l.addView(Ui.icon(this, R.drawable.ic_lock, Ui.INK, 14));
                TextView t = Ui.mono(this, text, 12, Ui.INK);
                t.setPadding(Ui.dp(6), 0, 0, 0);
                l.addView(t);
                page.addView(l, middle(Ui.at(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 20)));
                break;
            }
            case "hero": heading(text, 30, 20).setGravity(Gravity.CENTER); break;
            case "title": heading(text, 26, 12); break;
            case "lead": {
                TextView t = Ui.text(this, text, 15, Ui.QUIET, 400);
                t.setGravity(Gravity.CENTER);
                page.addView(t, Ui.wide(12));
                break;
            }
            case "body": page.addView(Ui.text(this, text, 15, Ui.QUIET, 400), Ui.wide(10)); break;
            case "note": page.addView(Ui.text(this, text, 13, Ui.QUIET, 400), Ui.wide(12)); break;
            case "empty": {
                TextView t = Ui.text(this, text, 15, Ui.QUIET, 400);
                t.setGravity(Gravity.CENTER);
                t.setPadding(Ui.dp(16), Ui.dp(28), Ui.dp(16), Ui.dp(28));
                t.setBackground(Ui.outlined(Ui.LAYER, 12, Ui.HAIR));
                page.addView(t, Ui.wide(8));
                break;
            }
            case "chips": page.addView(chips(text), Ui.wide(20)); break;
            case "primary": page.addView(Ui.button(this, text, Ui.INK, Ui.DEEP, 56, 14, () -> tap(act)), Ui.wide(16)); break;
            case "quiet": page.addView(Ui.button(this, text, Ui.PAGE, Ui.INK, 48, 14, () -> tap(act)), Ui.wide(4)); break;
            case "record": {
                LinearLayout l = Ui.line(this);
                l.setGravity(Gravity.CENTER);
                l.setMinimumHeight(Ui.dp(56));
                l.setBackground(Ui.pressed(Ui.shape(Ui.INK, 14), 14));
                l.addView(Ui.icon(this, R.drawable.ic_mic, Ui.DEEP, 20));
                TextView t = Ui.text(this, text, 16, Ui.DEEP, 600);
                t.setPadding(Ui.dp(10), 0, 0, 0);
                l.addView(t);
                l.setOnClickListener(v -> tap(act));
                l.setAccessibilityDelegate(Ui.AS_BUTTON);
                page.addView(l, Ui.wide(16));
                break;
            }
            case "top": {
                LinearLayout l = Ui.line(this);
                l.addView(name(24), Ui.rest());
                View s = Ui.iconButton(this, R.drawable.ic_settings, Ui.INK, 22, "Settings", () -> tap(act));
                ((LinearLayout.LayoutParams) s.getLayoutParams()).rightMargin = Ui.dp(-10);
                l.addView(s);
                page.addView(l, Ui.wide(0));
                break;
            }
            case "status": {
                LinearLayout l = Ui.line(this);
                l.addView(Ui.dot(this, o.getBoolean("on") ? Ui.GREEN : Ui.ORANGE));
                TextView t = Ui.text(this, text, 13, Ui.QUIET, 400);
                t.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
                l.addView(t);
                l.addView(Ui.mono(this, o.getString("more"), 12, Ui.QUIET));
                page.addView(l, Ui.wide(4));
                break;
            }
            case "back":
            case "step": {
                LinearLayout l = Ui.line(this);
                View back = Ui.iconButton(this, R.drawable.ic_back, Ui.INK, 22, "Back", () -> tap(act));
                ((LinearLayout.LayoutParams) back.getLayoutParams()).leftMargin = Ui.dp(-12);
                l.addView(back);
                boolean step = o.has("n");
                if (step) {
                    l.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
                    l.addView(Ui.mono(this, text, 12, Ui.QUIET));
                } else {
                    TextView t = Ui.text(this, text, 20, Ui.INK, 600);
                    t.setPadding(Ui.dp(4), 0, 0, 0);
                    t.setAccessibilityHeading(true);
                    l.addView(t);
                }
                page.addView(l, Ui.wide(0));
                break;
            }
            case "label": {
                LinearLayout l = Ui.line(this);
                boolean more = o.has("more"), foot = act.equals("clear");
                l.addView(Ui.text(this, text, 13, foot ? Ui.QUIET : Ui.INK, foot ? 400 : 600), Ui.rest());
                if (more) {
                    LinearLayout m = Ui.line(this);
                    m.setMinimumHeight(Ui.dp(44));
                    m.setPadding(Ui.dp(12), 0, 0, 0);
                    m.addView(Ui.text(this, o.getString("more"), 13, foot ? Ui.INK : Ui.QUIET, foot ? 600 : 500));
                    if (!foot) m.addView(Ui.icon(this, R.drawable.ic_chevron, Ui.QUIET, 14));
                    m.setOnClickListener(v -> tap(act));
                    m.setAccessibilityDelegate(Ui.AS_BUTTON);
                    l.addView(m);
                }
                page.addView(l, Ui.wide(more ? 10 : 24));
                break;
            }
            case "choice":
                page.addView(choice(this, new String[] {o.getString("a"), o.getString("b"), o.getString("c")}, o.getInt("on"), i -> tap(act + i)), Ui.wide(8));
                break;
            case "card": page.addView(card(o.getJSONArray("rows")), Ui.wide(after.equals("body") ? 20 : after.equals("record") || after.equals("primary") ? 16 : after.equals("label") ? 8 : 10)); break;
            case "result": page.addView(result(o), Ui.wide(24)); break;
            case "mic": mic(o); break;
            default: Log.w("Dictula", "unknown part " + o);
        }
    }

    private TextView heading(String text, float size, float top) {
        TextView t = Ui.text(this, text, size, Ui.INK, 600);
        t.setLetterSpacing(-0.02f);
        t.setLineSpacing(0, 1);
        t.setAccessibilityHeading(true);
        page.addView(t, Ui.wide(top));
        return t;
    }

    private static LinearLayout.LayoutParams middle(LinearLayout.LayoutParams p) {
        p.gravity = Gravity.CENTER_HORIZONTAL;
        return p;
    }

    /** The fangs and the name. */
    private View name(float size) {
        LinearLayout l = Ui.line(this);
        ImageView v = new ImageView(this);
        v.setImageResource(R.drawable.fangs_dots);
        l.addView(v, new LinearLayout.LayoutParams(Ui.dp(size * 1.4f), Ui.dp(size * 0.91f)));
        TextView t = Ui.text(this, "Dictula", size, Ui.INK, 600);
        t.setLetterSpacing(-0.02f);
        t.setPadding(Ui.dp(8), 0, 0, 0);
        t.setAccessibilityHeading(true);
        l.addView(t);
        return l;
    }

    private View chips(String all) {
        Ui.Wrap l = new Ui.Wrap(this, 8, true);
        for (String s : all.split("\\|")) {
            TextView t = Ui.text(this, s, 13, Ui.QUIET, 400);
            t.setTextDirection(View.TEXT_DIRECTION_LTR); // keeps the order of "فارسی + English"
            t.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
            t.setFallbackLineSpacing(false); // Persian letters would make their chip taller
            t.setBackground(Ui.outlined(Ui.PAGE, 8, Ui.RULE));
            l.addView(t);
        }
        return l;
    }

    /** Three answers of which one is on. The bubble's menu has it too. */
    static View choice(Context c, String[] names, int on, IntConsumer pick) {
        LinearLayout l = Ui.line(c);
        l.setPadding(Ui.dp(3), Ui.dp(3), Ui.dp(3), Ui.dp(3));
        l.setBackground(Ui.outlined(Ui.DEEP, 10, Ui.RULE));
        for (int i = 0; i < names.length; i++) {
            int which = i;
            TextView t = Ui.button(c, names[i], i == on ? Ui.RAISED : Ui.DEEP, i == on ? Ui.INK : Ui.QUIET, 44, 7, () -> pick.accept(which));
            t.setPadding(0, 0, 0, 0);
            t.setTextSize(14);
            t.setSelected(i == on);
            l.addView(t, Ui.rest());
        }
        return l;
    }

    private View card(JSONArray rows) throws JSONException {
        LinearLayout c = Ui.column(this);
        c.setBackground(Ui.outlined(Ui.LAYER, 12, Ui.HAIR));
        int edge = Math.max(1, Ui.dp(1));
        c.setPadding(edge, edge, edge, edge);
        for (int i = 0; i < rows.length(); i++) {
            JSONObject o = rows.getJSONObject(i);
            if (i > 0 && !o.getString("end").equals("fact")) {
                View line = new View(this);
                line.setBackgroundColor(Ui.HAIR);
                c.addView(line, Ui.at(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(1)), 0));
            }
            c.addView(row(o), Ui.wide(0));
        }
        return c;
    }

    private static int icon(String name) {
        switch (name) {
            case "home": return R.drawable.ic_home;
            case "tile": return R.drawable.ic_tile;
            case "phone": return R.drawable.ic_phone;
            case "trash": return R.drawable.ic_trash;
            case "tap": return R.drawable.ic_tap;
            case "fangs": return R.drawable.ic_fangs;
            default: return R.drawable.ic_mic;
        }
    }

    private View row(JSONObject o) throws JSONException {
        String text = o.getString("text"), sub = o.getString("sub"), end = o.getString("end"), act = o.getString("act"), icon = o.getString("icon");
        LinearLayout l = Ui.line(this);
        if (end.equals("fact")) {
            l.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12));
            l.addView(Ui.text(this, text, 13, Ui.QUIET, 400), new LinearLayout.LayoutParams(Ui.dp(112), ViewGroup.LayoutParams.WRAP_CONTENT));
            l.addView(Ui.mono(this, o.getString("value"), 12, Ui.INK), Ui.rest());
            return l;
        }
        l.setMinimumHeight(Ui.dp(52));
        l.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(end.equals("copy") ? 4 : end.equals("value") ? 12 : 14), Ui.dp(4));
        if (!sub.isEmpty()) l.setPadding(l.getPaddingLeft(), Ui.dp(10), l.getPaddingRight(), Ui.dp(10));
        if (!icon.isEmpty()) {
            ImageView v = Ui.icon(this, icon(icon), Ui.INK, 40);
            v.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
            v.setBackground(Ui.shape(Ui.RAISED, 10));
            ((LinearLayout.LayoutParams) v.getLayoutParams()).rightMargin = Ui.dp(12);
            l.addView(v);
        }
        LinearLayout words = Ui.column(this);
        if (end.equals("copy")) {
            TextView said = Ui.said(this, text, o.getInt("lang"), 15);
            said.setMaxLines(3);
            said.setEllipsize(android.text.TextUtils.TruncateAt.END);
            words.addView(said, Ui.wide(0));
        } else {
            words.addView(Ui.text(this, text, 15, Ui.INK, icon.isEmpty() ? 500 : 600), Ui.wide(0));
        }
        if (!sub.isEmpty()) words.addView(end.equals("copy") ? Ui.mono(this, sub, 11, Ui.QUIET) : Ui.text(this, sub, 13, Ui.QUIET, 400), Ui.wide(4));
        l.addView(words, Ui.rest());
        switch (end) {
            case "switch": {
                View s = Ui.toggle(this, o.getBoolean("on"), text, () -> tap(act));
                l.addView(s);
                break;
            }
            case "value": {
                TextView v = Ui.text(this, o.getString("value"), 14, Ui.QUIET, 400);
                v.setPadding(Ui.dp(12), 0, 0, 0);
                l.addView(v);
                if (!act.isEmpty()) {
                    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(16), Ui.dp(16));
                    p.leftMargin = Ui.dp(4);
                    l.addView(Ui.icon(this, R.drawable.ic_chevron, Ui.QUIET, 16), p);
                    l.setBackground(Ui.pressed(Ui.shape(0, 11), 11));
                    l.setOnClickListener(x -> tap(act));
                    l.setAccessibilityDelegate(Ui.AS_BUTTON);
                }
                break;
            }
            case "button": {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                p.leftMargin = Ui.dp(8);
                l.addView(Ui.button(this, o.getString("value"), Ui.RAISED, Ui.INK, 44, 8, () -> tap(act)), p);
                break;
            }
            case "copy": l.addView(Ui.iconButton(this, R.drawable.ic_copy, Ui.QUIET, 18, "Copy again", () -> tap(act))); break;
            default:
        }
        return l;
    }

    private View result(JSONObject o) throws JSONException {
        LinearLayout c = Ui.column(this);
        c.setBackground(Ui.outlined(Ui.LAYER, 12, Ui.HAIR));
        c.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(16));
        LinearLayout top = Ui.line(this);
        top.addView(Ui.icon(this, R.drawable.ic_check, Ui.GREEN, 16));
        TextView t = Ui.text(this, o.getString("c"), 14, Ui.INK, 600);
        t.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
        top.addView(t);
        top.addView(Ui.tag(this, o.getString("a")));
        TextView took = Ui.mono(this, o.getString("b"), 11, Ui.QUIET);
        took.setPadding(Ui.dp(8), 0, 0, 0);
        top.addView(took);
        c.addView(top);
        c.addView(Ui.said(this, o.getString("text"), o.getInt("lang"), 17), Ui.wide(12));
        return c;
    }

    private void mic(JSONObject o) throws JSONException {
        int state = o.getInt("state");
        boolean on = state == 1;
        ImageView v = Ui.icon(this, on ? R.drawable.ic_stop : R.drawable.ic_mic, on ? Ui.DEEP : Ui.INK, 96);
        v.setPadding(Ui.dp(30), Ui.dp(30), Ui.dp(30), Ui.dp(30));
        v.setBackground(Ui.pressed(on ? Ui.shape(Ui.INK, 28) : Ui.outlined(Ui.DEEP, 28, Ui.EDGE), 28));
        v.setContentDescription(o.getString("text"));
        v.setEnabled(state != 2);
        v.setAlpha(state == 2 ? 0.5f : 1);
        String act = o.getString("act");
        v.setOnClickListener(x -> tap(act));
        LinearLayout.LayoutParams p = Ui.at(Ui.dp(96), Ui.dp(96), 24);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(v, p);
        if (on) {
            LinearLayout l = Ui.line(this);
            l.addView(Ui.dot(this, Ui.RED));
            TextView clock = Ui.clock(this, trying, 14, Ui.RED);
            clock.setPadding(Ui.dp(10), 0, Ui.dp(10), 0);
            l.addView(clock);
            l.addView(new Ui.Scope(this, trying, 20));
            page.addView(l, middle(Ui.at(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 20)));
        }
        TextView t = Ui.text(this, o.getString("text"), 15, Ui.QUIET, 500);
        t.setGravity(Gravity.CENTER);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(t, Ui.wide(14));
    }
}
