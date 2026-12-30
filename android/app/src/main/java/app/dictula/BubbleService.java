package app.dictula;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The bubble over other apps. Android keeps the microphone open to it only if it was started while the app was on screen.
 * The bubble has a window of its own that keeps its size and place, because Android slides a window that changes either.
 * What it has to say opens in a second window beside or above it, which is a new one each time.
 */
public final class BubbleService extends Service {
    private static final String DICTATE = "dictate", STOP = "stop", SHOW = "show", OFF = "off", CHANNEL = "bubble";
    private static final long HOUR = 3_600_000;
    private static final long STAYS = 5000;
    private static final int UNDER = 14; // dp under the bubble in its window

    static boolean running;
    private static boolean covered;
    private static BubbleService self;
    /** Told when the bubble comes or goes. */
    static Runnable watcher = () -> {};

    private WindowManager windows;
    private WindowManager.LayoutParams place;
    private FrameLayout root;
    private ImageView bubble;
    private Runnable tapped = () -> {};
    private View more;
    private View dropTarget;
    private Recorder recorder;
    private boolean menu, hidden, left;
    private int up; // from the bottom of the screen
    private final Runnable fade = () -> { if (idle() && Core.fades()) root.animate().alpha(0.5f).setDuration(300); };
    private final Runnable rest = this::rest;
    private final Runnable slow = () -> beside(words(0, "Transcribing…", null, this::rest));
    private final Runnable show = () -> { hidden = false; draw(); };

    static void start(Context c) { c.startForegroundService(new Intent(c, BubbleService.class)); }
    /** Aside while the sheet or the page that sets it up is on screen, and back. */
    static void step(boolean aside) {
        if (covered == aside) return;
        covered = aside;
        if (self != null) self.draw();
    }

    static void stop(Context c) { c.stopService(new Intent(c, BubbleService.class)); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        windows = getSystemService(WindowManager.class);
        SharedPreferences p = getSharedPreferences("bubble", 0);
        left = p.getBoolean("left", false);
        up = p.getInt("up", Ui.dp(320));
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Bubble", NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        String action = intent == null ? null : intent.getAction();
        if (root == null) {
            try {
                startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
                if (!Settings.canDrawOverlays(this)) throw new SecurityException("no overlay permission");
                addBubble();
            } catch (RuntimeException e) { // the permission is gone, or Android won't have it start from here
                Log.e("Dictula", "bubble", e);
                stopSelf();
                return START_NOT_STICKY;
            }
            running = true;
            self = this;
            watcher.run();
        }
        if (OFF.equals(action)) turnOff();
        else if (SHOW.equals(action)) { Ui.main.removeCallbacks(show); show.run(); }
        else if (STOP.equals(action)) { if (recorder != null) recorder.stop(); }
        else if (DICTATE.equals(action)) { hidden = false; dictate(); }
        return START_NOT_STICKY;
    }

    private void addBubble() {
        root = new FrameLayout(this);
        root.setClipToPadding(false);
        root.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(8), Ui.dp(UNDER)); // room for the shadows
        bubble = new ImageView(this);
        bubble.setElevation(Ui.dp(6));
        draggable(bubble);
        root.addView(bubble);
        place = window(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        place.setTitle("Dictula bubble");
        fill();
        settle();
        windows.addView(root, place);
        Ui.main.postDelayed(fade, 3000);
    }

