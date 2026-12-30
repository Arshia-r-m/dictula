package io.github.arshia_r_m.dictula;

import android.content.Context;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.View;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.bloodlang.ui.BloodView;
import org.json.JSONException;
import org.json.JSONObject;

/** A view that Blood draws. It is told what to show, and answers with what was tapped. For the main thread. */
final class Stage {
    /** What a view can be, as `blood/android/src/view.blood` numbers it. */
    static final int PAGE = 1, BUBBLE = 2, SAYS = 3, SHEET = 4;
    private static final int VOICE = 5;
    private static final int BEAT = 80; // milliseconds between two looks at how loud it is

    private static final SparseArray<Stage> all = new SparseArray<>();
    private static int count;

    final BloodView view;
    private final int who = ++count;
    private final Consumer<String> taps;
    private int kind;
    private byte[] shown;
    private Recorder voice;
    private final Runnable beat = this::beat;

    /** With `clear`, whatever lies under the view shows where nothing is drawn. */
    Stage(Context c, boolean clear, Consumer<String> taps) {
        this.taps = taps;
        view = new BloodView(c, BloodView.Blending.SRGB, clear ? BloodView.SurfaceMode.TRANSLUCENT : BloodView.SurfaceMode.OPAQUE);
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            // Blood forgets a view that leaves its window, so it is told again.
            @Override public void onViewAttachedToWindow(View v) { all.put(who, Stage.this); tell(); beat(); }
            @Override public void onViewDetachedFromWindow(View v) { all.remove(who); Core.main.removeCallbacks(beat); }
        });
    }

    void show(int kind, String what) {
        this.kind = kind;
        shown = Core.utf8(what);
        tell();
    }

    private void tell() {
        if (shown != null && view.postEvent(who << 8 | kind, shown)) view.requestFrame();
    }

    /** Shows how loud this recording is and how long it goes on, for as long as it listens. */
    void follow(Recorder r) {
        voice = r;
        Core.main.removeCallbacks(beat);
        beat.run();
    }

    private void beat() {
        Recorder r = voice;
        if (r == null || r.state != Recorder.State.LISTENING || !view.isAttachedToWindow()) return;
        ByteBuffer b = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putFloat(r.level).putInt((int) (SystemClock.elapsedRealtime() - r.since));
        if (view.postEvent(who << 8 | VOICE, b.array())) view.requestFrame();
        Core.main.postDelayed(beat, BEAT);
    }

    /** Called by `blood/android/native/bridge.c`, on the view's own thread. */
    @SuppressWarnings("unused")
    static void heard(int who, byte[] what) {
        String act = new String(what, StandardCharsets.UTF_8);
        Core.main.post(() -> {
            Stage s = all.get(who);
            if (s != null) s.taps.accept(act);
        });
    }

    /** What `dictula.Facts` and `dictula.Talk` call the state of a recording. */
    static int state(Recorder r) { return r == null || r.state == Recorder.State.GONE ? 0 : r.state.ordinal() + 1; }

    /** A `dictula.Talk` about this recording, or about none. */
    static JSONObject talk(Recorder r) throws JSONException {
        return new JSONObject().put("state", state(r)).put("settings", Core.settings()).put("text", r == null ? "" : r.text).put("lang", r == null ? 0 : r.lang)
                .put("took", r == null ? 0 : r.took).put("only", r != null && r.only).put("why", r == null ? 0 : r.why).put("slow", false).put("menu", false).put("drag", false)
                .put("resting", false).put("left", false).put("room", 0).put("wide", 0).put("edit", false).put("lift", false);
    }
}
