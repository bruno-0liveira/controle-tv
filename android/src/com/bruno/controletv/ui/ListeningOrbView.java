package com.bruno.controletv.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import com.bruno.controletv.theme.Theme;
import com.bruno.controletv.voice.VoiceUiState;

/**
 * Orb gigante de escuta (v3.1, pedido do Bruno: "um aviso bem
 * grande no centro do celular para mostrar que está ouvindo,
 * algo mais redondo e profissional como o Chrome utilizava o
 * Ok Google"). Arte original em canvas, inspirada — nenhum
 * asset copiado: núcleo redondo em degradê com microfone,
 * anéis concêntricos que expandem com o volume da voz
 * (RMS), quatro arcos/pontos nas cores do Google orbitando.
 *
 * Estados (VoiceUiState): ouvindo = anéis reagem à voz;
 * entendendo = arcos giram e convergem; entendi = verde com
 * ✓; erro = vermelho contido. A tela invalida ~60x/s só
 * enquanto visível; desenho leve (sem bitmap, Paints reusados).
 */
public final class ListeningOrbView extends View {
    private final java.util.function.Supplier<VoiceUiState.State>
            state;
    private final java.util.function.LongSupplier tick;
    private final Theme.Palette palette;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ListeningOrbView(Context context,
            java.util.function.Supplier<VoiceUiState.State> state,
            java.util.function.LongSupplier tick,
            Theme.Palette palette) {
        super(context);
        this.state = state;
        this.tick = tick;
        this.palette = palette;
        setContentDescription("Ouvindo seu comando de voz");
        setImportantForAccessibility(
                IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        VoiceUiState.State s = state.get();
        if (s == null) s = VoiceUiState.idle();
        long t = tick.getAsLong();
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        // Núcleo ~62% da menor dimensão; anéis/orbita usam o
        // resto sem cortar (escala máxima ~1.9 do núcleo).
        float core = Math.min(getWidth(), getHeight()) * 0.30f
                * s.orbScale(t);
        int[] colors = {palette.gBlue, palette.gRed,
                palette.gYellow, palette.gGreen};

        // Sombra sob o orb (profundidade 3D, v3.2).
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(palette.dark ? 120 : 70,
                0, 0, 0));
        canvas.drawOval(new RectF(cx - core * 0.9f,
                cy + core * 0.78f, cx + core * 0.9f,
                cy + core * 1.18f), paint);

        // Anéis concêntricos expandindo com a voz.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int ring = 0; ring < 3; ring++) {
            float r = core * s.ringScale(t, ring);
            paint.setStrokeWidth(UiKit.dp(getContext(),
                    3 - ring > 0 ? 3 - ring : 1));
            paint.setColor(withAlpha(colors[ring % 4],
                    s.ringAlpha(t, ring)));
            canvas.drawCircle(cx, cy, r, paint);
        }

        // Arcos orbitais nas 4 cores (giram/convergem).
        float orbitR = core * s.orbitRadius(t);
        float angle = s.orbitAngle(t);
        paint.setStrokeWidth(UiKit.dp(getContext(), 5));
        RectF orbitBox = new RectF(cx - orbitR, cy - orbitR,
                cx + orbitR, cy + orbitR);
        for (int i = 0; i < 4; i++) {
            paint.setColor(withAlpha(colors[i],
                    s.phase == VoiceUiState.Phase.ERROR
                            ? 0.35f : 0.9f));
            canvas.drawArc(orbitBox, angle + i * 90f, 52f,
                    false, paint);
            // Ponto na ponta de cada arco.
            double rad = Math.toRadians(angle + i * 90f + 52f);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(
                    cx + (float) (orbitR * Math.cos(rad)),
                    cy + (float) (orbitR * Math.sin(rad)),
                    UiKit.dp(getContext(), 5), paint);
            paint.setStyle(Paint.Style.STROKE);
        }

        // Núcleo: degradê radial (claro no topo-esquerda).
        int coreA;
        int coreB;
        switch (s.phase) {
            case HEARD:
                coreA = Theme.shade(palette.gGreen, 0.25);
                coreB = palette.gGreen;
                break;
            case ERROR:
                coreA = Theme.shade(palette.gRed, 0.15);
                coreB = Theme.shade(palette.gRed, -0.15);
                break;
            default:
                coreA = Theme.shade(palette.gBlue, 0.30);
                coreB = palette.gBlue;
                break;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(
                cx - core * 0.35f, cy - core * 0.4f,
                core * 1.6f,
                new int[]{coreA, coreB,
                        Theme.shade(coreB, -0.35)},
                new float[]{0f, 0.6f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, core, paint);
        paint.setShader(null);
        // Brilho especular discreto (tecnológico, profissional).
        paint.setColor(Color.argb(palette.dark ? 70 : 90,
                255, 255, 255));
        canvas.drawOval(new RectF(cx - core * 0.55f,
                cy - core * 0.78f, cx + core * 0.05f,
                cy - core * 0.30f), paint);

        // Glifo central branco: microfone / ✓ / !.
        paint.setColor(Color.WHITE);
        if (s.phase == VoiceUiState.Phase.HEARD) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(core * 0.14f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(cx - core * 0.38f, cy + core * 0.02f,
                    cx - core * 0.10f, cy + core * 0.32f, paint);
            canvas.drawLine(cx - core * 0.10f, cy + core * 0.32f,
                    cx + core * 0.42f, cy - core * 0.34f, paint);
            return;
        }
        if (s.phase == VoiceUiState.Phase.ERROR) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(new RectF(cx - core * 0.07f,
                    cy - core * 0.42f, cx + core * 0.07f,
                    cy + core * 0.14f), core * 0.07f,
                    core * 0.07f, paint);
            canvas.drawCircle(cx, cy + core * 0.38f,
                    core * 0.09f, paint);
            return;
        }
        float mw = core * 0.30f;
        float mh = core * 0.52f;
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(new RectF(cx - mw, cy - mh,
                cx + mw, cy + mh * 0.30f), mw, mw, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(core * 0.11f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawArc(new RectF(cx - mw * 1.7f, cy - mh * 0.45f,
                cx + mw * 1.7f, cy + mh * 0.95f), 15, 150,
                false, paint);
        canvas.drawLine(cx, cy + mh * 0.95f, cx,
                cy + mh * 1.30f, paint);
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255,
                Math.round(alpha * 255f)));
        return Color.argb(a, Color.red(color),
                Color.green(color), Color.blue(color));
    }
}
