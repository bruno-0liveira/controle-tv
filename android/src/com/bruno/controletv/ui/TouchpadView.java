package com.bruno.controletv.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import com.bruno.controletv.theme.Theme;

import java.util.ArrayList;
import java.util.List;

/**
 * Área de touchpad do Controle Samsung (v3.10.0):
 * deslizar = setas, toque = OK, dois dedos = Voltar,
 * segurar = Opções. Captura o toque sem deixar a tela do
 * aplicativo rolar junto; sair/cancelar encerra o gesto.
 * Feedback visual: trilha do dedo + ponto do toque.
 * A lógica gesto→tecla mora em {@link TouchpadGestures}
 * (pura, testada); aqui é só desenho e eventos.
 */
public final class TouchpadView extends View {
    public interface Listener {
        void onTouchpadKey(String key);
        /** Modo mouse (v3.11.0): deslocamento do dedo em px. */
        default void onMouseDelta(float dx, float dy) {}
        /** Modo mouse: toque = clique esquerdo, 2 dedos = direito. */
        default void onMouseClick(boolean left) {}
    }

    private TouchpadGestures.Mode mode =
            TouchpadGestures.Mode.ARROWS;
    private float lastX, lastY, downX, downY;
    private long downAt;
    private int maxPointers;
    private boolean movedFar;

    public void setMode(TouchpadGestures.Mode mode) {
        this.mode = mode == null
                ? TouchpadGestures.Mode.ARROWS : mode;
        setContentDescription(this.mode
                == TouchpadGestures.Mode.MOUSE
                ? "Mouse da TV: deslize para mover o ponteiro, "
                        + "toque para clicar, dois dedos para "
                        + "clique direito, segure para opções. "
                        + "Se o ponteiro não aparecer, troque "
                        + "para o modo Setas."
                : "Touchpad da TV: deslize para navegar com "
                        + "as setas, toque para OK, dois dedos "
                        + "para voltar, segure para opções.");
        invalidate();
    }

    private final TouchpadGestures.Engine engine;
    private final Listener listener;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint =
            new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trailPaint =
            new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<float[]> trail = new ArrayList<>();
    private float touchX = -1;
    private float touchY = -1;

    public TouchpadView(Context context, double stepPx,
                        Listener listener) {
        super(context);
        this.engine = new TouchpadGestures.Engine(stepPx);
        this.listener = listener;
        setContentDescription("Touchpad da TV: deslize para"
                + " navegar com as setas, toque para OK, toque"
                + " com dois dedos para voltar, pressione e"
                + " segure para opções. Os botões de setas"
                + " continuam disponíveis nesta tela.");
        setFocusable(true);
        Theme.Palette palette = Theme.palette(false);
        bgPaint.setColor(palette.card);
        bgPaint.setStyle(Paint.Style.FILL);
        borderPaint.setColor(palette.border);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2f);
        trailPaint.setColor(palette.acc);
        trailPaint.setStyle(Paint.Style.STROKE);
        trailPaint.setStrokeWidth(6f);
        trailPaint.setStrokeCap(Paint.Cap.ROUND);
        dotPaint.setColor(palette.acc);
        dotPaint.setStyle(Paint.Style.FILL);
        textPaint.setColor(palette.mut);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float radius = 24f;
        canvas.drawRoundRect(1, 1, getWidth() - 1,
                getHeight() - 1, radius, radius, bgPaint);
        canvas.drawRoundRect(1, 1, getWidth() - 1,
                getHeight() - 1, radius, radius, borderPaint);
        if (trail.size() > 1) {
            for (int i = 1; i < trail.size(); i++) {
                float[] a = trail.get(i - 1);
                float[] b = trail.get(i);
                canvas.drawLine(a[0], a[1], b[0], b[1],
                        trailPaint);
            }
        }
        if (touchX >= 0) {
            canvas.drawCircle(touchX, touchY, 26f, dotPaint);
        } else {
            textPaint.setTextSize(getHeight() * 0.09f);
            canvas.drawText(mode == TouchpadGestures.Mode.MOUSE
                        ? "Deslize p/ mover o ponteiro · toque = clique"
                        : "Deslize aqui · toque = OK",
                    getWidth() / 2f, getHeight() / 2f,
                    textPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        long now = event.getEventTime();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(
                            true);
                }
                trail.clear();
                touchX = event.getX();
                touchY = event.getY();
                lastX = downX = touchX;
                lastY = downY = touchY;
                downAt = now;
                maxPointers = event.getPointerCount();
                movedFar = false;
                trail.add(new float[]{touchX, touchY});
                engine.onDown(touchX, touchY, now,
                        event.getPointerCount());
                invalidate();
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                maxPointers = Math.max(maxPointers,
                        event.getPointerCount());
                engine.onPointerDown(event.getPointerCount());
                return true;
            case MotionEvent.ACTION_MOVE:
                touchX = event.getX();
                touchY = event.getY();
                trail.add(new float[]{touchX, touchY});
                if (trail.size() > 60) trail.remove(0);
                if (Math.abs(touchX - downX) > 24
                        || Math.abs(touchY - downY) > 24) {
                    movedFar = true;
                }
                if (mode == TouchpadGestures.Mode.MOUSE) {
                    if (listener != null
                            && event.getPointerCount() == 1) {
                        listener.onMouseDelta(touchX - lastX,
                                touchY - lastY);
                    }
                } else {
                    emit(engine.onMove(touchX, touchY, now));
                }
                lastX = touchX;
                lastY = touchY;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                if (mode == TouchpadGestures.Mode.MOUSE) {
                    if (listener != null && !movedFar) {
                        if (maxPointers >= 2) {
                            listener.onMouseClick(false);
                        } else if (now - downAt
                                >= TouchpadGestures
                                        .LONG_PRESS_MS) {
                            listener.onTouchpadKey(
                                    TouchpadGestures.KEY_TOOLS);
                        } else if (now - downAt
                                <= TouchpadGestures.TAP_MAX_MS) {
                            listener.onMouseClick(true);
                        }
                    }
                } else {
                    emit(engine.onUp(now));
                }
                touchX = touchY = -1;
                trail.clear();
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(
                            false);
                }
                invalidate();
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                engine.onCancel();
                touchX = touchY = -1;
                trail.clear();
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(
                            false);
                }
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void emit(List<String> keys) {
        if (listener == null) return;
        for (String key : keys) listener.onTouchpadKey(key);
    }
}
