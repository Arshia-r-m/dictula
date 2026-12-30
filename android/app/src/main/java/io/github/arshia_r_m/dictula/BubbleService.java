package io.github.arshia_r_m.dictula;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The bubble over other apps, which `bubble.blood` draws. Android keeps the microphone open to it only if it was started while the app
 * was on screen. The bubble has a window of its own that keeps its size and place, because Android slides a window that changes either.
 * What it has to say is in a second window beside or above it, which is kept and only shown when there is something to say.
 */
public final class BubbleService extends Service {
    private static final String DICTATE = "dictate", STOP = "stop", SHOW = "show", OFF = "off", CHANNEL = "bubble";
    private static final long HOUR = 3_600_000;
    private static final long STAYS = 5000;
    /** Room for the shadow around the bubble in its window, in dp. `bubble.blood` leaves the same. */
    private static final int BESIDE = 8, OVER = 10, UNDER = 14;

    /** Where the second window is: away, beside the bubble, above it, or at the foot of the screen for the bubble to be dropped on. */
    private enum Place { NOWHERE, SIDE, ABOVE, FOOT }

    static boolean running;
    private static boolean covered;
    private static BubbleService self;
    /** Told when the bubble comes or goes. */
    static Runnable watcher = () -> {};

    private WindowManager windows;
    private WindowManager.LayoutParams place, over;
    private Stage bubble, says;
    private Recorder recorder;
    private boolean menu, hidden, left, drag, resting, late;
    private int up; // from the bottom of the screen
    private int wide = 320, high = 200; // of the second window in dp, until Blood says how large it has to be
    private final Runnable fade = () -> { if (idle() && Core.fades()) { resting = true; draw(bubble, Stage.BUBBLE); } };
    private final Runnable rest = this::rest;
    private final Runnable slow = () -> { late = true; say(); };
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
        up = p.getInt("up", Core.dp(320));
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Bubble", NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        String action = intent == null ? null : intent.getAction();
        if (bubble == null) {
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
        else if (SHOW.equals(action)) { Core.main.removeCallbacks(show); show.run(); }
        else if (STOP.equals(action)) { if (recorder != null) recorder.stop(); }
        else if (DICTATE.equals(action)) { hidden = false; dictate(); }
        return START_NOT_STICKY;
    }

    private void addBubble() {
        bubble = new Stage(this, true, this::act);
        bubble.view.setOnTouchListener(new Finger());
        place = window("Dictula bubble");
        over = window("Dictula says");
        says = new Stage(this, true, this::act);
        says.view.setVisibility(View.GONE);
        says.view.setOnTouchListener((v, e) -> {
            if (e.getAction() != MotionEvent.ACTION_OUTSIDE) return false;
            if (menu) { menu = false; draw(); }
            return true;
        });
        settle();
        windows.addView(bubble.view, place);
        windows.addView(says.view, over);
        draw();
    }

