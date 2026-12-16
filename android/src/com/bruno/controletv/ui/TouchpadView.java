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
            canvas.drawText("Deslize aqui · toque = OK",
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
                trail.add(new float[]{touchX, touchY});
                engine.onDown(touchX, touchY, now,
                        event.getPointerCount());
                invalidate();
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                engine.onPointerDown(event.getPointerCount());
                return true;
            case MotionEvent.ACTION_MOVE:
                touchX = event.getX();
                touchY = event.getY();
                trail.add(new float[]{touchX, touchY});
                if (trail.size() > 60) trail.remove(0);
                emit(engine.onMove(touchX, touchY, now));
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                emit(engine.onUp(now));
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
