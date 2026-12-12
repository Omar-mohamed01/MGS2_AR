package com.nvidia.forge;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Environment;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * MGS2 Dynamic HUD & Touch Controls.
 * Supports 5 context-aware modes with independent per-mode customizable layouts:
 *   0: EXPLORATION, 1: ARMED_AIM, 2: WALL_HANG, 3: CODEC_MENU, 4: CUTSCENE
 */
public class ControleNaTela extends View {

    public static final int OPACIDADE_PADRAO = 65;
    public static final String[] NOMES = {
        "ANALOG_E", "ANALOG_D", "DPAD",
        "A", "B", "X", "Y",
        "LB", "RB", "LT", "RT",
        "L3", "R3", "BACK", "START"
    };

    public static final int MODE_EXPLORE  = 0;
    public static final int MODE_AIM      = 1;
    public static final int MODE_WALL     = 2;
    public static final int MODE_CODEC    = 3;
    public static final int MODE_CUTSCENE = 4;

    public static final String[] MODE_LABELS = {
        "1) Exploration",
        "2) Armed / 1st-P",
        "3) Wall / Hang",
        "4) Codec / Menus",
        "5) Cutscene"
    };

    private static native int nativeGetHudMode();
    private static native String nativeGetHudDebug();
    private static boolean hudLibOk = false;
    static {
        try { System.loadLibrary("mgs2_hud"); hudLibOk = true; }
        catch (Throwable ignored) { }
    }

    public static String rotulo(String n) {
        switch (n) {
            case "DPAD": return "D-Pad";
            case "ANALOG_E": return "Left Stick (Move/Aim)";
            case "ANALOG_D": return "Right Stick (Camera)";
            case "A": return "A (Crouch / Drop / OK)";
            case "B": return "B (CQC / Knock / Back)";
            case "X": return "X (Fire / Grab)";
            case "Y": return "Y (Action / Climb / Skip)";
            case "LB": return "LB (Lock-On / Zoom)";
            case "RB": return "RB (1st-Person View)";
            case "LT": return "LT (Items / Peek L)";
            case "RT": return "RT (Weapons / Peek R)";
            case "L3": return "L3 (Lower/Raise Weapon)";
            case "R3": return "R3 (Camera / Zoom)";
            case "START": return "Start (Pause / Skip)";
            case "BACK": return "Back (Codec)";
            default: return n;
        }
    }

    private static final class BtnMeta {
        final String nome;
        final Bitmap fallback;
        final int bit;
        final Boolean gatilhoEsquerdo;
        BtnMeta(String n, Bitmap b, int bit, Boolean g) {
            nome = n; fallback = b; this.bit = bit; gatilhoEsquerdo = g;
        }
    }

    public static final class LayoutItem {
        public final String nome;
        public float cx, cy, sizeH;
        public final RectF caixa = new RectF();
        int dedo = -1;
        LayoutItem(String n, float cx, float cy, float sizeH) {
            this.nome = n; this.cx = cx; this.cy = cy; this.sizeH = sizeH;
        }
        LayoutItem copy() { return new LayoutItem(nome, cx, cy, sizeH); }
    }

    public final boolean editando;
    private final boolean dynamicEnabled;
    private int hudMode = MODE_EXPLORE;
    private String hudDebug = "";

    private final HashMap<String, BtnMeta> metaMap = new HashMap<>();
    private final HashMap<String, Bitmap> iconCache = new HashMap<>();
    private final Bitmap dpad, dpadCima, dpadBaixo, dpadEsq, dpadDir;
    private int dpadFace = 0;

    @SuppressWarnings("unchecked")
    private final List<LayoutItem>[] modeLayouts = new List[5];
    private float larg, alt;
    private int opacidade = OPACIDADE_PADRAO;
    private String selecionado;

    public interface AoSelecionar { void selecionou(String nome, float sizeH); }
    public AoSelecionar aoSelecionar;

    private int dedoDpad = -1, dedoAnalogE = -1, dedoAnalogD = -1;
    private boolean rbToggle = false;
    private float analogEx, analogEy, analogDx, analogDy;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pm = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dens;
    private boolean vibrar;

