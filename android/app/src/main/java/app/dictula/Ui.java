package app.dictula;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;

/** The look, as drawn on the design canvas. */
final class Ui {
    /** From the darkest up, then what is written on them. One INK button a screen; RED means recording and nothing else. */
    static final int DEEP = 0xFF0A0B0D, PAGE = 0xFF111316, LAYER = 0xFF17191D, RAISED = 0xFF202329, RULE = 0xFF343940, QUIET = 0xFFAEB3BC, INK = 0xFFF5F6F7,
            RED = 0xFFE54D42, GREEN = 0xFF34C759, ORANGE = 0xFFFF9500, HAIR = 0x14FFFFFF, EDGE = 0x24FFFFFF;
    static final Handler main = new Handler(Looper.getMainLooper());
    private static float density;
    private static Typeface regular = Typeface.DEFAULT, medium = Typeface.DEFAULT, strong = Typeface.DEFAULT_BOLD, mono = Typeface.MONOSPACE;

    static void start(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        try {
            regular = face(c, 400);
            medium = face(c, 500);
            strong = face(c, 600);
            mono = Typeface.createFromAsset(c.getAssets(), "JetBrainsMono.ttf");
        } catch (IOException e) {
            Log.w("Dictula", "fonts", e);
        }
    }

    /** Inter, with Vazirmatn for what Inter doesn't have. */
    private static Typeface face(Context c, int weight) throws IOException {
        String wght = "'wght' " + weight;
        Font latin = new Font.Builder(c.getAssets(), "Inter.ttf").setFontVariationSettings(wght).setWeight(weight).build();
        Font persian = new Font.Builder(c.getAssets(), "Vazirmatn.ttf").setFontVariationSettings(wght).setWeight(weight).build();
        return new Typeface.CustomFallbackBuilder(new FontFamily.Builder(latin).build())
                .addCustomFallback(new FontFamily.Builder(persian).build()).setSystemFallback("sans-serif").build();
    }

    static int dp(float x) { return Math.round(x * density); }

