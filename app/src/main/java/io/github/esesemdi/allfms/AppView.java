package io.github.esesemdi.allfms;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import io.github.esesemdi.allfms.core.Ui;

/** The one view of the app: hands a canvas to the shared drawing code and passes touches back. */
public class AppView extends View implements Ui.Painter {
    private final Ui ui;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();
    private final Typeface mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
    private final Typeface monoPlain = Typeface.MONOSPACE;
    private final Typeface sans = Typeface.DEFAULT, sansBold = Typeface.DEFAULT_BOLD;
    private Canvas cv;
    private long last;
    private boolean running;
    private int insetTop, insetBottom;

    public AppView(Context context, Ui ui) {
        super(context);
        this.ui = ui;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        setSoundEffectsEnabled(true);
        setHapticFeedbackEnabled(true);
    }

    @Override
    @SuppressWarnings("deprecation")
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        insetTop = insets.getSystemWindowInsetTop();
        insetBottom = insets.getSystemWindowInsetBottom();
        return super.onApplyWindowInsets(insets);
    }

    public void resume() {
        running = true;
        last = 0;
        invalidate();
    }

    public void pause() {
        running = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        double dt = last == 0 ? 0 : Math.min(0.25, (now - last) / 1000.0);
        last = now;
        ui.size(getWidth(), getHeight(), getResources().getDisplayMetrics().density, insetTop, insetBottom);
        ui.tick(dt);
        cv = canvas;
        ui.draw(this);
        cv = null;
        if (running) postInvalidateDelayed(50);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                ui.down(e.getX(), e.getY());
                break;
            case MotionEvent.ACTION_MOVE:
                ui.move(e.getX(), e.getY());
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                ui.up(e.getX(), e.getY());
                break;
            default:
                return true;
        }
        invalidate();
        return true;
    }

    // ---- Ui.Painter ------------------------------------------------------------------------------------

    @Override
    public void rect(float x, float y, float w, float h, int argb) {
        fill.setShader(null);
        fill.setColor(argb);
        cv.drawRect(x, y, x + w, y + h, fill);
    }

    @Override
    public void rrect(float x, float y, float w, float h, float r, int argb) {
        fill.setShader(null);
        fill.setColor(argb);
        rf.set(x, y, x + w, y + h);
        cv.drawRoundRect(rf, r, r, fill);
    }

    @Override
    public void rrectGrad(float x, float y, float w, float h, float r, int top, int bottom) {
        fill.setColor(0xFFFFFFFF);
        fill.setShader(new LinearGradient(0, y, 0, y + h, top, bottom, Shader.TileMode.CLAMP));
        rf.set(x, y, x + w, y + h);
        cv.drawRoundRect(rf, r, r, fill);
        fill.setShader(null);
    }

    @Override
    public void rrectStroke(float x, float y, float w, float h, float r, float sw, int argb) {
        stroke.setColor(argb);
        stroke.setStrokeWidth(sw);
        rf.set(x, y, x + w, y + h);
        cv.drawRoundRect(rf, r, r, stroke);
    }

    @Override
    public void line(float x1, float y1, float x2, float y2, float sw, int argb) {
        stroke.setColor(argb);
        stroke.setStrokeWidth(sw);
        cv.drawLine(x1, y1, x2, y2, stroke);
    }

    @Override
    public void circle(float cx, float cy, float r, int argb) {
        fill.setShader(null);
        fill.setColor(argb);
        cv.drawCircle(cx, cy, r, fill);
    }

    @Override
    public void circleStroke(float cx, float cy, float r, float sw, int argb) {
        stroke.setColor(argb);
        stroke.setStrokeWidth(sw);
        cv.drawCircle(cx, cy, r, stroke);
    }

    @Override
    public void poly(float[] xy, int argb) {
        path.rewind();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i + 1 < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        path.close();
        fill.setShader(null);
        fill.setColor(argb);
        cv.drawPath(path, fill);
    }

    private void font(float size, int flags) {
        boolean bold = (flags & Ui.BOLD) != 0;
        text.setTypeface((flags & Ui.MONO) != 0 ? (bold ? mono : monoPlain) : (bold ? sansBold : sans));
        text.setTextSize(size);
    }

    @Override
    public void text(String s, float x, float y, float size, int argb, int flags) {
        font(size, flags);
        text.setColor(argb);
        text.setTextAlign((flags & Ui.CENTER) != 0 ? Paint.Align.CENTER : (flags & Ui.RIGHT) != 0 ? Paint.Align.RIGHT : Paint.Align.LEFT);
        cv.drawText(s, x, y, text);
    }

    @Override
    public float textWidth(String s, float size, int flags) {
        font(size, flags);
        return text.measureText(s);
    }

    @Override
    public void clip(float x, float y, float w, float h) {
        cv.save();
        cv.clipRect(x, y, x + w, y + h);
    }

    @Override
    public void unclip() {
        cv.restore();
    }
}
