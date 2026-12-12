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
import android.widget.Toast;
import java.io.File;

/**
 * MGS2 HD Android Wrapper Entrypoint (Portrait Launcher + 1-Tap RAM Snapshot Helper).
 */
public class ArranqueTelaCheiaMGS2HD extends Activity {
    private static boolean registrado;
    private static final String SPLASH = "com.nvidia.forge.NvidiaSplashVideoActivity";
    private static final String JOGO = "com.nvidia.forge.MainActivity";

    private static boolean hudLibLoaded = false;
    private static native boolean nativeDumpRam(String outPath);

    private static void ensureHudLib() {
        if (hudLibLoaded) return;
        try {
            System.loadLibrary("mgs2_hud");
            hudLibLoaded = true;
        } catch (Throwable t) {
            android.util.Log.w("MGS2-HUD", "mgs2_hud load failed: " + t);
        }
    }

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
    private static TextView snapBtn;
    private static int snapStep = 0;
    private static final String[] SNAP_NAMES = {
        "01_menu", "02_cutscene", "03_explore", "04_aim_fps", "05_codec"
    };
    private static final String[] SNAP_LABELS = {
        "SNAP 1/5: MENU", "SNAP 2/5: CUTSCENE", "SNAP 3/5: EXPLORE", "SNAP 4/5: AIM/FPS", "SNAP 5/5: CODEC"
    };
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
        if (!AjustesMGS2.CONTROLES_NUNCA.equals(AjustesMGS2.controles(a))) {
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

        // 1-Tap RAM Snapshot button for Dynamic HUD address discovery
        if (snapBtn == null || snapBtn.getContext() != a) {
            ensureHudLib();
            float d = a.getResources().getDisplayMetrics().density;
            snapBtn = new TextView(a);
            snapBtn.setText(SNAP_LABELS[snapStep % SNAP_LABELS.length]);
            snapBtn.setTextColor(0xFF04140F);
            snapBtn.setTextSize(11f);
            snapBtn.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            snapBtn.setBackground(TelaAjustes.caixa(0xDD2EE6A8, 0xFF04140F, 6, d));
            snapBtn.setPadding((int)(10*d), (int)(5*d), (int)(10*d), (int)(5*d));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            lp.topMargin = (int)(8 * d);
            a.addContentView(snapBtn, lp);
            snapBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (!hudLibLoaded) {
                        Toast.makeText(a, "mgs2_hud.so not loaded", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    final int idx = snapStep % SNAP_NAMES.length;
                    final String tag = SNAP_NAMES[idx];
                    snapBtn.setText("DUMPING...");
                    new Thread(new Runnable() {
                        @Override public void run() {
                            File dir = new File(a.getExternalFilesDir(null), "dumps");
                            if (!dir.exists()) dir.mkdirs();
                            final File out = new File(dir, "snap_" + tag + ".bin");
                            final boolean ok = nativeDumpRam(out.getAbsolutePath());
                            a.runOnUiThread(new Runnable() {
                                @Override public void run() {
                                    if (ok) {
                                        snapStep = (idx + 1) % SNAP_NAMES.length;
                                        Toast.makeText(a, "Saved " + out.getName(), Toast.LENGTH_SHORT).show();
                                    } else {
                                        Toast.makeText(a, "Dump failed (g_mem not found)", Toast.LENGTH_SHORT).show();
                                    }
                                    snapBtn.setText(SNAP_LABELS[snapStep]);
                                }
                            });
                        }
                    }, "MGS2-Dump").start();
                }
            });
        }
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
                if (snapBtn != null && snapBtn.getContext() == a) snapBtn = null;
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

    @Override
    protected void onCreate(Bundle b) {
        registra(getApplication());
        super.onCreate(b);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        telaCheia(this);
        dens = getResources().getDisplayMetrics().density;
        AjustesMGS2.gravaNativo(this);
        montaMenu();
    }

