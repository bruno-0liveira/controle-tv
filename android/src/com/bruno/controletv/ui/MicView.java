package com.bruno.controletv.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import com.bruno.controletv.theme.Theme;

/**
 * Botão de microfone discreto e 3D (v3.2, pedido do Bruno:
 * "o microfone deixe mais 3D"): esfera compacta (48dp de
 * toque) com degradê radial, brilho no topo, sombra embaixo e
 * afundamento ao pressionar. O destaque continua sendo o orb
 * gigante da escuta (ListeningOrbView). Canvas, sem emoji.
 */
public final class MicView extends View {
    private final Theme.Palette palette;

    /** @param fab mantido por compatibilidade (sempre discreto). */
    public MicView(Context context, boolean fab,
                   Theme.Palette palette) {
        super(context);
        this.palette = palette;
        setElevation(UiKit.dp(getContext(), 4));
        setContentDescription("Falar comando");
    }

    @Override public boolean onTouchEvent(
            android.view.MotionEvent event) {
        boolean handled = super.onTouchEvent(event);
        invalidate(); // pressionado afunda (sombra encolhe)
        return handled;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float sink = isPressed() ? UiKit.dp(getContext(), 2) : 0;
        float cy = getHeight() / 2f + sink;
        float r = Math.min(getWidth(), getHeight()) / 2f
                - UiKit.dp(getContext(), 4);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Sombra elíptica sob a esfera (profundidade 3D).
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Theme.shade(palette.card,
                palette.dark ? -0.55 : -0.35));
        paint.setAlpha(isPressed() ? 90 : 140);
        canvas.drawOval(new RectF(cx - r * 0.82f,
                cy + r * 0.62f, cx + r * 0.82f,
                cy + r * 1.02f), paint);
        paint.setAlpha(255);
        // Esfera: degradê radial, luz do topo-esquerda.
        paint.setShader(new RadialGradient(
                cx - r * 0.38f, cy - r * 0.42f, r * 1.9f,
                new int[]{Theme.shade(palette.acc,
                        palette.dark ? 0.45 : 0.55),
                        palette.acc,
                        Theme.shade(palette.acc, -0.38)},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1, UiKit.dp(getContext(), 1)));
        paint.setColor(Theme.shade(palette.acc, -0.5));
        canvas.drawCircle(cx, cy, r, paint);
        // Brilho especular.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(110);
        canvas.drawOval(new RectF(cx - r * 0.52f,
                cy - r * 0.78f, cx - r * 0.05f,
                cy - r * 0.42f), paint);
        paint.setAlpha(255);
        // Quatro micro-pontos de cor no aro (assinatura).
        int[] colors = {palette.gBlue, palette.gRed,
                palette.gYellow, palette.gGreen};
        for (int i = 0; i < 4; i++) {
            double rad = Math.toRadians(45 + i * 90);
            paint.setColor(colors[i]);
            canvas.drawCircle(
                    cx + (float) ((r - UiKit.dp(getContext(), 3))
                            * Math.cos(rad)),
                    cy + (float) ((r - UiKit.dp(getContext(), 3))
                            * Math.sin(rad)),
                    UiKit.dp(getContext(), 2), paint);
        }
        // Glifo branco com leve sombra (relevo).
        float mw = r * 0.24f, mh = r * 0.44f;
        paint.setColor(Theme.shade(palette.acc, -0.45));
        drawMic(canvas, paint, cx,
                cy + UiKit.dp(getContext(), 1), mw, mh);
        paint.setColor(0xFFFFFFFF);
        drawMic(canvas, paint, cx, cy, mw, mh);
    }

    private void drawMic(Canvas canvas, Paint paint, float cx,
                         float cy, float mw, float mh) {
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(new RectF(cx - mw, cy - mh,
                cx + mw, cy + mh * 0.30f), mw, mw, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2, UiKit.dp(getContext(), 2)));
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawArc(new RectF(cx - mw * 1.7f, cy - mh * 0.45f,
                cx + mw * 1.7f, cy + mh * 0.95f), 15, 150,
                false, paint);
        canvas.drawLine(cx, cy + mh * 0.95f, cx,
                cy + mh * 1.28f, paint);
    }
}