    private final Runnable pollTask = new Runnable() {
        @Override public void run() {
            if (!editando && dynamicEnabled && hudLibOk && getVisibility() == VISIBLE) {
                int m = MODE_EXPLORE;
                try { m = nativeGetHudMode(); hudDebug = nativeGetHudDebug(); } catch (Throwable ignored) { }
                if (m < 0 || m > MODE_CUTSCENE) m = MODE_EXPLORE;
                if (m != hudMode) {
                    if (m == MODE_CODEC || m == MODE_CUTSCENE) rbToggle = false;
                    soltaTudoAtivo();
                    hudMode = m;
                    aplicar();
                    invalidate();
                }
            }
            if (!editando && dynamicEnabled) postDelayed(this, 80);
        }
    };

    public ControleNaTela(Context ctx, boolean editando) {
        super(ctx);
        this.editando = editando;
        this.dynamicEnabled = editando || AjustesMGS2.dynamicHud(ctx);
        dens = getResources().getDisplayMetrics().density;
        p.setFilterBitmap(true);

        regMeta("A", bm("pad_a"), ControleMGS2.A, null);
        regMeta("B", bm("pad_b"), ControleMGS2.B, null);
        regMeta("X", bm("pad_x"), ControleMGS2.X, null);
        regMeta("Y", bm("pad_y"), ControleMGS2.Y, null);
        regMeta("LB", bm("pad_lb"), ControleMGS2.LB, null);
        regMeta("RB", bm("pad_rb"), ControleMGS2.RB, null);
        regMeta("LT", bm("pad_lt"), 0, Boolean.TRUE);
        regMeta("RT", bm("pad_rt"), 0, Boolean.FALSE);
        regMeta("START", bm("pad_start"), ControleMGS2.START, null);
        regMeta("BACK", bm("pad_back"), ControleMGS2.BACK, null);
        regMeta("L3", bm("pad_l3"), ControleMGS2.ANALOG_E, null);
        regMeta("R3", bm("pad_r3"), ControleMGS2.ANALOG_D, null);

        Bitmap mDpad = bm("mgs_dpad");
        dpad = mDpad != null ? mDpad : bm("pad_dpad");
        Bitmap mUp = bm("mgs_dpad_up"); dpadCima = mUp != null ? mUp : bm("pad_dpad_cima");
        Bitmap mDn = bm("mgs_dpad_down"); dpadBaixo = mDn != null ? mDn : bm("pad_dpad_baixo");
        Bitmap mLf = bm("mgs_dpad_left"); dpadEsq = mLf != null ? mLf : bm("pad_dpad_esq");
        Bitmap mRt = bm("mgs_dpad_right"); dpadDir = mRt != null ? mRt : bm("pad_dpad_dir");

        vibrar = AjustesMGS2.vibrar(ctx);
        carregar();
    }