    static TextView text(Context c, String s, float size, int color, int weight) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        t.setTypeface(weight >= 600 ? strong : weight >= 500 ? medium : regular);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(size * 0.28f), 1);
        return t;
    }

    /** What was dictated, from the side its language starts on. */
    static TextView said(Context c, String s, int lang, float size) {
        TextView t = text(c, s, size, INK, 400);
        t.setTextDirection(lang == 2 ? View.TEXT_DIRECTION_FIRST_STRONG_RTL : View.TEXT_DIRECTION_FIRST_STRONG_LTR);
        t.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
        if (lang == 2) t.setLineSpacing(dp(size * 0.42f), 1); // Persian needs more room between lines
        return t;
    }

    static GradientDrawable shape(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    /** Times, language tags and other readouts. */
    static TextView mono(Context c, String s, float size, int color) {
        TextView t = text(c, s, size, color, 400);
        t.setTypeface(mono);
        return t;
    }

    /** FA, EN or both, on a small plate. */
    static TextView tag(Context c, String s) {
        TextView t = mono(c, s, 11, INK);
        t.setPadding(dp(6), dp(3), dp(6), dp(3));
        t.setBackground(shape(RAISED, 4));
        return t;
    }

    static View dot(Context c, int color) {
        View v = new View(c);
        v.setBackground(shape(color, 4));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(8), dp(8)));
        return v;
    }

    static GradientDrawable outlined(int color, float radius, int edge) {
        GradientDrawable d = shape(color, radius);
        d.setStroke(Math.max(1, dp(1)), edge);
        return d;
    }

    static RippleDrawable pressed(GradientDrawable d, float radius) {
        boolean light = d.getColor() != null && d.getColor().getDefaultColor() == INK;
        return new RippleDrawable(ColorStateList.valueOf(light ? 0x33000000 : 0x22FFFFFF), d, shape(INK, radius));
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout line(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static ImageView icon(Context c, int id, int color, float size) {
        ImageView v = new ImageView(c);
        v.setImageResource(id);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return v;
    }

    /** An icon in a 44 dp square, which is what a finger needs. */
    static ImageView iconButton(Context c, int id, int color, float size, String says, Runnable does) {
        ImageView v = icon(c, id, color, 44);
        int around = dp((44 - size) / 2);
        v.setPadding(around, around, around, around);
        v.setContentDescription(says);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), null, shape(INK, 10)));
        v.setOnClickListener(x -> does.run());
        return v;
    }

    static TextView button(Context c, String s, int ground, int ink, float height, float radius, Runnable does) {
        TextView t = text(c, s, height >= 56 ? 16 : height >= 48 ? 15 : 13, ink, 600);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), 0, dp(16), 0);
        t.setMinHeight(dp(height));
        t.setBackground(pressed(shape(ground, radius), radius));
        t.setOnClickListener(x -> does.run());
        t.setAccessibilityDelegate(AS_BUTTON);
        return t;
    }

    /** A squared switch of 44 by 26 dp in a 44 dp tall place to touch. */
    static View toggle(Context c, boolean on, String says, Runnable does) {
        LinearLayout track = line(c);
        track.setGravity(Gravity.CENTER_VERTICAL | (on ? Gravity.RIGHT : Gravity.LEFT));
        track.setPadding(dp(3), 0, dp(3), 0);
        track.setBackground(shape(on ? INK : RULE, 7));
        View knob = new View(c);
        knob.setBackground(shape(on ? DEEP : QUIET, 4));
        track.addView(knob, new LinearLayout.LayoutParams(dp(20), dp(20)));
        LinearLayout all = line(c);
        all.addView(track, new LinearLayout.LayoutParams(dp(44), dp(26)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        p.leftMargin = dp(12);
        all.setLayoutParams(p);
        all.setContentDescription(says);
        all.setOnClickListener(v -> does.run());
        all.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                info.setClassName("android.widget.Switch");
                info.setCheckable(true);
                info.setChecked(on);
            }
        });
        return all;
    }

    static final View.AccessibilityDelegate AS_BUTTON = new View.AccessibilityDelegate() {
        @Override public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(v, info);
            info.setClassName("android.widget.Button");
        }
    };

    static LinearLayout.LayoutParams at(int width, int height, float top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height);
        p.topMargin = dp(top);
        return p;
    }

    static LinearLayout.LayoutParams wide(float top) { return at(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, top); }
    static LinearLayout.LayoutParams rest() { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1); }

    static String other(int lang) { return lang == 2 ? "Redo as English" : "Redo as Persian"; }
    static String name(int lang) { return lang == 2 ? "Persian" : "English"; }
    /** As `dictula.tag` writes it on the notes. */
    static String tag(String text, int lang) {
        return text.matches("(?s).*[\\u0620-\\u06D3].*") && text.matches("(?s).*[A-Za-z].*[A-Za-z].*") ? "FA + EN" : lang == 2 ? "FA" : "EN";
    }

    /** Puts its children side by side, and on a new line when the next one doesn't fit. */
    static final class Wrap extends ViewGroup {
        private final int gap;

        private final boolean centred;

        Wrap(Context c, float gap, boolean centred) { super(c); this.gap = dp(gap); this.centred = centred; }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getMode(w) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(w);
            measureChildren(MeasureSpec.makeMeasureSpec(Math.max(0, width - getPaddingLeft() - getPaddingRight()), MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
            int[] size = arrange(width, false);
            setMeasuredDimension(resolveSize(size[0], w), resolveSize(size[1], h));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { arrange(r - l, true); }

        private int[] arrange(int width, boolean put) {
            int y = getPaddingTop(), room = width - getPaddingLeft() - getPaddingRight(), widest = 0;
            for (int i = 0, next; i < getChildCount(); i = next) {
                int wide = getChildAt(i).getMeasuredWidth(), high = getChildAt(i).getMeasuredHeight();
                for (next = i + 1; next < getChildCount() && wide + gap + getChildAt(next).getMeasuredWidth() <= room; next++) {
                    wide += gap + getChildAt(next).getMeasuredWidth();
                    high = Math.max(high, getChildAt(next).getMeasuredHeight());
                }
                int x = getPaddingLeft() + (centred ? Math.max(0, (room - wide) / 2) : 0);
                for (int k = i; put && k < next; k++) {
                    View v = getChildAt(k);
                    v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
                    x += v.getMeasuredWidth() + gap;
                }
                widest = Math.max(widest, wide);
                y += high + (next < getChildCount() ? gap : 0);
            }
            return new int[] {widest + getPaddingLeft() + getPaddingRight(), y + getPaddingBottom()};
        }
    }

    /** A dot matrix, five dots tall, that the voice of a recording runs through from the right. */
    static final class Scope extends View {
        private static final int PITCH = 6;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Recorder of;
        private float[] past;
        /** The loudest lately, so that a soft voice moves the dots as much as a loud one. */
        private float peak = -46;
        private long last;

        Scope(Context c, Recorder of, int columns) {
            super(c);
            this.of = of;
            past = new float[columns];
            setContentDescription("Sound level");
        }

        /** With no columns given it takes as many as fit. */
        @Override protected void onMeasure(int w, int h) {
            if (past.length == 0 || MeasureSpec.getMode(w) == MeasureSpec.EXACTLY) {
                int fit = Math.max(1, MeasureSpec.getSize(w) / dp(PITCH));
                if (fit != past.length) past = new float[fit];
            }
            setMeasuredDimension(past.length * dp(PITCH), 5 * dp(PITCH));
        }

        @Override protected void onDraw(Canvas canvas) {
            long now = System.currentTimeMillis();
            if (now - last > 80) {
                System.arraycopy(past, 1, past, 0, past.length - 1);
                peak = Math.max(-46, Math.max(of.level, peak - 0.15f));
                past[past.length - 1] = of.level < -58 ? 0 : Math.max(0, 1 + (of.level - peak) / 20);
                last = now;
            }
            float pitch = dp(PITCH), r = pitch * 0.21f;
            for (int i = 0; i < past.length; i++) {
                float l = past[i];
                int arm = l > 0.85f ? 2 : l > 0.6f ? 1 : 0;
                paint.setColor(l > 0 ? INK : 0x47F5F6F7);
                for (int k = 2 - arm; k <= 2 + arm; k++) canvas.drawCircle((i + 0.5f) * pitch, (k + 0.5f) * pitch, r, paint);
            }
            if (of.state == Recorder.State.LISTENING) postInvalidateDelayed(80);
        }
    }

    /** A cross in a ring that runs out as the time before it closes by itself does. */
    static final class Ring extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final long from = SystemClock.uptimeMillis(), lasts;

        Ring(Context c, long lasts, String says, Runnable does) {
            super(c);
            this.lasts = lasts;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            setContentDescription(says);
            setOnClickListener(v -> does.run());
            setAccessibilityDelegate(AS_BUTTON);
        }

        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(dp(44), dp(44)); }

        @Override protected void onDraw(Canvas canvas) {
            float mid = getWidth() / 2f, r = dp(12), x = dp(4), left = 1 - (SystemClock.uptimeMillis() - from) / (float) lasts;
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(0x29FFFFFF);
            canvas.drawCircle(mid, mid, r, paint);
            paint.setColor(INK);
            if (left > 0) canvas.drawArc(mid - r, mid - r, mid + r, mid + r, -90, 360 * left, false, paint);
            paint.setColor(QUIET);
            canvas.drawLine(mid - x, mid - x, mid + x, mid + x, paint);
            canvas.drawLine(mid + x, mid - x, mid - x, mid + x, paint);
            if (left > 0) postInvalidateDelayed(40);
        }
    }

    /** The clock of a recording, which counts while it is on screen. */
    static TextView clock(Context c, Recorder of, float size, int color) {
        TextView t = new TextView(c) {
            @Override protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                post(new Runnable() {
                    @Override public void run() {
                        if (!isAttachedToWindow() || of.state != Recorder.State.LISTENING) return;
                        setText(of.clock());
                        postDelayed(this, 250);
                    }
                });
            }
        };
        t.setText(of.clock());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        t.setTypeface(mono);
        t.setIncludeFontPadding(false);
        return t;
    }
}