    private static WindowManager.LayoutParams window(String title) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.setTitle(title);
        if (Build.VERSION.SDK_INT >= 34) p.setCanPlayMoveAnimation(false);
        return p;
    }

    private void settle() {
        place.width = tall() + Core.dp(2 * BESIDE);
        place.height = tall() + Core.dp(OVER + UNDER);
        place.gravity = Gravity.BOTTOM | (left ? Gravity.LEFT : Gravity.RIGHT);
        place.x = 0;
        place.y = Math.max(0, Math.min(up, room() - place.height));
    }

    private int tall() { return Core.dp(new int[] {48, 56, 64}[Math.min(2, Core.size())]); }

    /** How tall the part of the screen is that Android lets the bubble use. */
    private int room() {
        if (Build.VERSION.SDK_INT < 30) return getResources().getDisplayMetrics().heightPixels;
        WindowMetrics m = windows.getMaximumWindowMetrics();
        Insets in = m.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        return m.getBounds().height() - in.top - in.bottom;
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (bubble != null) draw();
    }

    private boolean idle() { return recorder == null && !menu && !drag; }

    private void dictate() {
        menu = false;
        Core.main.removeCallbacks(rest);
        recorder = Recorder.start(this::draw);
        draw();
        if (recorder != null) says.follow(recorder);
    }

    private void rest() {
        Core.main.removeCallbacks(rest);
        Recorder r = recorder;
        recorder = null;
        if (r != null) r.cancel();
        draw();
    }

    private void draw() {
        if (bubble == null) return;
        if (recorder != null && recorder.state == Recorder.State.GONE) recorder = null;
        for (Runnable r : new Runnable[] {fade, rest, slow}) Core.main.removeCallbacks(r);
        resting = late = false;
        if (!drag) settle();
        bubble.view.setVisibility(hidden || covered ? View.GONE : View.VISIBLE);
        windows.updateViewLayout(bubble.view, place);
        draw(bubble, Stage.BUBBLE);
        say();
        if (idle()) Core.main.postDelayed(fade, 3000);
        else if (recorder != null && recorder.state == Recorder.State.WORKING) Core.main.postDelayed(slow, 400); // mostly done by then, and words that only flash are noise
        else if (recorder != null && recorder.state != Recorder.State.LISTENING) Core.main.postDelayed(rest, STAYS);
        getSystemService(NotificationManager.class).notify(1, notification());
    }

    private void draw(Stage on, int kind) {
        try {
            JSONObject talk = Stage.talk(recorder).put("menu", menu).put("drag", drag).put("resting", resting).put("slow", late)
                    .put("left", left).put("room", (room() - place.y) / getResources().getDisplayMetrics().density)
                    .put("wide", getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density);
            on.show(kind, talk.toString());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private Place where() {
        if (drag) return Place.FOOT;
        if (hidden || covered) return Place.NOWHERE;
        if (menu) return Place.ABOVE;
        if (recorder == null) return Place.NOWHERE;
        switch (recorder.state) {
            case DONE: return Place.ABOVE;
            case WORKING: return !recorder.text.isEmpty() ? Place.ABOVE : late ? Place.SIDE : Place.NOWHERE;
            default: return Place.SIDE;
        }
    }

    /** Puts the second window where it belongs, at the size that what is in it needs. */
    private void say() {
        Place at = where();
        if (at == Place.NOWHERE) { says.view.setVisibility(View.GONE); return; }
        over.width = Core.dp(wide);
        over.height = Core.dp(high);
        over.flags = over.flags & ~(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
                | (at == Place.FOOT ? WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE : menu ? WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH : 0);
        over.gravity = at == Place.FOOT ? Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL : place.gravity;
        // Large text can make it too long to lie beside the bubble.
        if (at == Place.SIDE && Core.dp(BESIDE) + tall() + over.width > getResources().getDisplayMetrics().widthPixels) at = Place.ABOVE;
        over.x = at == Place.SIDE ? Core.dp(BESIDE) + tall() : 0;
        over.y = at == Place.FOOT ? Core.dp(48) : place.y;
        if (at == Place.ABOVE) {
            over.y += Core.dp(BESIDE) + tall();
            if (over.y + over.height > room()) over.y = Math.max(0, place.y + Core.dp(UNDER) - over.height); // under it when the top is near
        }
        draw(says, Stage.SAYS);
        says.view.setVisibility(View.VISIBLE);
        windows.updateViewLayout(says.view, over);
    }

    /** What was tapped in either window, or how large the second one has to be. */
    private void act(String act) {
        Recorder r = recorder;
        switch (act) {
            case "tap": tapped(); break;
            case "hold": hold(); break;
            case "stop": if (r != null) r.stop(); break;
            case "again": dictate(); break;
            case "close": rest(); break;
            case "redo": if (r != null) r.redo(3 - r.lang); break;
            case "edit":
                if (r != null) startActivity(SheetActivity.edit(this, r.text, r.lang));
                rest();
                break;
            case "hide": hide(); break;
            case "off": turnOff(); break;
            case "fix":
            case "open":
                menu = false;
                rest();
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                break;
            default:
                if (act.startsWith("fit:")) {
                    String[] size = act.split(":");
                    wide = Integer.parseInt(size[1]);
                    high = Integer.parseInt(size[2]);
                    say();
                } else if (act.startsWith("lang")) {
                    Core.tap(act, "{}");
                    menu = false;
                    draw();
                }
        }
    }

    private void tapped() {
        Recorder.State now = recorder == null ? null : recorder.state;
        if (now == Recorder.State.LISTENING) act("stop");
        else if (now == Recorder.State.WORKING) act("close");
        else if (now == Recorder.State.BLOCKED) act("fix");
        else dictate();
    }

    private void hold() {
        if (recorder != null) return;
        menu = !menu;
        draw();
    }

    private void hide() {
        menu = false;
        hidden = true;
        Core.main.removeCallbacks(show);
        Core.main.postDelayed(show, HOUR);
        rest();
    }

    private void turnOff() {
        if (Core.wantsBubble()) Core.tap("bubble", "{\"running\":true}");
        stopSelf();
    }

    /**
     * A tap does it, holding still opens the menu, and moving drags the bubble to a side or onto the target that hides it.
     * This is Java's because the window moves under the finger, so only the place on the screen can be trusted.
     */
    private final class Finger implements View.OnTouchListener {
        private final int slop = ViewConfiguration.get(BubbleService.this).getScaledTouchSlop();
        private float fromX, fromY;
        private int wasX, wasY;
        private boolean held;
        private final Runnable hold = () -> {
            if (recorder != null) return;
            held = true;
            bubble.view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            hold();
        };

        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    fromX = e.getRawX();
                    fromY = e.getRawY();
                    wasX = place.x;
                    wasY = place.y;
                    held = false;
                    if (resting) { resting = false; draw(bubble, Stage.BUBBLE); }
                    Core.main.removeCallbacks(fade);
                    Core.main.postDelayed(hold, ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - fromX, dy = e.getRawY() - fromY;
                    if (!drag && !held && Math.hypot(dx, dy) > slop) {
                        drag = true;
                        Core.main.removeCallbacks(hold);
                        say(); // what was said comes back where the bubble is dropped
                    }
                    if (drag) {
                        place.x = wasX + Math.round(left ? dx : -dx);
                        place.y = Math.max(0, wasY - Math.round(dy));
                        windows.updateViewLayout(v, place);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean cut = e.getActionMasked() == MotionEvent.ACTION_CANCEL;
                    Core.main.removeCallbacks(hold);
                    if (drag) drop(e.getRawX(), e.getRawY(), cut);
                    else if (!held && !cut) tapped();
                    else if (!held) draw();
                    return true;
                }
                default:
                    return true;
            }
        }
    }

    private void drop(float x, float y, boolean cut) {
        int[] corner = new int[2];
        says.view.getLocationOnScreen(corner);
        int near = Core.dp(16);
        boolean onTarget = !cut && x > corner[0] - near && x < corner[0] + says.view.getWidth() + near && y > corner[1] - near;
        drag = false;
        if (onTarget) { hide(); return; }
        left = x < getResources().getDisplayMetrics().widthPixels / 2f;
        up = place.y;
        getSharedPreferences("bubble", 0).edit().putBoolean("left", left).putInt("up", up).apply();
        draw();
    }

    // The notification that Android wants while the bubble is on.

    private Notification notification() {
        boolean listening = recorder != null && recorder.state == Recorder.State.LISTENING;
        Notification.Builder b = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_fangs).setColor(getColor(R.color.deep)).setOngoing(true)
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
        for (Runnable r : new Runnable[] {fade, rest, slow, show}) Core.main.removeCallbacks(r);
        if (recorder != null) { Recorder r = recorder; recorder = null; r.cancel(); }
        if (bubble != null) {
            windows.removeView(says.view);
            windows.removeView(bubble.view);
        }
        bubble = says = null;
        running = false;
        self = null;
        watcher.run();
        super.onDestroy();
    }
}