    private static WindowManager.LayoutParams window(int flags) {
        return new WindowManager.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT);
    }

    private void settle() {
        place.gravity = Gravity.BOTTOM | (left ? Gravity.LEFT : Gravity.RIGHT);
        place.x = 0;
        place.y = Math.max(0, Math.min(up, room() - tall() - Ui.dp(10 + UNDER)));
    }

    /** How tall the part of the screen is that Android lets the bubble use. */
    private int room() {
        if (Build.VERSION.SDK_INT < 30) return getResources().getDisplayMetrics().heightPixels;
        WindowMetrics m = windows.getMaximumWindowMetrics();
        Insets in = m.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        return m.getBounds().height() - in.top - in.bottom;
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (root == null) return;
        settle();
        draw();
    }

    private boolean idle() { return recorder == null && !menu; }

    private void dictate() {
        menu = false;
        Ui.main.removeCallbacks(rest);
        recorder = Recorder.start(this::draw);
        draw();
    }

    private void rest() {
        Ui.main.removeCallbacks(rest);
        Recorder r = recorder;
        recorder = null;
        if (r != null) r.cancel();
        draw();
    }

    private void draw() {
        if (root == null) return;
        if (recorder != null && recorder.state == Recorder.State.GONE) recorder = null;
        boolean away = hidden || covered;
        if (away) say(null, 0, 0);
        root.setVisibility(away ? View.GONE : View.VISIBLE);
        fill();
        root.animate().cancel();
        root.setAlpha(1);
        windows.updateViewLayout(root, place);
        Ui.main.removeCallbacks(fade);
        Ui.main.removeCallbacks(rest);
        if (idle()) Ui.main.postDelayed(fade, 3000);
        else if (recorder != null && recorder.state != Recorder.State.LISTENING && recorder.state != Recorder.State.WORKING) Ui.main.postDelayed(rest, STAYS);
        getSystemService(NotificationManager.class).notify(1, notification());
    }

    // What the bubble looks like now.

    private void fill() {
        Ui.main.removeCallbacks(slow);
        Recorder r = recorder;
        if (menu || r == null) {
            look(false, "Dictate", this::dictate);
            if (menu) above(menuCard()); else say(null, 0, 0);
            return;
        }
        switch (r.state) {
            case LISTENING: {
                look(true, "Listening. Tap to stop and copy.", r::stop);
                LinearLayout pill = pill(r::stop);
                pill.addView(Ui.dot(this, Ui.RED));
                TextView clock = Ui.clock(this, r, 14, Ui.RED);
                clock.setPadding(Ui.dp(10), 0, Ui.dp(10), 0);
                pill.addView(clock);
                pill.addView(new Ui.Scope(this, r, 16));
                LinearLayout both = Ui.column(this);
                both.setGravity(left ? Gravity.LEFT : Gravity.RIGHT);
                both.setClipChildren(false);
                TextView hint = Ui.text(this, Core.onPause() ? "Listening. Stops when you pause." : "Listening. Tap to stop.", 12, Ui.QUIET, 400);
                hint.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
                hint.setBackground(Ui.outlined(Ui.DEEP, 10, Ui.EDGE));
                LinearLayout.LayoutParams over = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                over.bottomMargin = Ui.dp(8);
                both.addView(hint, over);
                both.addView(pill);
                both.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
                if (place.y + both.getMeasuredHeight() + Ui.dp(8 + UNDER) > room()) hint.setVisibility(View.GONE); // it would push the pill down
                beside(both);
                break;
            }
            case WORKING:
                look(false, "Transcribing. Tap to cancel.", this::rest);
                if (!r.text.isEmpty()) break; // reading it again: its card stays until the new text is there
                say(null, 0, 0);
                Ui.main.postDelayed(slow, 400); // it is mostly done by then, and words that only flash are noise
                break;
            case DONE:
                look(false, "Copied. Tap to dictate again.", this::dictate);
                above(resultCard(r));
                break;
            case NOTHING:
                look(false, "Didn't catch that. Tap to retry.", this::dictate);
                beside(words(0, "Didn't catch that", "Retry", this::dictate));
                break;
            default:
                Runnable fix = () -> {
                    rest();
                    startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                };
                look(false, "Microphone is off. Tap to fix.", fix);
                beside(words(Ui.ORANGE, "Microphone is off", "Fix", fix));
        }
    }

    private void look(boolean recording, String says, Runnable does) {
        int size = tall(), round = 14 * size / Ui.dp(48), wide = size * (recording ? 14 : 8) / 48;
        bubble.setLayoutParams(new FrameLayout.LayoutParams(size, size));
        bubble.setPadding(wide, wide, wide, wide);
        bubble.setImageResource(recording ? R.drawable.ic_stop : R.drawable.fangs_dots);
        bubble.setImageTintList(recording ? ColorStateList.valueOf(Ui.DEEP) : null); // the fangs have their own colours
        bubble.setBackground(recording ? Ui.shape(Ui.INK, round) : Ui.outlined(Ui.DEEP, round, Ui.EDGE));
        bubble.setContentDescription(says);
        tapped = does;
    }

    private void beside(View v) { say(v, Ui.dp(8) + tall(), -1); }
    private void above(View v) { say(v, 0, Ui.dp(UNDER) + tall()); }

    /** Shows this in the second window in place of what was there: `x` from the bubble's side, and `over` its bottom, or level with it at -1. */
    private void say(View v, int x, int over) {
        View old = more;
        more = null;
        if (v != null && !hidden && !covered) {
            FrameLayout f = new FrameLayout(this);
            f.setClipToPadding(false);
            f.setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(over < 0 ? UNDER : 8));
            f.addView(v);
            WindowManager.LayoutParams p = window(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | (menu ? WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH : 0));
            p.setTitle("Dictula says");
            p.gravity = place.gravity;
            p.x = x;
            p.y = place.y;
            if (over >= 0) {
                f.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
                p.y += over;
                if (p.y + f.getMeasuredHeight() > room()) p.y = Math.max(0, place.y + Ui.dp(UNDER) - f.getMeasuredHeight()); // under it when the top is near
            }
            f.setOnTouchListener((w, e) -> {
                if (e.getAction() == MotionEvent.ACTION_OUTSIDE && menu) { menu = false; draw(); }
                return false;
            });
            f.setAlpha(0);
            f.animate().alpha(1).setDuration(120);
            windows.addView(f, p);
            more = f;
        }
        if (old != null) windows.removeView(old);
    }

    private int tall() { return Ui.dp(new int[] {48, 56, 64}[Math.min(2, Core.size())]); }

    private LinearLayout pill(Runnable does) {
        LinearLayout l = Ui.line(this);
        l.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, tall()));
        l.setPadding(Ui.dp(14), 0, Ui.dp(12), 0);
        l.setBackground(Ui.outlined(Ui.DEEP, 14, Ui.EDGE));
        l.setElevation(Ui.dp(6));
        l.setOnClickListener(v -> does.run());
        return l;
    }

    private View words(int dot, String says, String button, Runnable does) {
        LinearLayout l = pill(does);
        if (dot != 0) {
            View d = Ui.dot(this, dot);
            ((LinearLayout.LayoutParams) d.getLayoutParams()).rightMargin = Ui.dp(10);
            l.addView(d);
        }
        l.addView(Ui.text(this, says, 14, Ui.INK, 600));
        if (button == null) return l;
        l.setPadding(Ui.dp(14), 0, Ui.dp(4), 0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, tall() - Ui.dp(8));
        p.leftMargin = Ui.dp(12);
        TextView b = Ui.button(this, button, Ui.RAISED, Ui.INK, 40, 10, does);
        l.addView(b, p);
        return l;
    }

    private LinearLayout card(float width) {
        LinearLayout c = Ui.column(this);
        c.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(width), ViewGroup.LayoutParams.WRAP_CONTENT));
        c.setBackground(Ui.outlined(Ui.DEEP, 14, Ui.EDGE));
        c.setElevation(Ui.dp(6));
        return c;
    }

    private View resultCard(Recorder r) {
        LinearLayout c = card(304);
        c.setPadding(Ui.dp(6), Ui.dp(6), Ui.dp(6), Ui.dp(6));
        LinearLayout top = Ui.line(this);
        top.setPadding(Ui.dp(10), 0, 0, 0);
        top.addView(Ui.icon(this, R.drawable.ic_check, Ui.GREEN, 16));
        TextView copied = Ui.text(this, "Copied", 14, Ui.INK, 600);
        copied.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
        copied.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        top.addView(copied);
        top.addView(Ui.tag(this, Ui.tag(r.text, r.lang)));
        TextView took = Ui.mono(this, r.took + " ms", 11, Ui.QUIET);
        took.setPadding(Ui.dp(8), 0, 0, 0);
        top.addView(took, Ui.rest());
        top.addView(new Ui.Ring(this, STAYS, "Close", this::rest));
        c.addView(top);
        TextView said = Ui.said(this, r.text, r.lang, 16);
        said.setMaxLines(4);
        said.setEllipsize(android.text.TextUtils.TruncateAt.END);
        said.setPadding(Ui.dp(10), Ui.dp(2), Ui.dp(10), Ui.dp(12));
        c.addView(said, Ui.wide(0));
        LinearLayout buttons = Ui.line(this);
        buttons.addView(redo(this, r, 44, 8), Ui.rest());
        LinearLayout.LayoutParams p = Ui.rest();
        p.leftMargin = Ui.dp(6);
        buttons.addView(Ui.button(this, "Edit", Ui.RAISED, Ui.INK, 44, 8, () -> {
            startActivity(SheetActivity.edit(this, r.text, r.lang));
            rest();
        }), p);
        c.addView(buttons, Ui.wide(0));
        return c;
    }

    /** Reads the recording as the other language, or says that it held none of it. */
    static View redo(Context c, Recorder r, float height, float radius) {
        TextView b = Ui.button(c, r.only ? "No " + Ui.name(3 - r.lang) + " heard" : Ui.other(r.lang), Ui.RAISED, r.only ? Ui.QUIET : Ui.INK, height, radius, () -> r.redo(3 - r.lang));
        b.setEnabled(!r.only);
        return b;
    }

    private View menuCard() {
        LinearLayout c = card(260);
        c.setPadding(Ui.dp(8), Ui.dp(12), Ui.dp(8), Ui.dp(8));
        TextView label = Ui.text(this, "Language", 13, Ui.INK, 600);
        label.setPadding(Ui.dp(8), 0, 0, Ui.dp(8));
        c.addView(label);
        int now = Core.lang();
        c.addView(MainActivity.choice(this, new String[] {"Auto", "فارسی", "English"}, now == 0 ? 0 : now == 2 ? 1 : 2, i -> {
            Core.tap("lang" + i, "{}");
            menu = false;
            draw();
        }), Ui.wide(0));
        c.addView(entry(R.drawable.ic_clock, "Hide for 1 hour", this::hide), Ui.wide(8));
        c.addView(entry(R.drawable.ic_power, "Turn off bubble", this::turnOff), Ui.wide(0));
        c.addView(entry(R.drawable.ic_open, "Open Dictula", () -> {
            menu = false;
            draw();
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }), Ui.wide(0));
        return c;
    }

    private View entry(int icon, String says, Runnable does) {
        LinearLayout l = Ui.line(this);
        l.setMinimumHeight(Ui.dp(48));
        l.setPadding(Ui.dp(8), 0, Ui.dp(8), 0);
        l.setBackground(Ui.pressed(Ui.shape(Ui.DEEP, 8), 8));
        l.addView(Ui.icon(this, icon, Ui.QUIET, 20));
        TextView t = Ui.text(this, says, 15, Ui.INK, 500);
        t.setPadding(Ui.dp(12), 0, 0, 0);
        l.addView(t);
        l.setOnClickListener(v -> does.run());
        return l;
    }

    private void hide() {
        menu = false;
        hidden = true;
        Ui.main.removeCallbacks(show);
        Ui.main.postDelayed(show, HOUR);
        rest();
    }

    private void turnOff() {
        if (Core.wantsBubble()) Core.tap("bubble", "{\"running\":true}");
        stopSelf();
    }

    /** A tap does it, holding still opens the menu, and moving drags the bubble to a side or onto the target that hides it. */
    private void draggable(View v) {
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        float[] from = new float[2];
        int[] was = new int[2];
        boolean[] moved = {false}, held = {false};
        Runnable hold = () -> {
            if (recorder != null) return;
            held[0] = true;
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            menu = !menu;
            draw();
        };
        v.setOnClickListener(x -> tapped.run());
        v.setOnLongClickListener(x -> { hold.run(); return true; });
        v.setOnTouchListener((x, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    from[0] = e.getRawX();
                    from[1] = e.getRawY();
                    was[0] = place.x;
                    was[1] = place.y;
                    moved[0] = held[0] = false;
                    root.setAlpha(1);
                    Ui.main.postDelayed(hold, ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - from[0], dy = e.getRawY() - from[1];
                    if (!moved[0] && !held[0] && Math.hypot(dx, dy) > slop) {
                        moved[0] = true;
                        Ui.main.removeCallbacks(hold);
                        say(null, 0, 0); // it comes back where the bubble is dropped
                        showDropTarget();
                    }
                    if (moved[0]) {
                        place.x = was[0] + Math.round(left ? dx : -dx);
                        place.y = Math.max(0, was[1] - Math.round(dy));
                        windows.updateViewLayout(root, place);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    Ui.main.removeCallbacks(hold);
                    if (moved[0]) { moved[0] = false; drop(e.getRawX(), e.getRawY(), e.getActionMasked() == MotionEvent.ACTION_CANCEL); }
                    else if (!held[0] && e.getActionMasked() == MotionEvent.ACTION_UP) x.performClick();
                    return true;
                default:
                    return true;
            }
        });
    }

    private void showDropTarget() {
        LinearLayout l = Ui.line(this);
        l.setPadding(Ui.dp(20), Ui.dp(14), Ui.dp(24), Ui.dp(14));
        l.setBackground(Ui.outlined(Ui.DEEP, 14, Ui.EDGE));
        l.addView(Ui.icon(this, R.drawable.ic_close, Ui.INK, 18));
        TextView t = Ui.text(this, "Drop to hide", 14, Ui.INK, 600);
        t.setPadding(Ui.dp(10), 0, 0, 0);
        l.addView(t);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        p.y = Ui.dp(48);
        dropTarget = l;
        windows.addView(l, p);
    }

    private void drop(float x, float y, boolean cut) {
        if (dropTarget == null) return;
        int[] corner = new int[2];
        dropTarget.getLocationOnScreen(corner);
        int near = Ui.dp(24);
        boolean onTarget = !cut && x > corner[0] - near && x < corner[0] + dropTarget.getWidth() + near && y > corner[1] - near;
        windows.removeView(dropTarget);
        dropTarget = null;
        if (!onTarget) {
            left = x < getResources().getDisplayMetrics().widthPixels / 2f;
            up = place.y;
            getSharedPreferences("bubble", 0).edit().putBoolean("left", left).putInt("up", up).apply();
        }
        settle();
        if (onTarget) hide(); else draw();
    }

    // The notification that Android wants while the bubble is on.

    private Notification notification() {
        boolean listening = recorder != null && recorder.state == Recorder.State.LISTENING;
        Notification.Builder b = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_fangs).setColor(Ui.DEEP).setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        if (listening) {
            b.setContentTitle("Listening").setUsesChronometer(true).setShowWhen(true)
                    .setWhen(System.currentTimeMillis() - (android.os.SystemClock.elapsedRealtime() - recorder.since)).addAction(action("Stop", STOP));
        } else if (hidden) {
            b.setContentTitle("The bubble is hidden").setContentText("It comes back within an hour.").addAction(action("Show now", SHOW)).addAction(action("Turn off", OFF));
        } else {
            b.setContentTitle("Dictula is ready").setContentText("The bubble is on. The microphone is off until you tap.")
                    .addAction(action("Dictate", DICTATE)).addAction(action("Turn off", OFF));
        }
        return b.build();
    }

    private Notification.Action action(String says, String does) {
        PendingIntent p = PendingIntent.getService(this, 0, new Intent(this, BubbleService.class).setAction(does), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_mic), says, p).build();
    }

    @Override public void onDestroy() {
        for (Runnable r : new Runnable[] {fade, rest, slow, show}) Ui.main.removeCallbacks(r);
        if (recorder != null) { Recorder r = recorder; recorder = null; r.cancel(); }
        if (dropTarget != null) windows.removeView(dropTarget);
        if (more != null) windows.removeView(more);
        more = null;
        if (root != null) windows.removeView(root);
        root = null;
        running = false;
        self = null;
        watcher.run();
        super.onDestroy();
    }
}