    private void regMeta(String n, Bitmap b, int bit, Boolean g) {
        metaMap.put(n, new BtnMeta(n, b, bit, g));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!editando && dynamicEnabled) {
            removeCallbacks(pollTask);
            postDelayed(pollTask, 80);
        }
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(pollTask);
        super.onDetachedFromWindow();
    }

    private Bitmap bm(String n) {
        if (iconCache.containsKey(n)) return iconCache.get(n);
        Bitmap b = null;
        try {
            InputStream in = getContext().getAssets().open("controles/" + n + ".png");
            b = BitmapFactory.decodeStream(in);
            in.close();
        } catch (Exception ignored) { }
        iconCache.put(n, b);
        return b;
    }

    private List<LayoutItem> currentList() {
        int m = (dynamicEnabled && hudMode >= 0 && hudMode < 5) ? hudMode : MODE_EXPLORE;
        return modeLayouts[m];
    }

    private LayoutItem findItem(String nome) {
        for (LayoutItem it : currentList()) {
            if (it.nome.equals(nome)) return it;
        }
        return null;
    }

    private static List<LayoutItem> defaultLayout(int mode) {
        List<LayoutItem> list = new ArrayList<>();
        switch (mode) {
            case MODE_CUTSCENE:
                list.add(new LayoutItem("START", 0.915f, 0.81f, 0.19f));
                break;
            case MODE_CODEC:
                list.add(new LayoutItem("DPAD", 0.16f, 0.72f, 0.28f));
                list.add(new LayoutItem("A", 0.84f, 0.73f, 0.155f));
                list.add(new LayoutItem("B", 0.71f, 0.77f, 0.14f));
                list.add(new LayoutItem("Y", 0.84f, 0.54f, 0.14f));
                list.add(new LayoutItem("LT", 0.10f, 0.22f, 0.105f));
                list.add(new LayoutItem("RT", 0.90f, 0.22f, 0.105f));
                list.add(new LayoutItem("BACK", 0.42f, 0.91f, 0.105f));
                list.add(new LayoutItem("START", 0.58f, 0.91f, 0.105f));
                break;
            case MODE_WALL:
                list.add(new LayoutItem("ANALOG_E", 0.15f, 0.72f, 0.26f));
                list.add(new LayoutItem("Y", 0.83f, 0.54f, 0.145f));
                list.add(new LayoutItem("A", 0.83f, 0.76f, 0.145f));
                list.add(new LayoutItem("B", 0.71f, 0.66f, 0.13f));
                list.add(new LayoutItem("X", 0.93f, 0.65f, 0.145f));
                list.add(new LayoutItem("RB", 0.71f, 0.48f, 0.125f));
                list.add(new LayoutItem("LT", 0.10f, 0.22f, 0.105f));
                list.add(new LayoutItem("RT", 0.90f, 0.22f, 0.105f));
                list.add(new LayoutItem("BACK", 0.42f, 0.91f, 0.105f));
                list.add(new LayoutItem("START", 0.58f, 0.91f, 0.105f));
                break;
            case MODE_AIM:
                list.add(new LayoutItem("ANALOG_E", 0.15f, 0.72f, 0.26f));
                list.add(new LayoutItem("ANALOG_D", 0.56f, 0.72f, 0.20f));
                list.add(new LayoutItem("X", 0.83f, 0.72f, 0.175f));
                list.add(new LayoutItem("B", 0.70f, 0.78f, 0.13f));
                list.add(new LayoutItem("L3", 0.83f, 0.48f, 0.135f));
                list.add(new LayoutItem("RB", 0.71f, 0.53f, 0.125f));
                list.add(new LayoutItem("A", 0.92f, 0.39f, 0.135f));
                list.add(new LayoutItem("LT", 0.10f, 0.22f, 0.105f));
                list.add(new LayoutItem("RT", 0.90f, 0.22f, 0.105f));
                list.add(new LayoutItem("LB", 0.10f, 0.36f, 0.105f));
                list.add(new LayoutItem("BACK", 0.42f, 0.91f, 0.105f));
                list.add(new LayoutItem("START", 0.58f, 0.91f, 0.105f));
                break;
            case MODE_EXPLORE:
            default:
                list.add(new LayoutItem("ANALOG_E", 0.15f, 0.72f, 0.26f));
                list.add(new LayoutItem("ANALOG_D", 0.56f, 0.72f, 0.20f));
                list.add(new LayoutItem("X", 0.82f, 0.74f, 0.145f));
                list.add(new LayoutItem("B", 0.71f, 0.79f, 0.135f));
                list.add(new LayoutItem("A", 0.92f, 0.59f, 0.135f));
                list.add(new LayoutItem("Y", 0.82f, 0.50f, 0.135f));
                list.add(new LayoutItem("RB", 0.71f, 0.56f, 0.125f));
                list.add(new LayoutItem("LT", 0.10f, 0.22f, 0.105f));
                list.add(new LayoutItem("RT", 0.90f, 0.22f, 0.105f));
                list.add(new LayoutItem("LB", 0.10f, 0.36f, 0.105f));
                list.add(new LayoutItem("BACK", 0.42f, 0.91f, 0.105f));
                list.add(new LayoutItem("START", 0.58f, 0.91f, 0.105f));
                break;
        }
        return list;
    }

    private String iconKey(String nome) {
        switch (nome) {
            case "A":
                if (hudMode == MODE_CODEC) return "mgs_a_ok";
                if (hudMode == MODE_WALL) return "mgs_x_drop";
                if (hudMode == MODE_AIM) return "mgs_x_stand";
                return "mgs_x_crouch";
            case "B":
                if (hudMode == MODE_CODEC) return "mgs_b_back";
                if (hudMode == MODE_WALL) return "mgs_b_knock";
                return "mgs_b_cqc";
            case "X":
                return (hudMode == MODE_EXPLORE) ? "mgs_a_grab" : "mgs_a_fire";
            case "Y":
                if (hudMode == MODE_CODEC) return "mgs_y_skip_call";
                if (hudMode == MODE_WALL) return "mgs_y_climb";
                return "mgs_y_action";
            case "LT":
                return (hudMode == MODE_WALL) ? "mgs_l_peek" : "mgs_l_item";
            case "RT":
                return (hudMode == MODE_WALL) ? "mgs_r_peek" : "mgs_r_wep";
            case "RB":
                return (hudMode == MODE_AIM) ? "mgs_z_exit" : "mgs_z_fps";
            case "LB":
                return (hudMode == MODE_AIM) ? "mgs_r_zoom" : null;
            case "L3":
                return "mgs_l3_aim";
            case "R3":
                return (hudMode == MODE_AIM) ? "mgs_r_zoom" : null;
            case "START":
                return (hudMode == MODE_CUTSCENE) ? "mgs_skip" : "mgs_pause";
            case "BACK":
                return "mgs_codec";
        }
        return null;
    }

    private Bitmap iconePara(String nome, boolean apertado) {
        String key = iconKey(nome);
        if (key != null) {
            Bitmap b = bm(apertado ? key + "_pressed" : key);
            if (b != null) return b;
            b = bm(key);
            if (b != null) return b;
        }
        BtnMeta m = metaMap.get(nome);
        return m != null ? m.fallback : null;
    }

    private void soltaTudoAtivo() {
        for (LayoutItem it : currentList()) it.dedo = -1;
        dedoDpad = -1; dpadFace = 0;
        dedoAnalogE = -1; analogEx = 0f; analogEy = 0f;
        dedoAnalogD = -1; analogDx = 0f; analogDy = 0f;
        if (!rbToggle) {
            ControleMGS2.solta();
        } else {
            ControleMGS2.analogico(true, 0f, 0f);
            ControleMGS2.analogico(false, 0f, 0f);
            for (String k : metaMap.keySet()) {
                if ("RB".equals(k)) continue;
                BtnMeta m = metaMap.get(k);
                if (m != null) {
                    if (m.gatilhoEsquerdo != null) ControleMGS2.gatilho(m.gatilhoEsquerdo, 0f);
                    else ControleMGS2.botao(m.bit, false);
                }
            }
            ControleMGS2.botao(ControleMGS2.ESQUERDA, false);
            ControleMGS2.botao(ControleMGS2.DIREITA, false);
            ControleMGS2.botao(ControleMGS2.CIMA, false);
            ControleMGS2.botao(ControleMGS2.BAIXO, false);
        }
    }

    // ---- Editor API ----
    public int getEditorMode() { return hudMode; }

    public void setEditorMode(int mode) {
        if (mode < 0 || mode >= 5) return;
        hudMode = mode;
        selecionado = null;
        if (aoSelecionar != null) aoSelecionar.selecionou(null, 0.135f);
        aplicar();
        invalidate();
    }

    public List<String> missingButtonsForCurrentMode() {
        List<String> missing = new ArrayList<>();
        for (String n : NOMES) {
            if (findItem(n) == null) missing.add(n);
        }
        return missing;
    }

    public void addButton(String nome) {
        if (findItem(nome) != null) return;
        float defSize = ("DPAD".equals(nome) || "ANALOG_E".equals(nome) || "ANALOG_D".equals(nome)) ? 0.24f : 0.135f;
        LayoutItem it = new LayoutItem(nome, 0.50f, 0.50f, defSize);
        currentList().add(it);
        selecionado = nome;
        aplicar();
        if (aoSelecionar != null) aoSelecionar.selecionou(nome, it.sizeH);
        invalidate();
    }

    public boolean deleteSelected() {
        if (selecionado == null) return false;
        LayoutItem target = findItem(selecionado);
        if (target == null) return false;
        currentList().remove(target);
        selecionado = null;
        if (aoSelecionar != null) aoSelecionar.selecionou(null, 0.135f);
        invalidate();
        return true;
    }

    public void resetCurrentMode() {
        modeLayouts[hudMode] = defaultLayout(hudMode);
        selecionado = null;
        if (aoSelecionar != null) aoSelecionar.selecionou(null, 0.135f);
        aplicar();
        invalidate();
    }

    public void setSelectedSizeH(float sizeH) {
        if (selecionado == null) return;
        LayoutItem it = findItem(selecionado);
        if (it == null) return;
        it.sizeH = Math.max(0.05f, Math.min(0.40f, sizeH));
        aplicar();
        invalidate();
    }

    public int opacidade() { return opacidade; }
    public void setOpacidade(int v) { opacidade = Math.max(10, Math.min(100, v)); invalidate(); }
    public String selecionado() { return selecionado; }

    public void salvar() {
        SharedPreferences.Editor ed = AjustesMGS2.de(getContext()).edit();
        for (int m = 0; m < 5; m++) {
            StringBuilder sb = new StringBuilder();
            for (LayoutItem it : modeLayouts[m]) {
                if (sb.length() > 0) sb.append(';');
                sb.append(it.nome).append(',')
                  .append(String.format(Locale.US, "%.4f", it.cx)).append(',')
                  .append(String.format(Locale.US, "%.4f", it.cy)).append(',')
                  .append(String.format(Locale.US, "%.4f", it.sizeH));
            }
            ed.putString("hud_m_" + m, sb.toString());
        }
        ed.putInt("ctl_opacidade", opacidade);
        ed.apply();
    }

    private void carregar() {
        SharedPreferences pr = AjustesMGS2.de(getContext());
        for (int m = 0; m < 5; m++) {
            String raw = pr.getString("hud_m_" + m, null);
            if (raw == null) {
                modeLayouts[m] = defaultLayout(m);
            } else if (raw.isEmpty()) {
                modeLayouts[m] = new ArrayList<>();
            } else {
                List<LayoutItem> list = new ArrayList<>();
                for (String tok : raw.split(";")) {
                    String[] p = tok.split(",");
                    if (p.length != 4) continue;
                    try {
                        list.add(new LayoutItem(p[0], Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3])));
                    } catch (Exception ignored) { }
                }
                modeLayouts[m] = list.isEmpty() ? defaultLayout(m) : list;
            }
        }
        opacidade = pr.getInt("ctl_opacidade", OPACIDADE_PADRAO);
    }

    public String exportLayoutJson() {
        String[] keys = { "EXPLORATION", "ARMED_AIM", "WALL_HANG", "CODEC_MENU", "CUTSCENE" };
        StringBuilder sb = new StringBuilder("{\n");
        for (int m = 0; m < 5; m++) {
            sb.append("  \"").append(keys[m]).append("\": [\n");
            List<LayoutItem> list = modeLayouts[m];
            for (int i = 0; i < list.size(); i++) {
                LayoutItem it = list.get(i);
                sb.append("    { \"button\": \"").append(it.nome)
                  .append("\", \"cx\": ").append(String.format(Locale.US, "%.4f", it.cx))
                  .append(", \"cy\": ").append(String.format(Locale.US, "%.4f", it.cy))
                  .append(", \"sizeH\": ").append(String.format(Locale.US, "%.4f", it.sizeH))
                  .append(" }").append(i + 1 < list.size() ? "," : "").append("\n");
            }
            sb.append("  ]").append(m < 4 ? "," : "").append("\n");
        }
        sb.append("}\n");

        String ts = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
        String fname = "mgs2_hud_layout_" + ts + ".json";
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File out = new File(dir, fname);
        try {
            if (!dir.exists()) dir.mkdirs();
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(sb.toString().getBytes("UTF-8"));
            }
            return out.getAbsolutePath();
        } catch (Exception e) {
            File fallback = new File(getContext().getExternalFilesDir(null), fname);
            try (FileOutputStream fos = new FileOutputStream(fallback)) {
                fos.write(sb.toString().getBytes("UTF-8"));
                return fallback.getAbsolutePath();
            } catch (Exception e2) {
                return null;
            }
        }
    }

    private void aplicar() {
        if (larg <= 0f || alt <= 0f) return;
        for (LayoutItem it : currentList()) {
            float h = alt * it.sizeH;
            float w = h;
            if (!"DPAD".equals(it.nome) && !"ANALOG_E".equals(it.nome) && !"ANALOG_D".equals(it.nome)) {
                Bitmap b = iconePara(it.nome, false);
                if (b != null && b.getHeight() > 0) {
                    w = h * ((float) b.getWidth() / (float) b.getHeight());
                }
            }
            float cx = Math.max(w / 2f, Math.min(Math.max(w / 2f, larg - w / 2f), larg * it.cx));
            float cy = Math.max(h / 2f, Math.min(Math.max(h / 2f, alt - h / 2f), alt * it.cy));
            it.caixa.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
        }
    }

    @Override protected void onSizeChanged(int l, int a, int ol, int oa) {
        super.onSizeChanged(l, a, ol, oa);
        larg = l; alt = a;
        aplicar();
    }

    private float dp(float v) { return v * dens; }

    private void desenhar(Canvas c, Bitmap b, RectF r, boolean apertado) {
        if (b == null) return;
        p.setAlpha(apertado ? 255 : Math.max(0, Math.min(255, opacidade * 255 / 100)));
        float enc = apertado ? r.width() * 0.06f : 0f;
        c.drawBitmap(b, null, new RectF(r.left + enc, r.top + enc, r.right - enc, r.bottom - enc), p);
    }

    @Override protected void onDraw(Canvas c) {
        if (editando) drawGrid(c);
        for (LayoutItem it : currentList()) {
            if ("DPAD".equals(it.nome)) {
                Bitmap face = dpadFace == 1 ? dpadCima : dpadFace == 2 ? dpadBaixo : dpadFace == 3 ? dpadEsq : dpadFace == 4 ? dpadDir : dpad;
                desenhar(c, face, it.caixa, dedoDpad >= 0);
            } else if ("ANALOG_E".equals(it.nome)) {
                analogico(c, it.caixa, analogEx, analogEy, dedoAnalogE >= 0);
            } else if ("ANALOG_D".equals(it.nome)) {
                analogico(c, it.caixa, analogDx, analogDy, dedoAnalogD >= 0);
            } else {
                boolean ativo = it.dedo >= 0 || ("RB".equals(it.nome) && rbToggle);
                desenhar(c, iconePara(it.nome, ativo), it.caixa, ativo);
            }
        }
        if (editando) molduras(c);
        else if (dynamicEnabled && hudDebug != null && !hudDebug.isEmpty()) {
            pm.setStyle(Paint.Style.FILL);
            pm.setTextSize(dp(10f));
            pm.setTextAlign(Paint.Align.CENTER);
            pm.setColor(0xBB2EE6A8);
            c.drawText("M" + hudMode + " | " + hudDebug, larg / 2f, dp(16f), pm);
        }
    }

    private void drawGrid(Canvas c) {
        pg.setStyle(Paint.Style.STROKE);
        pg.setStrokeWidth(dp(0.8f));
        pg.setColor(0x1C2EE6A8);
        float step = dp(42f);
        for (float x = step; x < larg; x += step) c.drawLine(x, 0, x, alt, pg);
        for (float y = step; y < alt; y += step) c.drawLine(0, y, larg, y, pg);
    }

    private void molduras(Canvas c) {
        pm.setStyle(Paint.Style.STROKE);
        for (LayoutItem it : currentList()) {
            boolean sel = it.nome.equals(selecionado);
            pm.setStrokeWidth(dp(sel ? 2.2f : 1f));
            pm.setColor(sel ? 0xFF2EE6A8 : 0x44FFFFFF);
            c.drawRect(it.caixa, pm);
        }
    }

    private int alfa(int base, float a) { return (Math.max(0, Math.min(255, (int) (base * a))) << 24); }

    private void analogico(Canvas c, RectF r, float dx, float dy, boolean ativo) {
        float cx = r.centerX(), cy = r.centerY();
        float raio = Math.min(r.width(), r.height()) / 2f;
        float a = (opacidade / 100f) * (ativo ? 1.0f : 0.72f);
        p.setAlpha(255);
        p.setStyle(Paint.Style.FILL);
        p.setColor(alfa(180, a));
        c.drawCircle(cx, cy, raio, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.6f));
        p.setColor(alfa(160, a) | 0x2EE6A8);
        c.drawCircle(cx, cy, raio - dp(1f), p);
        float passeio = raio * 0.40f;
        float kx = cx + dx * passeio, ky = cy + dy * passeio, raioK = raio * 0.50f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(alfa(170, a) | 0x13201E);
        c.drawCircle(kx, ky, raioK, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.4f));
        p.setColor(alfa(210, a) | 0x2EE6A8);
        c.drawCircle(kx, ky, raioK - dp(0.8f), p);
        p.setStyle(Paint.Style.FILL);
    }

    private boolean acerta(RectF r, float x, float y) {
        float f = dp(8f);
        return x >= r.left - f && x <= r.right + f && y >= r.top - f && y <= r.bottom + f;
    }

    private int dedoArrasto = -1;
    private float arrDx, arrDy;
    private boolean pincando;
    private float pincaDist0 = 1f, pincaSize0 = 0.135f;

    private LayoutItem acharElemento(float x, float y) {
        List<LayoutItem> list = currentList();
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).caixa.contains(x, y)) return list.get(i);
        for (int i = list.size() - 1; i >= 0; i--) if (acerta(list.get(i).caixa, x, y)) return list.get(i);
        return null;
    }

    private static float distancia(MotionEvent e) {
        return e.getPointerCount() < 2 ? 0f : (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
    }

    private boolean editarToque(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                LayoutItem it = acharElemento(e.getX(), e.getY());
                selecionado = it != null ? it.nome : null;
                if (aoSelecionar != null) aoSelecionar.selecionou(selecionado, it != null ? it.sizeH : 0.135f);
                if (it != null) {
                    dedoArrasto = e.getPointerId(0);
                    arrDx = it.caixa.centerX() - e.getX();
                    arrDy = it.caixa.centerY() - e.getY();
                }
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                LayoutItem it = selecionado != null ? findItem(selecionado) : null;
                if (it != null && e.getPointerCount() == 2) {
                    pincando = true;
                    pincaDist0 = Math.max(1f, distancia(e));
                    pincaSize0 = it.sizeH;
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                LayoutItem it = selecionado != null ? findItem(selecionado) : null;
                if (it == null) return true;
                if (pincando && e.getPointerCount() >= 2) {
                    it.sizeH = Math.max(0.05f, Math.min(0.40f, pincaSize0 * distancia(e) / pincaDist0));
                    aplicar();
                    if (aoSelecionar != null) aoSelecionar.selecionou(it.nome, it.sizeH);
                } else if (!pincando && dedoArrasto >= 0) {
                    int i = e.findPointerIndex(dedoArrasto);
                    if (i >= 0 && larg > 0f && alt > 0f) {
                        it.cx = Math.max(0.02f, Math.min(0.98f, (e.getX(i) + arrDx) / larg));
                        it.cy = Math.max(0.02f, Math.min(0.98f, (e.getY(i) + arrDy) / alt));
                        aplicar();
                    }
                }
                break;
            }
            case MotionEvent.ACTION_POINTER_UP:
                if (e.getPointerCount() - 1 < 2) { pincando = false; dedoArrasto = -1; }
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                pincando = false; dedoArrasto = -1;
                break;
        }
        invalidate();
        return true;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (editando) return editarToque(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                pegar(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) mover(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP: case MotionEvent.ACTION_CANCEL: {
                int i = e.getActionIndex();
                soltar(e.getPointerId(i));
                if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) soltaTudoAtivo();
                break;
            }
        }
        invalidate();
        return true;
    }

    private void toque() { if (vibrar) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); }

    private void pegar(int dedo, float x, float y) {
        for (LayoutItem it : currentList()) {
            if (!acerta(it.caixa, x, y)) continue;
            if ("DPAD".equals(it.nome)) { dedoDpad = dedo; cruzeta(it.caixa, x, y); toque(); return; }
            if ("ANALOG_E".equals(it.nome)) { dedoAnalogE = dedo; mover(dedo, x, y); return; }
            if ("ANALOG_D".equals(it.nome)) { dedoAnalogD = dedo; mover(dedo, x, y); return; }
            if ("RB".equals(it.nome) && it.dedo < 0) {
                rbToggle = !rbToggle;
                it.dedo = dedo;
                ControleMGS2.botao(ControleMGS2.RB, rbToggle);
                toque();
                return;
            }
            if (it.dedo < 0) {
                it.dedo = dedo;
                BtnMeta m = metaMap.get(it.nome);
                if (m != null) {
                    if (m.gatilhoEsquerdo != null) ControleMGS2.gatilho(m.gatilhoEsquerdo, 1f);
                    else ControleMGS2.botao(m.bit, true);
                }
                toque();
                return;
            }
        }
    }

    private void mover(int dedo, float x, float y) {
        if (dedo == dedoDpad) {
            LayoutItem it = findItem("DPAD");
            if (it != null) cruzeta(it.caixa, x, y);
        } else if (dedo == dedoAnalogE) {
            LayoutItem it = findItem("ANALOG_E");
            if (it != null) {
                analogEx = clamp((x - it.caixa.centerX()) / (it.caixa.width() / 2f));
                analogEy = clamp((y - it.caixa.centerY()) / (it.caixa.height() / 2f));
                limitar(true);
            }
        } else if (dedo == dedoAnalogD) {
            LayoutItem it = findItem("ANALOG_D");
            if (it != null) {
                analogDx = clamp((x - it.caixa.centerX()) / (it.caixa.width() / 2f));
                analogDy = clamp((y - it.caixa.centerY()) / (it.caixa.height() / 2f));
                limitar(false);
            }
        }
    }

    private static float clamp(float v) { return Math.max(-1f, Math.min(1f, v)); }

    private void limitar(boolean esquerdo) {
        float x = esquerdo ? analogEx : analogDx, y = esquerdo ? analogEy : analogDy;
        float m = (float) Math.hypot(x, y);
        if (m > 1f) { x /= m; y /= m; }
        if (esquerdo) { analogEx = x; analogEy = y; } else { analogDx = x; analogDy = y; }
        ControleMGS2.analogico(esquerdo, x, y);
    }

    private void cruzeta(RectF r, float x, float y) {
        float fx = (x - r.centerX()) / (r.width() / 2f);
        float fy = (y - r.centerY()) / (r.height() / 2f);
        float lim = 0.32f;
        ControleMGS2.botao(ControleMGS2.ESQUERDA, fx < -lim);
        ControleMGS2.botao(ControleMGS2.DIREITA, fx > lim);
        ControleMGS2.botao(ControleMGS2.CIMA, fy < -lim);
        ControleMGS2.botao(ControleMGS2.BAIXO, fy > lim);
        if (Math.abs(fx) < lim && Math.abs(fy) < lim) dpadFace = 0;
        else if (Math.abs(fx) >= Math.abs(fy)) dpadFace = fx < 0 ? 3 : 4;
        else dpadFace = fy < 0 ? 1 : 2;
    }

    private void soltar(int dedo) {
        if (dedo == dedoDpad) {
            dedoDpad = -1; dpadFace = 0;
            ControleMGS2.botao(ControleMGS2.ESQUERDA, false); ControleMGS2.botao(ControleMGS2.DIREITA, false);
            ControleMGS2.botao(ControleMGS2.CIMA, false); ControleMGS2.botao(ControleMGS2.BAIXO, false);
        }
        if (dedo == dedoAnalogE) { dedoAnalogE = -1; analogEx = 0f; analogEy = 0f; ControleMGS2.analogico(true, 0f, 0f); }
        if (dedo == dedoAnalogD) { dedoAnalogD = -1; analogDx = 0f; analogDy = 0f; ControleMGS2.analogico(false, 0f, 0f); }
        for (LayoutItem it : currentList()) {
            if (it.dedo == dedo) {
                it.dedo = -1;
                if (!"RB".equals(it.nome)) {
                    BtnMeta m = metaMap.get(it.nome);
                    if (m != null) {
                        if (m.gatilhoEsquerdo != null) ControleMGS2.gatilho(m.gatilhoEsquerdo, 0f);
                        else ControleMGS2.botao(m.bit, false);
                    }
                }
            }
        }
    }
}
