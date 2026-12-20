package com.nvidia.forge;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * MGS2 HD Android Wrapper Entrypoint (Clean Portrait Launcher + Dynamic HUD Gameplay).
 */
public class ArranqueTelaCheiaMGS2HD extends Activity {
    private static boolean registrado;
    private static final String SPLASH = "com.nvidia.forge.NvidiaSplashVideoActivity";
    private static final String JOGO = "com.nvidia.forge.MainActivity";

    static void telaCheia(Activity a) {
        Window w = a.getWindow();
        w.setBackgroundDrawableResource(android.R.color.black);
        w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        imersivo(w.getDecorView());
    }

    @SuppressWarnings("deprecation")
    static void imersivo(View d) {
        d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.view.WindowInsetsController c = d.getWindowInsetsController();
                if (c != null) {
                    c.hide(android.view.WindowInsets.Type.statusBars() | android.view.WindowInsets.Type.navigationBars());
                    c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } catch (Throwable ignored) { }
        }
    }

    static void centralizaVideo(Activity a) {
        int id = a.getResources().getIdentifier("videoview", "id", a.getPackageName());
        View v = id != 0 ? a.findViewById(id) : null;
        if (v != null && v.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
            if (lp.gravity != Gravity.CENTER) { lp.gravity = Gravity.CENTER; v.setLayoutParams(lp); }
        }
        View raiz = a.findViewById(android.R.id.content);
        if (raiz != null) raiz.setBackgroundColor(Color.BLACK);
    }

    private static ControleNaTela sobreposto;
    private static InputManager.InputDeviceListener ouvinte;

    static void atualizaControles(Activity a) {
        if (sobreposto == null) return;
        String modo = AjustesMGS2.controles(a);
        boolean mostra = AjustesMGS2.CONTROLES_SEMPRE.equals(modo)
                || (AjustesMGS2.CONTROLES_AUTO.equals(modo) && !ControleMGS2.temControleFisico());
        if (!mostra && sobreposto.getVisibility() == View.VISIBLE) { ControleMGS2.solta(); ControleMGS2.esquece(); }
        if (mostra) ControleMGS2.conecta();
        sobreposto.setVisibility(mostra ? View.VISIBLE : View.GONE);
    }

    static void poeControles(final Activity a) {
        if (sobreposto != null && sobreposto.getContext() == a) { atualizaControles(a); return; }
        if (AjustesMGS2.CONTROLES_NUNCA.equals(AjustesMGS2.controles(a))) return;
        sobreposto = new ControleNaTela(a, false);
        a.addContentView(sobreposto, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        InputManager im = (InputManager) a.getSystemService(Context.INPUT_SERVICE);
        if (im != null && ouvinte == null) {
            ouvinte = new InputManager.InputDeviceListener() {
                @Override public void onInputDeviceAdded(int id) { atualizaControles(a); }
                @Override public void onInputDeviceRemoved(int id) { atualizaControles(a); }
                @Override public void onInputDeviceChanged(int id) { atualizaControles(a); }
            };
            im.registerInputDeviceListener(ouvinte, new Handler(Looper.getMainLooper()));
        }
        atualizaControles(a);
    }

    static void taxaDaTela(Activity a) {
        if (Build.VERSION.SDK_INT < 30) return;
        int fps = AjustesMGS2.taxaTela(a);
        int id = a.getResources().getIdentifier("surfaceview", "id", a.getPackageName());
        View v = id != 0 ? a.findViewById(id) : null;
        if (!(v instanceof SurfaceView)) v = acharSurface(a.getWindow().getDecorView());
        if (v instanceof SurfaceView) {
            Surface s = ((SurfaceView) v).getHolder().getSurface();
            try { if (s != null && s.isValid()) s.setFrameRate(fps > 0 ? fps : 0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT); }
            catch (Throwable t) { }
        }
    }

    private static View acharSurface(View v) {
        if (v instanceof SurfaceView) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { View r = acharSurface(g.getChildAt(i)); if (r != null) return r; }
        }
        return null;
    }

    private static void registra(Application app) {
        if (registrado) return;
        registrado = true;
        LogArquivo.inicia(app);
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) { telaCheia(a); }
            @Override public void onActivityStarted(Activity a) { }
            @Override public void onActivityResumed(final Activity a) {
                final View d = a.getWindow().getDecorView();
                imersivo(d);
                d.setOnSystemUiVisibilityChangeListener(new View.OnSystemUiVisibilityChangeListener() {
                    @Override public void onSystemUiVisibilityChange(int v) {
                        if ((v & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) imersivo(d);
                    }
                });
                final String nome = a.getClass().getName();
                d.post(new Runnable() { @Override public void run() {
                    if (SPLASH.equals(nome)) centralizaVideo(a);
                    if (JOGO.equals(nome)) { poeControles(a); taxaDaTela(a); MedidorFps.poe(a); }
                    imersivo(d);
                } });
            }
            @Override public void onActivityPaused(Activity a) {
                if (JOGO.equals(a.getClass().getName())) ControleMGS2.solta();
            }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) {
                if (sobreposto != null && sobreposto.getContext() == a) sobreposto = null;
            }
        });
    }

    private float dens;
    private boolean noMenu = true;

    private int dp(float v) { return (int) (v * dens + 0.5f); }

    private Button botao(String txt, boolean principal) {
        Button b = new Button(this);
        b.setText(txt);
        b.setAllCaps(true);
        b.setTextColor(principal ? 0xFF04140F : TelaAjustes.TEXTO);
        b.setTextSize(principal ? 16 : 14);
        b.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        b.setLetterSpacing(0.10f);
        b.setStateListAnimator(null);
        android.graphics.drawable.StateListDrawable st = new android.graphics.drawable.StateListDrawable();
        st.addState(new int[] { android.R.attr.state_pressed }, TelaAjustes.caixa(principal ? TelaAjustes.VERDE_BOTAO : TelaAjustes.VERDE_ESCURO, TelaAjustes.VERDE, 8, dens));
        st.addState(new int[] { android.R.attr.state_focused }, TelaAjustes.caixa(principal ? TelaAjustes.VERDE : TelaAjustes.VERDE_ESCURO, 0xFFFFFFFF, 8, dens));
        st.addState(new int[] {}, TelaAjustes.caixa(principal ? TelaAjustes.VERDE : 0xFF0E1816, principal ? 0 : TelaAjustes.BORDA, 8, dens));
        b.setBackground(st);
        b.setPadding(dp(24), dp(11), dp(24), dp(11));
        b.setMinWidth(dp(120));
        return b;
    }

        private static native boolean nativeDumpRam(String path);

    @Override
    protected void onCreate(Bundle b) {
        registra(getApplication());
        super.onCreate(b);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        telaCheia(this);
        dens = getResources().getDisplayMetrics().density;
        AjustesMGS2.gravaNativo(this);
        android.content.BroadcastReceiver dumpRx = new android.content.BroadcastReceiver() {
            @Override public void onReceive(android.content.Context c, android.content.Intent intent) {
                final String tag = intent.getStringExtra("tag");
                final String name = "dump_" + (tag != null && !tag.isEmpty() ? tag : "ram") + ".bin";
                new Thread(new Runnable() {
                    @Override public void run() {
                        try { System.loadLibrary("mgs2_hud"); } catch (Throwable ignored) {}
                        java.io.File dir = getExternalFilesDir(null);
                        if (dir == null) return;
                        String out = new java.io.File(dir, name).getAbsolutePath();
                        boolean ok = false;
                        try { ok = nativeDumpRam(out); } catch (Throwable ignored) {}
                        LogArquivo.anexa("DUMP " + name + " -> " + ok + " (" + out + ")");
                    }
                }).start();
            }
        };
        android.content.IntentFilter dumpFilter = new android.content.IntentFilter("com.nvidia.forge.DUMP_RAM");
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(dumpRx, dumpFilter, 2);
        else registerReceiver(dumpRx, dumpFilter);
        montaMenu();
    }

    // ---------------- Master Collection style launcher (MGS2: Sons of Liberty) ----------------
    private static final int MC_TINTA = 0xFF101316;
    private static final int MC_CYAN = 0xFF3E89A6;      // MGS2 steel-cyan accent
    private static final int MC_CYAN_DARK = 0xFF2D6A82;
    private final java.util.HashMap<String, Typeface> mcFontes = new java.util.HashMap<String, Typeface>();
    private boolean mcMostrarInicio = true;

    private Typeface mcFonte(String nome, Typeface fb) {
        if (mcFontes.containsKey(nome)) return mcFontes.get(nome);
        Typeface tf = fb;
        try { tf = Typeface.createFromAsset(getAssets(), "fonts/" + nome); } catch (Exception ignore) { }
        mcFontes.put(nome, tf);
        return tf;
    }

    private android.graphics.Bitmap mcAssetBmp(String rel) {
        try {
            java.io.InputStream is = getAssets().open(rel);
            android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeStream(is);
            is.close();
            return bm;
        } catch (Exception e) { return null; }
    }

    /** Big faint watermark "2" behind the right header (properly measured so it never pushes buttons down). */
    private static class NumeroFundoMGS2 extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Rect r = new android.graphics.Rect();
        NumeroFundoMGS2(Context c, Typeface tf) { super(c); p.setTypeface(tf); p.setColor(0x22000000); }
        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            int h = MeasureSpec.getMode(hSpec) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(hSpec) : 0;
            setMeasuredDimension(w, h);
        }
        @Override
        protected void onDraw(android.graphics.Canvas c) {
            float W = getWidth(), H = getHeight();
            if (W <= 0 || H <= 0) return;
            p.setTextSize(H);
            p.getTextBounds("2", 0, 1, r);
            float alvo = Math.min(H * 0.96f, W * 0.95f * r.height() / Math.max(1, r.width()));
            p.setTextSize(H * alvo / Math.max(1, r.height()));
            p.getTextBounds("2", 0, 1, r);
            float x = W - r.width() - r.left - W * 0.02f;
            float y = (H + r.height()) * 0.5f - r.bottom;
            c.drawText("2", x, y, p);
        }
    }

    /** Vertical tactical logo strip for the left edge of the MGS2 launcher. */
    private static class LogoVerticalMGS2 extends View {
        private final android.graphics.Paint pMain = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint pSub = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint pNum = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final float d;
        LogoVerticalMGS2(Context c, Typeface anton, Typeface fira, float dens) {
            super(c); this.d = dens;
            pMain.setTypeface(anton); pMain.setColor(MC_TINTA); pMain.setTextAlign(android.graphics.Paint.Align.CENTER);
            pSub.setTypeface(fira); pSub.setColor(0xFF3E454C); pSub.setTextAlign(android.graphics.Paint.Align.CENTER);
            pNum.setTypeface(anton); pNum.setColor(MC_CYAN); pNum.setTextAlign(android.graphics.Paint.Align.CENTER);
        }
        @Override
        protected void onDraw(android.graphics.Canvas c) {
            float W = getWidth(), H = getHeight();
            if (W <= 0 || H <= 0) return;
            c.drawColor(Color.WHITE);
            c.save();
            c.translate(W * 0.50f, H * 0.50f);
            c.rotate(90f);
            pSub.setTextSize(7.5f * d);
            pSub.setLetterSpacing(0.32f);
            c.drawText("TACTICAL ESPIONAGE ACTION", 0, -14f * d, pSub);
            pMain.setTextSize(26f * d);
            c.drawText("METAL GEAR SOLID", -14f * d, 11f * d, pMain);
            pNum.setTextSize(30f * d);
            c.drawText("2", 104f * d, 11f * d, pNum);
            pSub.setTextSize(8.5f * d);
            pSub.setLetterSpacing(0.35f);
            c.drawText("SONS OF LIBERTY", 0, 26f * d, pSub);
            c.restore();
        }
    }

    private Button mcBotaoItem(String texto, boolean principal) {
        final Button b = new Button(this);
        b.setText(texto);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setTextSize(15);
        b.setTypeface(mcFonte("FiraSans-SemiBold.ttf", Typeface.create("sans-serif-medium", Typeface.BOLD)));
        b.setTextColor(principal ? Color.WHITE : MC_TINTA);
        b.setPadding(dp(16), dp(9), dp(16), dp(9));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setStateListAnimator(null);

        android.graphics.drawable.StateListDrawable st = new android.graphics.drawable.StateListDrawable();
        android.graphics.drawable.GradientDrawable pr = new android.graphics.drawable.GradientDrawable();
        pr.setColor(principal ? MC_CYAN_DARK : 0xFFE9F1F4);
        pr.setStroke(dp(2), MC_TINTA);
        android.graphics.drawable.GradientDrawable nm = new android.graphics.drawable.GradientDrawable();
        nm.setColor(principal ? MC_CYAN : Color.WHITE);
        nm.setStroke(dp(2), principal ? MC_CYAN : MC_TINTA);
        st.addState(new int[] { android.R.attr.state_pressed }, pr);
        st.addState(new int[] {}, nm);
        b.setBackground(st);

        b.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN)
                    v.animate().scaleX(0.985f).scaleY(0.96f).setDuration(70).start();
                else if (e.getAction() == android.view.MotionEvent.ACTION_UP || e.getAction() == android.view.MotionEvent.ACTION_CANCEL)
                    v.animate().scaleX(1f).scaleY(1f).setDuration(130).start();
                return false;
            }
        });
        return b;
    }

    private LinearLayout mcNovaTelaBranca(String titulo, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setBackgroundColor(Color.WHITE);
        r.setPadding(dp(26), dp(18), dp(26), dp(14));
        TextView tv = new TextView(this);
        tv.setText(titulo);
        tv.setTextColor(MC_TINTA);
        tv.setTextSize(26);
        tv.setTypeface(mcFonte("Anton-Regular.ttf", Typeface.create("sans-serif-black", Typeface.NORMAL)));
        r.addView(tv);
        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(0xFF4A535C);
        s.setTextSize(11.5f);
        s.setTypeface(mcFonte("FiraSans-Regular.ttf", Typeface.DEFAULT));
        s.setPadding(0, dp(2), 0, dp(8));
        r.addView(s);
        View sep = new View(this);
        sep.setBackgroundColor(MC_TINTA);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.bottomMargin = dp(10);
        r.addView(sep, lp);
        return r;
    }

    private void mcAnimaPagina(View v) {
        v.setAlpha(0f);
        v.setTranslationY(dp(10));
        v.animate().alpha(1f).translationY(0f).setDuration(240).start();
    }

    private void montaMenu() {
        noMenu = true;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        LinearLayout linha = new LinearLayout(this);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        linha.setBackgroundColor(Color.WHITE);

        // ---- Left side: vertical MGS2 title strip + Shinkawa artwork
        FrameLayout esq = new FrameLayout(this);
        esq.setBackgroundColor(Color.WHITE);
        linha.addView(esq, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 58f));

        android.widget.ImageView arte = new android.widget.ImageView(this);
        arte.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        android.graphics.Bitmap bm = mcAssetBmp("launcher/art1.jpg");
        if (bm != null) arte.setImageBitmap(bm);
        FrameLayout.LayoutParams artLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        artLp.leftMargin = dp(68);
        esq.addView(arte, artLp);

        LogoVerticalMGS2 logo = new LogoVerticalMGS2(this,
                mcFonte("Anton-Regular.ttf", Typeface.create("sans-serif-black", Typeface.NORMAL)),
                mcFonte("FiraSans-Regular.ttf", Typeface.DEFAULT),
                dens);
        esq.addView(logo, new FrameLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));

        // ---- Vertical crisp divider
        View reta = new View(this);
        reta.setBackgroundColor(MC_TINTA);
        linha.addView(reta, new LinearLayout.LayoutParams(dp(2), ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- Right side: fits 100% with ZERO scroll
        LinearLayout dir = new LinearLayout(this);
        dir.setOrientation(LinearLayout.VERTICAL);
        dir.setGravity(Gravity.CENTER_VERTICAL);
        dir.setPadding(dp(16), dp(6), dp(22), dp(6));
        linha.addView(dir, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 42f));

        FrameLayout cabeca = new FrameLayout(this);
        cabeca.addView(new NumeroFundoMGS2(this, mcFonte("Anton-Regular.ttf", Typeface.create("sans-serif-black", Typeface.NORMAL))),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout cab = new LinearLayout(this);
        cab.setOrientation(LinearLayout.VERTICAL);
        cabeca.addView(cab, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dir.addView(cabeca, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView ano = new TextView(this);
        ano.setText("2007 / 2009");
        ano.setTextColor(MC_TINTA);
        ano.setTextSize(34);
        ano.setTypeface(mcFonte("Anton-Regular.ttf", Typeface.create("sans-serif-black", Typeface.NORMAL)));
        ano.setIncludeFontPadding(false);
        cab.addView(ano);

        TextView sub = new TextView(this);
        sub.setText("Tanker Chapter\nPlant Chapter");
        sub.setTextColor(MC_CYAN_DARK);
        sub.setTextSize(12.5f);
        sub.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        cab.addView(sub);

        View linhaCab = new View(this);
        linhaCab.setBackgroundColor(MC_TINTA);
        LinearLayout.LayoutParams lph = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lph.topMargin = dp(4);
        cab.addView(linhaCab, lph);

        TextView resumo = new TextView(this);
        resumo.setText("Solid Snake infiltrates a tanker hiding Metal Gear RAY, then Raiden takes command on the Big Shell to uncover the Patriots.");
        resumo.setTextColor(0xFF2E353C);
        resumo.setTextSize(10.5f);
        resumo.setTypeface(mcFonte("FiraSans-Regular.ttf", Typeface.DEFAULT));
        resumo.setLineSpacing(0f, 1.06f);
        resumo.setPadding(0, dp(4), 0, dp(5));
        cab.addView(resumo);

        View separa = new View(this);
        separa.setBackgroundColor(MC_TINTA);
        LinearLayout.LayoutParams lps = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lps.bottomMargin = dp(6);
        dir.addView(separa, lps);

        Button bPlay = mcBotaoItem("Play", true);
        Button bSet = mcBotaoItem("Settings", false);
        Button bMods = mcBotaoItem("Mods & Localization", false);
        Button bSaves = mcBotaoItem("Save Files", false);

        LinearLayout.LayoutParams lpi = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpi.bottomMargin = dp(4);
        dir.addView(bPlay, lpi);
        dir.addView(bSet, lpi);
        dir.addView(bMods, lpi);
        dir.addView(bSaves, lpi);

        bPlay.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { jogar(); } });
        bSet.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { abreAjustesMC(); } });
        bMods.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { abreModsMC(); } });
        bSaves.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { abreSavesMC(); } });

        boolean pronto = ExtratorObb.pronto(this);
        LinearLayout sit = new LinearLayout(this);
        sit.setGravity(Gravity.CENTER_VERTICAL);
        sit.setPadding(0, dp(3), 0, 0);
        View ponto = new View(this);
        android.graphics.drawable.GradientDrawable bola = new android.graphics.drawable.GradientDrawable();
        bola.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bola.setColor(pronto ? MC_CYAN : 0xFFD99A1E);
        ponto.setBackground(bola);
        LinearLayout.LayoutParams lpp = new LinearLayout.LayoutParams(dp(7), dp(7));
        lpp.rightMargin = dp(7);
        sit.addView(ponto, lpp);
        TextView est = new TextView(this);
        est.setText(pronto ? "Game data: ready" : "Game data: extract on first launch");
        est.setTextColor(0xFF4A535C);
        est.setTextSize(10.5f);
        est.setTypeface(mcFonte("FiraSans-Regular.ttf", Typeface.DEFAULT));
        sit.addView(est);
        dir.addView(sit);

        final FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.WHITE);
        raiz.addView(linha, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (mcMostrarInicio) {
            mcMostrarInicio = false;
            reta.setAlpha(0f);
            dir.setAlpha(0f);
            dir.setTranslationX(dp(24));

            final FrameLayout ini = new FrameLayout(this);
            ini.setBackgroundColor(0xEEFFFFFF);
            ini.setClickable(true);
            ini.setFocusable(true);

            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);

            TextView t1 = new TextView(this);
            t1.setText("METAL GEAR SOLID 2");
            t1.setTextColor(MC_TINTA);
            t1.setTextSize(34);
            t1.setTypeface(mcFonte("Anton-Regular.ttf", Typeface.create("sans-serif-black", Typeface.NORMAL)));
            t1.setLetterSpacing(0.04f);
            box.addView(t1);

            TextView t2 = new TextView(this);
            t2.setText("SONS OF LIBERTY");
            t2.setTextColor(MC_CYAN_DARK);
            t2.setTextSize(13);
            t2.setTypeface(mcFonte("FiraSans-SemiBold.ttf", Typeface.DEFAULT_BOLD));
            t2.setLetterSpacing(0.32f);
            t2.setPadding(0, dp(2), 0, dp(22));
            box.addView(t2);

            final TextView tap = new TextView(this);
            tap.setText("TAP TO START");
            tap.setTextColor(Color.WHITE);
            tap.setTextSize(13);
            tap.setTypeface(mcFonte("FiraSans-SemiBold.ttf", Typeface.DEFAULT_BOLD));
            tap.setLetterSpacing(0.22f);
            tap.setPadding(dp(26), dp(9), dp(26), dp(9));
            android.graphics.drawable.GradientDrawable tbg = new android.graphics.drawable.GradientDrawable();
            tbg.setColor(MC_CYAN);
            tbg.setStroke(dp(2), MC_TINTA);
            tap.setBackground(tbg);
            box.addView(tap);

            final android.animation.ObjectAnimator pulse = android.animation.ObjectAnimator.ofFloat(tap, "alpha", 1f, 0.35f);
            pulse.setDuration(850);
            pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pulse.start();

            ini.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            raiz.addView(ini, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            ini.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pulse.cancel();
                    ini.setClickable(false);
                    ini.animate().alpha(0f).setDuration(260).withEndAction(new Runnable() {
                        @Override public void run() { raiz.removeView(ini); }
                    }).start();
                    reta.animate().alpha(1f).setDuration(240).start();
                    dir.animate().alpha(1f).translationX(0f).setStartDelay(80).setDuration(300).start();
                }
            });
        } else {
            dir.setAlpha(0f);
            dir.setTranslationX(dp(18));
            dir.animate().alpha(1f).translationX(0f).setDuration(260).start();
        }

        setContentView(raiz);
        imersivo(getWindow().getDecorView());
    }

    private interface McIntPick { void pick(int idx); }
    private interface McBoolPick { void pick(boolean on); }

    private LinearLayout mcCriaSecao(final LinearLayout pai, String titulo) {
        final LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setStroke(dp(2), MC_TINTA);
        wrap.setBackground(bg);
        LinearLayout.LayoutParams lpw = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpw.bottomMargin = dp(8);
        pai.addView(wrap, lpw);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(12), dp(9), dp(12), dp(9));
        hdr.setBackgroundColor(0xFFF1F5F7);

        final TextView sign = new TextView(this);
        sign.setText("+");
        sign.setTextColor(MC_CYAN);
        sign.setTextSize(16);
        sign.setTypeface(Typeface.DEFAULT_BOLD);
        sign.setPadding(0, 0, dp(8), 0);
        hdr.addView(sign);

        TextView tv = new TextView(this);
        tv.setText(titulo);
        tv.setTextColor(MC_TINTA);
        tv.setTextSize(13);
        tv.setTypeface(mcFonte("Anton-Regular.ttf", Typeface.create("sans-serif-black", Typeface.NORMAL)));
        tv.setLetterSpacing(0.05f);
        hdr.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        wrap.addView(hdr);

        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), dp(6), dp(12), dp(10));
        body.setVisibility(View.GONE);
        wrap.addView(body);

        hdr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                android.transition.TransitionManager.beginDelayedTransition(pai);
                boolean abrir = body.getVisibility() != View.VISIBLE;
                body.setVisibility(abrir ? View.VISIBLE : View.GONE);
                sign.setText(abrir ? "\u2212" : "+");
            }
        });
        return body;
    }

    private void mcAddDrop(final LinearLayout pai, String label, final String[] opts, int selIdx, final McIntPick cb) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lpb = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpb.topMargin = dp(4);
        lpb.bottomMargin = dp(4);
        pai.addView(box, lpb);

        final int[] cur = { Math.max(0, Math.min(opts.length - 1, selIdx)) };

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(8), dp(10), dp(8));
        android.graphics.drawable.GradientDrawable rbg = new android.graphics.drawable.GradientDrawable();
        rbg.setColor(0xFFF7FAFB);
        rbg.setStroke(dp(1), 0xFFB8C4CA);
        row.setBackground(rbg);

        TextView lb = new TextView(this);
        lb.setText(label);
        lb.setTextColor(MC_TINTA);
        lb.setTextSize(12);
        lb.setTypeface(mcFonte("FiraSans-SemiBold.ttf", Typeface.DEFAULT_BOLD));
        row.addView(lb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView val = new TextView(this);
        val.setText(opts[cur[0]] + "  \u25BE");
        val.setTextColor(MC_CYAN_DARK);
        val.setTextSize(12);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(val);
        box.addView(row);

        final LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setVisibility(View.GONE);
        android.graphics.drawable.GradientDrawable mbg = new android.graphics.drawable.GradientDrawable();
        mbg.setColor(Color.WHITE);
        mbg.setStroke(dp(1), MC_TINTA);
        menu.setBackground(mbg);
        box.addView(menu);

        final TextView[] items = new TextView[opts.length];
        for (int i = 0; i < opts.length; i++) {
            final int idx = i;
            TextView it = new TextView(this);
            it.setText(opts[i]);
            it.setTextSize(12);
            it.setPadding(dp(12), dp(8), dp(12), dp(8));
            it.setTextColor(idx == cur[0] ? Color.WHITE : MC_TINTA);
            it.setBackgroundColor(idx == cur[0] ? MC_CYAN : Color.WHITE);
            it.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    cur[0] = idx;
                    val.setText(opts[idx] + "  \u25BE");
                    for (int j = 0; j < items.length; j++) {
                        boolean ativo = (j == idx);
                        items[j].setTextColor(ativo ? Color.WHITE : MC_TINTA);
                        items[j].setBackgroundColor(ativo ? MC_CYAN : Color.WHITE);
                    }
                    android.transition.TransitionManager.beginDelayedTransition(pai);
                    menu.setVisibility(View.GONE);
                    cb.pick(idx);
                }
            });
            items[i] = it;
            menu.addView(it);
        }

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                android.transition.TransitionManager.beginDelayedTransition(pai);
                boolean abrir = menu.getVisibility() != View.VISIBLE;
                menu.setVisibility(abrir ? View.VISIBLE : View.GONE);
                val.setText(opts[cur[0]] + (abrir ? "  \u25B4" : "  \u25BE"));
            }
        });
    }

    private void mcAddToggle(LinearLayout pai, String label, boolean inicial, final McBoolPick cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(5), dp(4), dp(5));

        TextView lb = new TextView(this);
        lb.setText(label);
        lb.setTextColor(MC_TINTA);
        lb.setTextSize(12);
        lb.setTypeface(mcFonte("FiraSans-Regular.ttf", Typeface.DEFAULT));
        row.addView(lb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(inicial);
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) { cb.pick(on); }
        });
        row.addView(sw);
        pai.addView(row);
    }

    private void abreAjustesMC() {
        noMenu = false;
        final ArranqueTelaCheiaMGS2HD self = this;
        LinearLayout tela = mcNovaTelaBranca("SETTINGS", "VIDEO \u2022 CONTROLS \u2022 LSFG");
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        final LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        sv.addView(r, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tela.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout secVid = mcCriaSecao(r, "VIDEO");
        final String[] resVals = { "640x360", "960x540", "1280x720", "1600x900", "1920x1080" };
        String resCur = AjustesMGS2.resolucao(self); int resIdx = 2;
        for (int i = 0; i < resVals.length; i++) if (resVals[i].equals(resCur)) resIdx = i;
        mcAddDrop(secVid, "Resolution", resVals, resIdx, new McIntPick() {
            @Override public void pick(int i) { AjustesMGS2.de(self).edit().putString("resolucao", resVals[i]).apply(); AjustesMGS2.gravaNativo(self); }
        });

        final int[] fpsVals = { 30, 60, 0 };
        final String[] fpsLbls = { "30 FPS", "60 FPS", "Unlimited" };
        int fpsCur = AjustesMGS2.fps(self), fpsIdx = 1;
        for (int i = 0; i < fpsVals.length; i++) if (fpsVals[i] == fpsCur) fpsIdx = i;
        mcAddDrop(secVid, "FPS Limit", fpsLbls, fpsIdx, new McIntPick() {
            @Override public void pick(int i) { AjustesMGS2.de(self).edit().putInt("fps", fpsVals[i]).apply(); AjustesMGS2.gravaNativo(self); }
        });

        final String[] smLbls = { "16:9", "Stretch", "Ultrawide" };
        int smIdx = AjustesMGS2.ultrawide(self) ? 2 : (AjustesMGS2.esticar(self) ? 1 : 0);
        mcAddDrop(secVid, "Screen Mode", smLbls, smIdx, new McIntPick() {
            @Override public void pick(int i) {
                AjustesMGS2.de(self).edit()
                    .putBoolean("esticar", i >= 1)
                    .putBoolean("ultrawide", i == 2)
                    .apply();
                AjustesMGS2.gravaNativo(self);
            }
        });

        mcAddToggle(secVid, "Constant Speed", AjustesMGS2.pulo(self), new McBoolPick() {
            @Override public void pick(boolean on) { AjustesMGS2.de(self).edit().putBoolean("pulo", on).apply(); AjustesMGS2.gravaNativo(self); }
        });
        mcAddToggle(secVid, "FPS Counter", AjustesMGS2.medidorFps(self), new McBoolPick() {
            @Override public void pick(boolean on) { AjustesMGS2.de(self).edit().putBoolean("medidor_fps", on).apply(); }
        });
        mcAddToggle(secVid, "CRT Filter", AjustesMGS2.crt(self), new McBoolPick() {
            @Override public void pick(boolean on) { AjustesMGS2.setCrt(self, on); AjustesMGS2.gravaNativo(self); }
        });

        LinearLayout secCtl = mcCriaSecao(r, "ON-SCREEN CONTROLS");
        final String[] visVals = { AjustesMGS2.CONTROLES_AUTO, AjustesMGS2.CONTROLES_SEMPRE, AjustesMGS2.CONTROLES_NUNCA };
        final String[] visLbls = { "Auto", "Always", "Never" };
        String visCur = AjustesMGS2.controles(self); int visIdx = 0;
        for (int i = 0; i < visVals.length; i++) if (visVals[i].equals(visCur)) visIdx = i;
        mcAddDrop(secCtl, "Visibility", visLbls, visIdx, new McIntPick() {
            @Override public void pick(int i) { AjustesMGS2.de(self).edit().putString("controles", visVals[i]).apply(); }
        });
        mcAddToggle(secCtl, "Dynamic HUD", AjustesMGS2.dynamicHud(self), new McBoolPick() {
            @Override public void pick(boolean on) { AjustesMGS2.de(self).edit().putBoolean("dynamic_hud", on).apply(); AjustesMGS2.gravaNativo(self); }
        });
        mcAddToggle(secCtl, "Vibration", AjustesMGS2.vibrar(self), new McBoolPick() {
            @Override public void pick(boolean on) { AjustesMGS2.de(self).edit().putBoolean("vibrar", on).apply(); }
        });
        Button bEd = mcBotaoItem("Edit Layout", true);
        LinearLayout.LayoutParams lpe = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpe.topMargin = dp(6);
        bEd.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { abreEditor(); } });
        secCtl.addView(bEd, lpe);

        LinearLayout secLsfg = mcCriaSecao(r, "LSFG");
        mcAddDrop(secLsfg, "Frame Generation", new String[] { "Off", "2x" }, AjustesMGS2.lsfg(self) > 0 ? 1 : 0, new McIntPick() {
            @Override public void pick(int i) { AjustesMGS2.de(self).edit().putInt("lsfg", i).apply(); AjustesMGS2.gravaNativo(self); }
        });
        final int[] flVals = { 100, 75, 50 };
        int flCur = AjustesMGS2.lsfgFluxo(self), flIdx = 0;
        for (int i = 0; i < flVals.length; i++) if (flVals[i] == flCur) flIdx = i;
        mcAddDrop(secLsfg, "Flow Scale", new String[] { "100%", "75%", "50%" }, flIdx, new McIntPick() {
            @Override public void pick(int i) { AjustesMGS2.de(self).edit().putInt("lsfg_fluxo", flVals[i]).apply(); AjustesMGS2.gravaNativo(self); }
        });
        TextView dllInfo = new TextView(this);
        dllInfo.setText(AjustesMGS2.temDll(self) ? "Lossless.dll: Ready" : "Lossless.dll: Not imported");
        dllInfo.setTextColor(AjustesMGS2.temDll(self) ? MC_CYAN_DARK : 0xFF6A737C);
        dllInfo.setTextSize(11);
        dllInfo.setPadding(dp(4), dp(6), dp(4), dp(6));
        secLsfg.addView(dllInfo);
        Button bDll = mcBotaoItem("Import Lossless.dll", false);
        bDll.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    it.addCategory(Intent.CATEGORY_OPENABLE);
                    it.setType("*/*");
                    startActivityForResult(it, TelaAjustes.PEDIDO_DLL);
                } catch (Exception ignore) { }
            }
        });
        secLsfg.addView(bDll);

        Button back = mcBotaoItem("Back", true);
        LinearLayout.LayoutParams lpb = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpb.topMargin = dp(8);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { montaMenu(); } });
        tela.addView(back, lpb);
        mcAnimaPagina(tela);
        setContentView(tela);
        imersivo(getWindow().getDecorView());
    }

    private void abreModsMC() {
        noMenu = false;
        LinearLayout r = mcNovaTelaBranca("MODS & LOCALIZATION", "Import Arabic localization packs or supported ZIP patches.");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        Button bImp = mcBotaoItem("Import Patch / Localization ZIP", false);
        bImp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    it.addCategory(Intent.CATEGORY_OPENABLE);
                    it.setType("*/*");
                    startActivityForResult(it, TelaAjustes.PEDIDO_IMPORT_PATCH);
                } catch (Exception ignore) { }
            }
        });
        r.addView(bImp, lp);
        r.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        Button back = mcBotaoItem("Back", true);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { montaMenu(); } });
        r.addView(back);
        mcAnimaPagina(r);
        setContentView(r);
        imersivo(getWindow().getDecorView());
    }

    private void abreSavesMC() {
        noMenu = false;
        LinearLayout r = mcNovaTelaBranca("SAVE FILES", "Import, export or manage your MGS2 save slots.");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        Button bi = mcBotaoItem("Import Save", false);
        Button be = mcBotaoItem("Export Save", false);
        Button bm = mcBotaoItem("Manage Save", false);
        r.addView(bi, lp);
        r.addView(be, lp);
        r.addView(bm, lp);
        bi.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    it.addCategory(Intent.CATEGORY_OPENABLE);
                    it.setType("*/*");
                    startActivityForResult(it, TelaAjustes.PEDIDO_IMPORT_SAVE);
                } catch (Exception ignore) { }
            }
        });
        be.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    it.addCategory(Intent.CATEGORY_OPENABLE);
                    it.setType("application/zip");
                    it.putExtra(Intent.EXTRA_TITLE, "mgs2_saves_backup.zip");
                    startActivityForResult(it, TelaAjustes.PEDIDO_EXPORT_SAVE);
                } catch (Exception ignore) { }
            }
        });
        bm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { mcAbreGerenciadorSaves(); }
        });
        r.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        Button back = mcBotaoItem("Back", true);
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { montaMenu(); } });
        r.addView(back);
        mcAnimaPagina(r);
        setContentView(r);
        imersivo(getWindow().getDecorView());
    }

    private java.io.File mcPastaSavesRoot() {
        java.io.File files = getExternalFilesDir(null);
        if (files == null) return null;
        java.io.File[] cands = new java.io.File[] {
            new java.io.File(files, "savedata/MGS2_SAVEDATA"),
            new java.io.File(files, "_bp/savedata/MGS2_SAVEDATA"),
            new java.io.File(files, "savedata"),
            new java.io.File(files, "_bp/savedata")
        };
        for (java.io.File c : cands) {
            if (c.isDirectory()) return c;
        }
        return cands[0];
    }

    private long mcTamanhoPasta(java.io.File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long sum = 0;
        java.io.File[] list = f.listFiles();
        if (list != null) for (java.io.File c : list) sum += mcTamanhoPasta(c);
        return sum;
    }

    private boolean mcApagaRec(java.io.File f) {
        if (f == null || !f.exists()) return true;
        if (f.isDirectory()) {
            java.io.File[] list = f.listFiles();
            if (list != null) for (java.io.File c : list) mcApagaRec(c);
        }
        return f.delete();
    }

    private void mcAbreGerenciadorSaves() {
        final java.io.File root = mcPastaSavesRoot();
        if (root == null || !root.exists()) {
            new android.app.AlertDialog.Builder(this)
                .setTitle("Manage Save")
                .setMessage("No save folder found yet.")
                .setPositiveButton("OK", null).show();
            return;
        }
        java.io.File[] all = root.listFiles();
        final java.util.List<java.io.File> slots = new java.util.ArrayList<java.io.File>();
        if (all != null) {
            for (java.io.File f : all) {
                String n = f.getName();
                if (f.isDirectory() && (n.startsWith("BESLES") || n.startsWith("BLUS") || n.startsWith("BLES"))) {
                    slots.add(f);
                }
            }
        }
        java.util.Collections.sort(slots, new java.util.Comparator<java.io.File>() {
            @Override public int compare(java.io.File a, java.io.File b) { return a.getName().compareTo(b.getName()); }
        });
        if (slots.isEmpty()) {
            new android.app.AlertDialog.Builder(this)
                .setTitle("Manage Save (0)")
                .setMessage("No save slots found.")
                .setPositiveButton("OK", null).show();
            return;
        }
        String[] labels = new String[slots.size()];
        for (int i = 0; i < slots.size(); i++) {
            java.io.File f = slots.get(i);
            long kb = Math.max(1, mcTamanhoPasta(f) / 1024);
            labels[i] = f.getName() + " (" + kb + " KB)";
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle("Manage Save (" + slots.size() + ")")
            .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int which) {
                    final java.io.File target = slots.get(which);
                    new android.app.AlertDialog.Builder(ArranqueTelaCheiaMGS2HD.this)
                        .setTitle("Delete Save Slot?")
                        .setMessage("Delete " + target.getName() + " permanently?")
                        .setPositiveButton("Delete", new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d2, int w2) {
                                boolean ok = mcApagaRec(target);
                                android.widget.Toast.makeText(ArranqueTelaCheiaMGS2HD.this,
                                    ok ? "Deleted " + target.getName() : "Failed to delete",
                                    android.widget.Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton("Cancel", null).show();
                }
            })
            .setNegativeButton("Close", null).show();
    }

    private void mcPatchBytes(byte[] data, byte[] find, byte[] repl) {
        if (find.length == 0 || find.length != repl.length || data.length < find.length) return;
        for (int i = 0; i <= data.length - find.length; i++) {
            boolean match = true;
            for (int j = 0; j < find.length; j++) {
                if (data[i + j] != find[j]) { match = false; break; }
            }
            if (match) {
                System.arraycopy(repl, 0, data, i, repl.length);
                i += find.length - 1;
            }
        }
    }

    private void mcImportaSaveNovoSlot(android.net.Uri uri) {
        java.io.File root = mcPastaSavesRoot();
        if (root == null) return;
        if (!root.exists()) root.mkdirs();
        try (java.io.InputStream is = getContentResolver().openInputStream(uri);
             java.util.zip.ZipInputStream zis = new java.util.zip.ZipInputStream(is)) {
            java.util.zip.ZipEntry ze;
            java.util.Map<String, String> slotMap = new java.util.HashMap<String, String>();
            byte[] buf = new byte[8192];
            int count = 0;
            while ((ze = zis.getNextEntry()) != null) {
                if (ze.isDirectory()) { zis.closeEntry(); continue; }
                String name = ze.getName().replace('\\', '/');
                while (name.startsWith("/")) name = name.substring(1);
                int idxMgs2 = name.indexOf("MGS2_SAVEDATA/");
                if (idxMgs2 >= 0) name = name.substring(idxMgs2 + "MGS2_SAVEDATA/".length());
                int slash = name.indexOf('/');
                if (slash <= 0) { zis.closeEntry(); continue; }
                String origSlot = name.substring(0, slash);
                String rel = name.substring(slash + 1);
                if (rel.isEmpty() || rel.contains("..")) { zis.closeEntry(); continue; }

                String newSlot = slotMap.get(origSlot);
                if (newSlot == null) {
                    if (origSlot.length() >= 4 && origSlot.charAt(origSlot.length() - 4) == 'G') {
                        String prefix = origSlot.substring(0, origSlot.length() - 3);
                        for (int n = 0; n <= 999; n++) {
                            String cand = String.format(java.util.Locale.US, "%s%03d", prefix, n);
                            if (!new java.io.File(root, cand).exists()) { newSlot = cand; break; }
                        }
                    }
                    if (newSlot == null) newSlot = origSlot;
                    slotMap.put(origSlot, newSlot);
                }

                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                int r;
                while ((r = zis.read(buf)) > 0) baos.write(buf, 0, r);
                byte[] data = baos.toByteArray();

                String outRel = rel;
                if (rel.equals(origSlot) && !newSlot.equals(origSlot)) {
                    outRel = newSlot;
                    mcPatchBytes(data, origSlot.getBytes("US-ASCII"), newSlot.getBytes("US-ASCII"));
                }

                java.io.File out = new java.io.File(new java.io.File(root, newSlot), outRel);
                java.io.File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                    fos.write(data);
                }
                out.setReadable(true, false);
                out.setWritable(true, false);
                count++;
                zis.closeEntry();
            }
            if (count == 0) {
                android.widget.Toast.makeText(this, "No slot folder found in ZIP.", android.widget.Toast.LENGTH_LONG).show();
            } else {
                android.widget.Toast.makeText(this, "Imported " + count + " file(s) to " + slotMap.values(), android.widget.Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "Import failed: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private String pastaQueFalta() {
        for (int t = 0; t < 5; t++) {
            String falta = getExternalFilesDir(null) == null ? "files"
                    : getExternalCacheDir() == null ? "cache" : getObbDir() == null ? "obb" : null;
            if (falta == null) return null;
            LogArquivo.anexa("pasta do app indisponivel: " + falta + " (tentativa " + (t + 1) + ")");
            if (t == 4) return falta;
            try { Thread.sleep(200); } catch (InterruptedException e) { return falta; }
        }
        return null;
    }

    private void jogar() {
        AjustesMGS2.gravaNativo(this);
        String falta = pastaQueFalta();
        if (falta != null) {
            new android.app.AlertDialog.Builder(this)
                    .setMessage("cache".equals(falta)
                            ? Textos.t("O Android não liberou a pasta de cache do jogo. Apague só a pasta Android/data/jp.konami.mgs2hd.shield/cache pelo gerenciador de arquivos (o save e os dados ficam em files), reinicie o celular e abra o jogo de novo.")
                            : Textos.f("O Android não liberou a pasta \"%s\" do jogo. Reinicie o celular e abra o jogo de novo.", falta))
                    .setPositiveButton("OK", null).show();
            return;
        }
        if (!ExtratorObb.pronto(this)) { preparaDados(); return; }
        Intent i = new Intent();
        i.setClassName(this, SPLASH);
        startActivity(i);
        finish();
    }

    private void preparaDados() {
        noMenu = false;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout tela = new FrameLayout(this);
        tela.setBackgroundColor(TelaAjustes.FUNDO);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(32), dp(24), dp(32), dp(24));
        final TextView tit = new TextView(this);
        tit.setText(Textos.t("PREPARANDO OS DADOS DO JOGO"));
        tit.setTextColor(TelaAjustes.TEXTO);
        tit.setTextSize(22);
        tit.setLetterSpacing(0.12f);
        tit.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        tit.setGravity(Gravity.CENTER);
        col.addView(tit);
        final TextView sub = new TextView(this);
        sub.setText(Textos.t("Só na primeira vez: tirando os arquivos de dentro das OBBs (cerca de 7 GB). Deixe o app aberto."));
        sub.setTextColor(TelaAjustes.TEXTO2);
        sub.setTextSize(13);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(8), 0, dp(22));
        col.addView(sub);
        final android.widget.ProgressBar barra = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        barra.setMax(1000);
        barra.getProgressDrawable().setTint(TelaAjustes.VERDE);
        col.addView(barra, new LinearLayout.LayoutParams(Math.min(dp(560), getResources().getDisplayMetrics().widthPixels - dp(64)), dp(10)));
        final TextView num = new TextView(this);
        num.setTextColor(TelaAjustes.VERDE);
        num.setTextSize(14);
        num.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        num.setGravity(Gravity.CENTER);
        num.setPadding(0, dp(12), 0, 0);
        num.setText(Textos.t("lendo as OBBs..."));
        col.addView(num);
        tela.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        setContentView(tela);
        imersivo(getWindow().getDecorView());

        final Handler h = new Handler(Looper.getMainLooper());
        final long t0 = android.os.SystemClock.elapsedRealtime();
        new Thread(new Runnable() { @Override public void run() {
            final String erro = ExtratorObb.extrai(ArranqueTelaCheiaMGS2HD.this, new ExtratorObb.Progresso() {
                @Override public void andou(final long feito, final long total, final int arq, final int totArq) {
                    h.post(new Runnable() { @Override public void run() {
                        double fr = total > 0 ? (double) feito / total : 0;
                        barra.setProgress((int) (fr * 1000));
                        long seg = (android.os.SystemClock.elapsedRealtime() - t0) / 1000;
                        String resta = fr > 0.02 && seg > 2 ? Textos.f("  ·  falta ~%d s", (long) (seg / fr - seg)) : "";
                        num.setText(Textos.f("%.1f / %.1f GB  ·  %d / %d arquivos%s",
                                feito / 1e9, total / 1e9, arq, totArq, resta));
                    } });
                }
            });
            h.post(new Runnable() { @Override public void run() {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                if (erro == null) { jogar(); return; }
                tit.setText(Textos.t("NÃO FOI POSSÍVEL PREPARAR"));
                sub.setText(erro);
                sub.setTextColor(TelaAjustes.AVISO);
                Button tenta = botao(Textos.t("Tentar de novo"), true), volta = botao(Textos.t("Voltar"), false);
                LinearLayout bts = new LinearLayout(ArranqueTelaCheiaMGS2HD.this);
                bts.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                m.setMargins(dp(10), dp(18), dp(10), 0);
                bts.addView(volta, m); bts.addView(tenta, m);
                ((LinearLayout) num.getParent()).addView(bts);
                tenta.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { preparaDados(); } });
                volta.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { montaMenu(); } });
                tenta.requestFocus();
            } });
        } }, "MGS2 prepara dados").start();
    }

    private TextView nota(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(TelaAjustes.TEXTO2);
        tv.setTextSize(12);
        return tv;
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        super.onActivityResult(pedido, resultado, dados);
        if (resultado == RESULT_OK && dados != null && dados.getData() != null) {
            if (pedido == TelaAjustes.PEDIDO_DLL) {
                TelaAjustes.recebeDll(this, dados.getData());
            } else if (pedido == TelaAjustes.PEDIDO_EXPORT_SAVE) {
                TelaAjustes.exportaSave(this, dados.getData());
            } else if (pedido == TelaAjustes.PEDIDO_IMPORT_SAVE) {
                final android.net.Uri uSave = dados.getData();
                new android.app.AlertDialog.Builder(this)
                    .setTitle("Import Save")
                    .setMessage("Choose how to import this save backup:")
                    .setPositiveButton("Next free slot", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            mcImportaSaveNovoSlot(uSave);
                        }
                    })
                    .setNegativeButton("Overwrite original", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            TelaAjustes.importaSave(ArranqueTelaCheiaMGS2HD.this, uSave);
                        }
                    }).show();
            } else if (pedido == TelaAjustes.PEDIDO_IMPORT_PATCH) {
                TelaAjustes.importaPatch(this, dados.getData());
            }
        }
        imersivo(getWindow().getDecorView());
    }

    @Override
    public void onBackPressed() {
        if (!noMenu) { montaMenu(); return; }
        super.onBackPressed();
    }

    private Button edBtn(String txt, int bg, int fg) {
        Button b = new Button(this);
        b.setText(txt);
        b.setAllCaps(true);
        b.setTextColor(fg);
        b.setTextSize(11);
        b.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        b.setLetterSpacing(0.06f);
        b.setStateListAnimator(null);
        b.setBackground(TelaAjustes.caixa(bg, TelaAjustes.BORDA, 6, dens));
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        return b;
    }

    private void abreEditor() {
        noMenu = false;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        telaCheia(this);

        final FrameLayout ed = new FrameLayout(this);
        ed.setBackgroundColor(0xFF070B0A);
        ed.setFitsSystemWindows(false);

        final ControleNaTela ctl = new ControleNaTela(this, true);
        ed.addView(ctl, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 1) Top-Left: Mode Selector Spinner
        final android.widget.Spinner spMode = new android.widget.Spinner(this);
        android.widget.ArrayAdapter<String> ad = new android.widget.ArrayAdapter<String>(
                this, android.R.layout.simple_spinner_item, ControleNaTela.MODE_LABELS) {
            @Override public View getView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, cv, parent);
                tv.setTextColor(TelaAjustes.VERDE);
                tv.setTextSize(13);
                tv.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
                tv.setPadding(dp(10), dp(6), dp(24), dp(6));
                return tv;
            }
            @Override public View getDropDownView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(pos, cv, parent);
                tv.setBackgroundColor(0xFF0D1514);
                tv.setTextColor(TelaAjustes.TEXTO);
                tv.setTextSize(13);
                tv.setPadding(dp(14), dp(10), dp(14), dp(10));
                return tv;
            }
        };
        spMode.setAdapter(ad);
        spMode.setBackground(TelaAjustes.caixa(0xE60D1514, TelaAjustes.BORDA, 8, dens));
        FrameLayout.LayoutParams lpMode = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        lpMode.leftMargin = dp(10);
        lpMode.topMargin = dp(10);
        ed.addView(spMode, lpMode);

        // 2) Floating Draggable Toolbar Island (+ ADD | DELETE | RESET | EXPORT | SAVE & EXIT)
        final LinearLayout island = new LinearLayout(this);
        island.setOrientation(LinearLayout.HORIZONTAL);
        island.setGravity(Gravity.CENTER_VERTICAL);
        island.setBackground(TelaAjustes.caixa(0xEA0D1514, TelaAjustes.VERDE, 8, dens));
        island.setPadding(dp(6), dp(5), dp(6), dp(5));

        TextView grip = new TextView(this);
        grip.setText("⋮⋮");
        grip.setTextColor(TelaAjustes.VERDE);
        grip.setTextSize(14);
        grip.setTypeface(Typeface.DEFAULT_BOLD);
        grip.setPadding(dp(6), dp(4), dp(8), dp(4));
        island.addView(grip);

        Button bAdd = edBtn("+ ADD", 0xFF13201E, TelaAjustes.TEXTO);
        Button bDel = edBtn("DELETE", 0xFF3A1216, 0xFFFF8A8A);
        Button bRst = edBtn("RESET", 0xFF13201E, TelaAjustes.TEXTO);
        Button bExp = edBtn("EXPORT", 0xFF13201E, TelaAjustes.VERDE);
        Button bSav = edBtn("SAVE & EXIT", TelaAjustes.VERDE, 0xFF04140F);

        LinearLayout.LayoutParams bm = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bm.leftMargin = dp(5);
        island.addView(bAdd);
        island.addView(bDel, bm);
        island.addView(bRst, bm);
        island.addView(bExp, bm);
        island.addView(bSav, bm);

        FrameLayout.LayoutParams lpIsl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        lpIsl.rightMargin = dp(10);
        lpIsl.topMargin = dp(10);
        ed.addView(island, lpIsl);

        // Make toolbar island draggable across the screen
        View.OnTouchListener dragIsland = new View.OnTouchListener() {
            float dX, dY;
            @Override public boolean onTouch(View v, android.view.MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        dX = island.getX() - ev.getRawX();
                        dY = island.getY() - ev.getRawY();
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        float nx = Math.max(0f, Math.min(ed.getWidth() - island.getWidth(), ev.getRawX() + dX));
                        float ny = Math.max(0f, Math.min(ed.getHeight() - island.getHeight(), ev.getRawY() + dY));
                        island.setX(nx);
                        island.setY(ny);
                        return true;
                }
                return false;
            }
        };
        grip.setOnTouchListener(dragIsland);
        island.setOnTouchListener(dragIsland);

        // 3) Bottom Bar: Selected Label + Size Slider + Opacity Slider
        LinearLayout bot = new LinearLayout(this);
        bot.setOrientation(LinearLayout.HORIZONTAL);
        bot.setGravity(Gravity.CENTER_VERTICAL);
        bot.setBackgroundColor(0xD80A100F);
        bot.setPadding(dp(12), dp(6), dp(12), dp(6));

        final TextView info = nota("Selected: None (tap a button)");
        info.setTextColor(TelaAjustes.TEXTO);
        info.setTextSize(12);
        LinearLayout.LayoutParams lpInfo = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bot.addView(info, lpInfo);

        TextView lSize = nota("Size ");
        lSize.setTextColor(TelaAjustes.VERDE);
        bot.addView(lSize);
        final SeekBar sSize = new SeekBar(this);
        sSize.setMax(35);
        sSize.setProgress(8);
        sSize.getProgressDrawable().setTint(TelaAjustes.VERDE);
        sSize.getThumb().setTint(TelaAjustes.VERDE);
        bot.addView(sSize, new LinearLayout.LayoutParams(dp(130), ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView lOp = nota("  Opacity ");
        lOp.setTextColor(TelaAjustes.TEXTO2);
        bot.addView(lOp);
        final SeekBar sOp = new SeekBar(this);
        sOp.setMax(90);
        sOp.setProgress(ctl.opacidade() - 10);
        sOp.getProgressDrawable().setTint(TelaAjustes.VERDE);
        sOp.getThumb().setTint(TelaAjustes.VERDE);
        bot.addView(sOp, new LinearLayout.LayoutParams(dp(95), ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams lpBot = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        ed.addView(bot, lpBot);

        // Listeners
        spMode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) {
                ctl.setEditorMode(pos);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> p) { }
        });

        ctl.aoSelecionar = new ControleNaTela.AoSelecionar() {
            @Override public void selecionou(String n, float sizeH) {
                if (n == null) {
                    info.setText("Selected: None (tap a button)");
                } else {
                    info.setText("Selected: " + ControleNaTela.rotulo(n));
                    sSize.setProgress(Math.max(0, Math.min(35, Math.round((sizeH - 0.05f) * 100f))));
                }
            }
        };

        sSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) {
                if (u) ctl.setSelectedSizeH(0.05f + v / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });

        sOp.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) {
                if (u) ctl.setOpacidade(v + 10);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });

        bAdd.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                final java.util.List<String> miss = ctl.missingButtonsForCurrentMode();
                if (miss.isEmpty()) {
                    android.widget.Toast.makeText(ArranqueTelaCheiaMGS2HD.this, "All buttons are already in this mode.", android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                String[] labels = new String[miss.size()];
                for (int i = 0; i < miss.size(); i++) labels[i] = ControleNaTela.rotulo(miss.get(i));
                new android.app.AlertDialog.Builder(ArranqueTelaCheiaMGS2HD.this)
                        .setTitle("Add Button (" + ControleNaTela.MODE_LABELS[ctl.getEditorMode()] + ")")
                        .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int which) {
                                ctl.addButton(miss.get(which));
                            }
                        })
                        .show();
            }
        });

        bDel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!ctl.deleteSelected()) {
                    android.widget.Toast.makeText(ArranqueTelaCheiaMGS2HD.this, "Tap a button first to delete it.", android.widget.Toast.LENGTH_SHORT).show();
                }
            }
        });

        bRst.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ctl.resetCurrentMode();
                android.widget.Toast.makeText(ArranqueTelaCheiaMGS2HD.this, "Mode reset to default.", android.widget.Toast.LENGTH_SHORT).show();
            }
        });

        bExp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String out = ctl.exportLayoutJson();
                android.widget.Toast.makeText(ArranqueTelaCheiaMGS2HD.this,
                        out != null ? "Exported: " + out : "Export failed.", android.widget.Toast.LENGTH_LONG).show();
            }
        });

        bSav.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ctl.salvar();
                montaMenu();
            }
        });

        setContentView(ed);
        imersivo(getWindow().getDecorView());
        ed.postDelayed(new Runnable() { @Override public void run() { imersivo(getWindow().getDecorView()); } }, 150);
    }

    @Override
    public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) imersivo(getWindow().getDecorView());
    }
}
