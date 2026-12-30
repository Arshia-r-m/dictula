package io.github.arshia_r_m.dictula;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Blood's side of the app. What takes `app` is for the main thread, what takes `models` or `dictation` for {@link #speech}. */
final class Core {
    static native long open(byte[] dir);
    static native int draw(long app, byte[] facts, ByteBuffer out);
    static native int tap(long app, byte[] act, byte[] facts, ByteBuffer out);
    static native int note(long app, long id, ByteBuffer out);
    static native void keep(long app, byte[] text, int lang, long now, boolean again);
    static native int settings(long app);
    static native int screen(long app);
    static native long load(byte[] dir);
    static native long begin(long models, int lang, boolean onPause);
    static native int feed(long dictation, float[] pcm, int n);
    static native int finish(long dictation, int lang, ByteBuffer out);
    static native int lang(long dictation);
    static native int spoke(long dictation);
    static native void end(long dictation);

    static { System.loadLibrary("dictula"); }

    static final ExecutorService speech = Executors.newSingleThreadExecutor(r -> new Thread(r, "speech"));
    /** The folder of the APK's assets that the build puts the speech models in. */
    private static final String MODELS = "models";

    /** Two of the numbers that {@link #screen()} answers with, which are those of `dictula.Screen`. */
    static final int MIC = 1, TRIGGERS = 2;

    static final Handler main = new Handler(Looper.getMainLooper());
    static Context context;
    static long app;
    private static long models;
    private static boolean retried;
    private static final ByteBuffer out = ByteBuffer.allocateDirect(1 << 20);

    static void start(Context c) {
        context = c;
        app = open(utf8(c.getFilesDir().getPath()));
    }

    static byte[] utf8(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    static String text(ByteBuffer from, int length) {
        byte[] b = new byte[Math.max(0, length)];
        from.position(0);
        from.get(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    static String draw(String facts) { return text(out, draw(app, utf8(facts), out)); }
    static String tap(String act, String facts) { return text(out, tap(app, utf8(act), utf8(facts), out)); }
    static String note(long id) { return text(out, note(app, id, out)); }
    static void keep(String text, int lang, boolean again) { keep(app, utf8(text), lang, System.currentTimeMillis(), again); }

    static int screen() { return screen(app); }

    static int dp(float x) { return Math.round(x * context.getResources().getDisplayMetrics().density); }

    // The packed settings, as `dictula.Settings.packed` writes them.
    static int settings() { return settings(app); }
    static int lang() { return settings(app) & 3; }
    static int size() { return settings(app) >> 2 & 3; }
    static boolean onPause() { return (settings(app) & 16) != 0; }
    static boolean vibrates() { return (settings(app) & 32) != 0; }
    static boolean sounds() { return (settings(app) & 64) != 0; }
    static boolean fades() { return (settings(app) & 128) != 0; }
    static boolean wantsBubble() { return (settings(app) & 256) != 0; }

    /** The models, unpacked and loaded the first time they are asked for. */
    static long models() throws IOException {
        if (models != 0) return models;
        File home = context.getNoBackupFilesDir();
        // One folder for every build that gets installed, so that a phone never reads the models of an older one.
        File dir = new File(home, MODELS + "-" + installed());
        if (!dir.isDirectory()) {
            File[] old = home.listFiles();
            if (old != null) for (File f : old) remove(f);
            String[] names = context.getAssets().list(MODELS);
            if (names == null || names.length == 0) throw new IOException("the app has no speech models");
            File half = new File(home, MODELS);
            half.mkdirs();
            byte[] some = new byte[1 << 16];
            for (String name : names) {
                try (InputStream in = context.getAssets().open(MODELS + "/" + name); OutputStream to = new FileOutputStream(new File(half, name))) {
                    for (int n; (n = in.read(some)) > 0; ) to.write(some, 0, n);
                }
            }
            if (!half.renameTo(dir)) throw new IOException("could not store the speech models");
        }
        try {
            return models = load(utf8(dir.getPath()));
        } catch (IllegalStateException e) {
            // The files on the phone are not what they should be. Unpack them once more before giving up.
            if (retried) throw e;
            retried = true;
            remove(dir);
            return models();
        }
    }

    /** When this build was installed. */
    private static long installed() {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void remove(File f) {
        File[] in = f.listFiles();
        if (in != null) for (File each : in) remove(each);
        f.delete();
    }

    static void copy(String text) {
        context.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Dictula", text));
    }

    /** One buzz for a start, two for a copy; and a tone, if wanted. */
    static void feel(boolean done) {
        if (vibrates()) {
            long[] pattern = done ? new long[] {0, 25, 90, 25} : new long[] {0, 30};
            context.getSystemService(Vibrator.class).vibrate(VibrationEffect.createWaveform(pattern, -1));
        }
        if (sounds()) {
            ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60);
            tone.startTone(done ? ToneGenerator.TONE_PROP_ACK : ToneGenerator.TONE_PROP_BEEP, 150);
            main.postDelayed(tone::release, 400);
        }
    }
}
