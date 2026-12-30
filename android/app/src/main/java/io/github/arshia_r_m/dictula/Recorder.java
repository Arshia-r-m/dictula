package io.github.arshia_r_m.dictula;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.SystemClock;
import android.util.Log;
import java.nio.ByteBuffer;
import java.util.concurrent.LinkedBlockingQueue;

/** One dictation, whichever surface asked for it. Everything public is for the main thread; `changed` runs there too. */
final class Recorder {
    enum State { LISTENING, WORKING, DONE, NOTHING, BLOCKED, GONE }

    private static final int RATE = 16000, CHUNK = 1600;
    private static final float[] LAST = {};
    /** The one that has the microphone. A new one takes it away. */
    static Recorder current;

    State state = State.LISTENING;
    /** How loud it is right now, in decibels: a quiet room is about -60, a close voice -15. */
    volatile float level = -90;
    long since = SystemClock.elapsedRealtime();
    int seconds;
    /** How long the text took, in milliseconds. */
    volatile long took;
    String text = "";
    int lang;
    /** Reading it as the other language gave nothing. */
    boolean only;
    /** Why there is no text, as `dictula.nothing` numbers it: 1 no sound from the microphone, 2 no speech in it, 3 no words in the speech, 4 the speech engine failed. */
    int why;
    /** The loudest it got, in decibels. Silence that Android hands out in place of the microphone stays at -90. */
    private volatile float loudest = -90;

    private final Runnable changed;
    private final LinkedBlockingQueue<float[]> heard = new LinkedBlockingQueue<>();
    private volatile boolean recording, dropped;
    private long dictation; // the speech thread's
    private AudioFocusRequest focus;

    private Recorder(Runnable changed) { this.changed = changed; }

    static Recorder start(Runnable changed) {
        if (current != null) current.cancel();
        Recorder r = current = new Recorder(changed);
        r.begin();
        return r;
    }

    static boolean allowed() {
        return Core.context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void begin() {
        AudioRecord mic = null;
        if (allowed()) {
            try {
                int least = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT);
                mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_FLOAT, Math.max(least, RATE * 4));
                if (mic.getState() == AudioRecord.STATE_INITIALIZED) mic.startRecording();
                if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) { mic.release(); mic = null; }
            } catch (IllegalArgumentException | IllegalStateException | SecurityException e) {
                Log.e("Dictula", "microphone", e);
                if (mic != null) mic.release();
                mic = null;
            }
        }
        if (mic == null) { settle(State.BLOCKED); return; }
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE).build();
        Core.context.getSystemService(AudioManager.class).requestAudioFocus(focus);
        recording = true;
        Log.i("Dictula", "listening");
        Core.feel(false);
        AudioRecord from = mic;
        new Thread(() -> capture(from), "microphone").start();
        int wanted = Core.lang();
        boolean onPause = Core.onPause();
        Core.speech.execute(() -> listen(wanted, onPause));
    }

    private void capture(AudioRecord mic) {
        while (recording) {
            float[] some = new float[CHUNK];
            int n = mic.read(some, 0, CHUNK, AudioRecord.READ_BLOCKING);
            if (n < CHUNK) break;
            float sum = 0;
            for (float x : some) sum += x * x;
            level = (float) (10 * Math.log10(sum / n + 1e-9));
            if (level > loudest) loudest = level;
            heard.add(some);
        }
        mic.stop();
        mic.release();
        heard.add(LAST);
    }

    private void listen(int wanted, boolean onPause) {
        try {
            dictation = Core.begin(Core.models(), wanted, onPause);
            int phase = 0;
            for (float[] some; (some = heard.take()) != LAST && !dropped; ) {
                if (phase == 0) phase = Core.feed(dictation, some, some.length);
                if (phase != 0 && recording) {
                    Log.i("Dictula", "ended by itself: " + phase + " after " + (SystemClock.elapsedRealtime() - since) + " ms, " + heard.size() + " chunks behind");
                    recording = false; Core.main.post(this::working);
                }
            }
            if (dropped) { end(); return; }
            String said = finish(0); // also when no speech was noticed: the recogniser has ears of its own
            int as = Core.lang(dictation);
            boolean spoke = Core.spoke(dictation) != 0;
            int reason = !said.isEmpty() ? 0 : loudest < -88 ? 1 : spoke ? 3 : 2;
            Log.i("Dictula", "heard: phase " + phase + ", loudest " + Math.round(loudest) + " dB, speech " + spoke + ", language " + as + ", " + said.length() + " characters");
            Core.main.post(() -> { why = reason; ready(said, as, false); });
        } catch (Exception e) {
            Log.e("Dictula", "speech", e);
            recording = false;
            Core.main.post(() -> { why = 4; settle(State.NOTHING); });
        }
    }

    private String finish(int as) {
        ByteBuffer out = ByteBuffer.allocateDirect(1 << 18);
        long from = SystemClock.elapsedRealtime();
        String said = Core.text(out, Core.finish(dictation, as, out));
        took = SystemClock.elapsedRealtime() - from;
        Log.i("Dictula", "transcribed in " + took + " ms");
        return said;
    }

    /** Ends the recording and copies what was said. */
    void stop() {
        if (state != State.LISTENING) return;
        recording = false;
        working();
    }

    private void working() {
        if (state != State.LISTENING) return;
        seconds = Math.max(1, Math.round((SystemClock.elapsedRealtime() - since) / 1000f));
        letFocusGo();
        settle(State.WORKING);
    }

    void redo(int as) {
        if (state != State.DONE) return;
        settle(State.WORKING);
        Core.speech.execute(() -> {
            String said = finish(as);
            Core.main.post(() -> ready(said, as, true));
        });
    }

    private void ready(String said, int as, boolean again) {
        if (state == State.GONE) return;
        if (said.isEmpty() && !again) { settle(State.NOTHING); return; }
        only = said.isEmpty();
        if (!only) {
            text = said;
            lang = as;
            Core.copy(said);
            Core.keep(said, as, again);
            Core.feel(true);
        }
        settle(State.DONE);
    }

    void cancel() {
        if (state == State.GONE) return;
        dropped = true;
        recording = false;
        letFocusGo();
        state = State.GONE;
        if (current == this) current = null;
        Core.speech.execute(this::end);
        changed.run();
    }

    private void end() {
        if (dictation != 0) Core.end(dictation);
        dictation = 0;
    }

    private void settle(State next) {
        if (state == State.GONE) return;
        state = next;
        changed.run();
    }

    private void letFocusGo() {
        if (focus != null) Core.context.getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
        focus = null;
    }
}