    private void montaMenu() {
        noMenu = true;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        setContentView(TelaAjustes.montaLauncher(this, new TelaAjustes.AcoesWrapper() {
            @Override public void aoJogar() { jogar(); }
            @Override public void aoEditarHud() { abreEditor(); }
        }));
        imersivo(getWindow().getDecorView());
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
                TelaAjustes.importaSave(this, dados.getData());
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

    private void abreEditor() {
        noMenu = false;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        final FrameLayout ed = new FrameLayout(this);
        ed.setBackgroundColor(TelaAjustes.FUNDO);
        final ControleNaTela ctl = new ControleNaTela(this, true);
        ed.addView(ctl, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.VERTICAL);
        barra.setGravity(Gravity.CENTER_HORIZONTAL);
        barra.setBackground(TelaAjustes.caixa(0xE00D1514, TelaAjustes.BORDA, 10, dens));
        barra.setPadding(dp(14), dp(10), dp(14), dp(10));

        final TextView info = nota(Textos.t("Toque num botão para escolher. Arraste para mover, pinça para mudar o tamanho."));
        info.setTextColor(TelaAjustes.TEXTO);
        info.setGravity(Gravity.CENTER);
        barra.addView(info);

        LinearLayout tam = new LinearLayout(this);
        tam.setGravity(Gravity.CENTER_VERTICAL);
        TextView lt = nota(Textos.t("Tamanho geral  "));
        tam.addView(lt);
        final SeekBar sTam = new SeekBar(this);
        sTam.setMax(150);
        sTam.setProgress((int) (ctl.escalaGeral() * 100) - 50);
        sTam.getProgressDrawable().setTint(TelaAjustes.VERDE);
        sTam.getThumb().setTint(TelaAjustes.VERDE);
        tam.addView(sTam, new LinearLayout.LayoutParams(dp(200), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView lo = nota(Textos.t("   Opacidade  "));
        tam.addView(lo);
        final SeekBar sOp = new SeekBar(this);
        sOp.setMax(90);
        sOp.setProgress(ctl.opacidade() - 10);
        sOp.getProgressDrawable().setTint(TelaAjustes.VERDE);
        sOp.getThumb().setTint(TelaAjustes.VERDE);
        tam.addView(sOp, new LinearLayout.LayoutParams(dp(150), ViewGroup.LayoutParams.WRAP_CONTENT));
        barra.addView(tam);

        LinearLayout bts = new LinearLayout(this);
        bts.setGravity(Gravity.CENTER);
        Button salvar = botao(Textos.t("Salvar"), true), restaurar = botao(Textos.t("Restaurar padrão"), false), voltar = botao(Textos.t("Voltar"), false);
        LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        m.setMargins(dp(8), dp(6), dp(8), 0);
        bts.addView(voltar, m); bts.addView(restaurar, m); bts.addView(salvar, m);
        barra.addView(bts);

        FrameLayout.LayoutParams lpb = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lpb.topMargin = dp(60);
        ed.addView(barra, lpb);

        ctl.aoSelecionar = new ControleNaTela.AoSelecionar() {
            @Override public void selecionou(String n) {
                info.setText(n == null ? Textos.t("Nenhum selecionado. Toque num botão.")
                        : ControleNaTela.rotulo(n) + Textos.t(" — arraste para mover, pinça para o tamanho"));
            }
        };
        sTam.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) { if (u) ctl.setEscalaGeral((v + 50) / 100f); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        sOp.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) { if (u) ctl.setOpacidade(v + 10); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        salvar.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { ctl.salvar(); montaMenu(); } });
        restaurar.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            ctl.restaurar(); sTam.setProgress(50); sOp.setProgress(ctl.opacidade() - 10); } });
        voltar.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { montaMenu(); } });

        setContentView(ed);
        imersivo(getWindow().getDecorView());
    }

    @Override
    public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco) imersivo(getWindow().getDecorView());
    }
}
