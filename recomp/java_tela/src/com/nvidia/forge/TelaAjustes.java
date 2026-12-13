package com.nvidia.forge;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * MGS2 Tactical Wrapper Launcher & Settings (Portrait-responsive, MGS2 Codec Cyan-Green theme).
 */
final class TelaAjustes {
    static final int FUNDO         = 0xFF070B0A;
    static final int CARTAO        = 0xF00D1514;
    static final int ELEVADO       = 0xFF13201E;
    static final int BORDA         = 0xFF1E3833;
    static final int VERDE         = 0xFF2EE6A8;
    static final int VERDE_HEADER  = 0xFF146B53;
    static final int VERDE_ESCURO  = 0xFF13332B;
    static final int VERDE_BOTAO   = 0xFF22B888;
    static final int TEXTO         = 0xFFE8F2EF;
    static final int TEXTO2        = 0xFF8FA8A0;
    static final int AVISO         = 0xFFE0B060;

    interface AoSair { void saiu(); }
    interface AcoesWrapper {
        void aoJogar();
        void aoEditarHud();
    }

    private final Activity a;
    private final float dens;
    private final boolean estreita;

    private int fps;
    private boolean esticar, vibrar, medidor, pulo, dynamicHud;
    private String controles, resolucao;
    private int opacidade;
    private int lsfg, lsfgFluxo;

    static final int PEDIDO_DLL          = 0x4c53;
    static final int PEDIDO_EXPORT_SAVE  = 0x4c54;
    static final int PEDIDO_IMPORT_SAVE  = 0x4c55;
    static final int PEDIDO_IMPORT_PATCH = 0x4c56;

    private static TextView statusDll;
    private static TextView statusSave;
    private static TextView statusLoc;
    private static TextView statusHeader;

    static String textoDll(Activity a) {
        return AjustesMGS2.temDll(a)
                ? Textos.t("Instalado. Os shaders são lidos do seu arquivo, nunca executados.")
                : Textos.t("Não instalado. Copie o Lossless.dll da pasta do Lossless Scaling no PC (Steam > Lossless Scaling > Gerenciar > Ver arquivos locais) para o celular e importe aqui.");
    }

    static void pedeDll(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try { a.startActivityForResult(i, PEDIDO_DLL); }
        catch (Exception e) { Toast.makeText(a, Textos.f("Sem seletor de arquivos: %s", e), Toast.LENGTH_LONG).show(); }
    }

    static void recebeDll(Activity a, Uri uri) {
        String msg;
        File dst = AjustesMGS2.arquivoDll(a);
        try (InputStream in = a.getContentResolver().openInputStream(uri)) {
            if (in == null || dst == null) throw new IOException(Textos.t("arquivo inacessível"));
            File tmp = new File(dst.getPath() + ".tmp");
            long n = 0; byte[] cab = new byte[2]; boolean pe;
            try (OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[1 << 16]; int r;
                while ((r = in.read(buf)) > 0) { if (n == 0 && r >= 2) { cab[0] = buf[0]; cab[1] = buf[1]; } out.write(buf, 0, r); n += r; }
            }
            pe = cab[0] == 'M' && cab[1] == 'Z';
            if (!pe || n < 1024 * 1024) { tmp.delete(); throw new IOException("não é o Lossless.dll (" + n + " bytes)"); }
            if (dst.exists()) dst.delete();
            if (!tmp.renameTo(dst)) throw new IOException("não consegui gravar em " + dst);
            msg = Textos.f("Lossless.dll importado (%d KB).", n / 1024);
        } catch (Exception e) {
            msg = Textos.f("Falhou: %s", e.getMessage());
        }
        Toast.makeText(a, msg, Toast.LENGTH_LONG).show();
        if (statusDll != null) {
            statusDll.setText(textoDll(a));
            statusDll.setTextColor(AjustesMGS2.temDll(a) ? VERDE : AVISO);
        }
    }

    // ---- Localization Mod

    private static File pastaArPatch(Activity a) {
        File files = a.getExternalFilesDir(null);
        return files == null ? null : new File(files, "_ar_patch");
    }

    private static File pastaEnBackup(Activity a) {
        File files = a.getExternalFilesDir(null);
        return files == null ? null : new File(files, "_en_backup");
    }

    private static void moveTree(File srcRoot, File src, File dstRoot, File liveRoot, File backupRoot) {
        File[] list = src.listFiles();
        if (list == null) return;
        String base = srcRoot.getAbsolutePath();
        for (File f : list) {
            if (f.isDirectory()) {
                moveTree(srcRoot, f, dstRoot, liveRoot, backupRoot);
                f.delete();
            } else {
                String rel = f.getAbsolutePath().substring(base.length());
                if (rel.startsWith("/")) rel = rel.substring(1);
                if (backupRoot != null && liveRoot != null) {
                    File liveFile = new File(liveRoot, rel);
                    File bkFile = new File(backupRoot, rel);
                    if (liveFile.exists() && !bkFile.exists()) {
                        File bp = bkFile.getParentFile();
                        if (bp != null) bp.mkdirs();
                        liveFile.renameTo(bkFile);
                    }
                }
                File dst = new File(dstRoot, rel);
                File dp = dst.getParentFile();
                if (dp != null) dp.mkdirs();
                f.renameTo(dst);
            }
        }
        src.delete();
    }

    static boolean temPatchAtivo(Activity a) {
        File en = pastaEnBackup(a);
        return en != null && en.isDirectory();
    }

    static boolean temPatchDesativado(Activity a) {
        File ar = pastaArPatch(a);
        return !temPatchAtivo(a) && ar != null && ar.isDirectory();
    }

    static String textoLoc(Activity a) {
        if (temPatchAtivo(a)) return "Arabic Patch: ACTIVE (English backed up)";
        if (temPatchDesativado(a)) return "Arabic Patch: DISABLED (English active)";
        return "Arabic Patch: Not imported yet";
    }

    static boolean alternaPatch(Activity a, boolean ativar) {
        File files = a.getExternalFilesDir(null);
        File ar = pastaArPatch(a);
        File en = pastaEnBackup(a);
        if (files == null || ar == null || en == null) return false;
        if (ativar) {
            if (en.isDirectory() && !ar.isDirectory()) return true;
            if (!ar.isDirectory()) {
                Toast.makeText(a, "Import mgs2_ar_patch.zip first.", Toast.LENGTH_LONG).show();
                return false;
            }
            en.mkdirs();
            moveTree(ar, ar, files, files, en);
            return true;
        } else {
            if (!en.isDirectory()) return ar.isDirectory();
            ar.mkdirs();
            moveTree(en, en, files, files, ar);
            return true;
        }
    }

    static void pedeImportPatch(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        try { a.startActivityForResult(i, PEDIDO_IMPORT_PATCH); }
        catch (Exception e) { Toast.makeText(a, "File picker error: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    static void importaPatch(final Activity a, final Uri uri) {
        final File files = a.getExternalFilesDir(null);
        final File ar = pastaArPatch(a);
        if (files == null || ar == null) return;
        Toast.makeText(a, "Importing localization patch...", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                int count = 0;
                String err = null;
                try (InputStream is = a.getContentResolver().openInputStream(uri);
                     ZipInputStream zis = new ZipInputStream(is)) {
                    if (!ar.exists()) ar.mkdirs();
                    File en = pastaEnBackup(a);
                    byte[] buf = new byte[32768];
                    ZipEntry ze;
                    String canonicalRoot = ar.getCanonicalPath() + File.separator;
                    while ((ze = zis.getNextEntry()) != null) {
                        if (ze.isDirectory()) continue;
                        String name = ze.getName();
                        while (name.startsWith("/")) name = name.substring(1);
                        if (name.startsWith("files/")) name = name.substring(6);
                        if (name.isEmpty() || "manifest.json".equals(name) || name.startsWith("font/")) continue;
                        if (name.endsWith(".xpatch")) {
                            String rel = name.substring(0, name.length() - 7);
                            File out = new File(ar, rel);
                            if (!out.getCanonicalPath().startsWith(canonicalRoot)) continue;
                            File origLive = new File(files, rel);
                            File origEn = (en != null) ? new File(en, rel) : null;
                            File src = (origEn != null && origEn.exists()) ? origEn : origLive;
                            if (!src.exists()) continue;
                            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                            int r;
                            while ((r = zis.read(buf)) > 0) baos.write(buf, 0, r);
                            byte[] xp = baos.toByteArray();
                            if (xp.length < 12 || xp[0] != 'M' || xp[1] != 'X' || xp[2] != 'P' || xp[3] != '1') continue;
                            File parent = out.getParentFile();
                            if (parent != null && !parent.exists()) {
                                parent.mkdirs();
                                parent.setReadable(true, false);
                                parent.setExecutable(true, false);
                            }
                            try (java.io.FileInputStream fis = new java.io.FileInputStream(src);
                                 FileOutputStream fos = new FileOutputStream(out)) {
                                while ((r = fis.read(buf)) > 0) fos.write(buf, 0, r);
                            }
                            try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(out, "rw")) {
                                int pos = 4;
                                while (pos + 8 <= xp.length) {
                                    int off = (xp[pos] & 0xFF) | ((xp[pos + 1] & 0xFF) << 8)
                                            | ((xp[pos + 2] & 0xFF) << 16) | ((xp[pos + 3] & 0xFF) << 24);
                                    int len = (xp[pos + 4] & 0xFF) | ((xp[pos + 5] & 0xFF) << 8)
                                            | ((xp[pos + 6] & 0xFF) << 16) | ((xp[pos + 7] & 0xFF) << 24);
                                    pos += 8;
                                    if (off == -1 || len <= 0 || pos + len > xp.length) break;
                                    long loff = off & 0xFFFFFFFFL;
                                    byte[] cur = new byte[len];
                                    raf.seek(loff);
                                    raf.readFully(cur);
                                    for (int k = 0; k < len; k++) cur[k] ^= xp[pos + k];
                                    raf.seek(loff);
                                    raf.write(cur);
                                    pos += len;
                                }
                            }
                            out.setReadable(true, false);
                            out.setWritable(true, false);
                            count++;
                            continue;
                        }
                        File out = new File(ar, name);
                        if (!out.getCanonicalPath().startsWith(canonicalRoot)) continue;
                        File parent = out.getParentFile();
                        if (parent != null && !parent.exists()) {
                            parent.mkdirs();
                            parent.setReadable(true, false);
                            parent.setExecutable(true, false);
                        }
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            int r;
                            while ((r = zis.read(buf)) > 0) fos.write(buf, 0, r);
                        }
                        out.setReadable(true, false);
                        out.setWritable(true, false);
                        count++;
                    }
                    if (count > 0) alternaPatch(a, true);
                } catch (Exception e) {
                    err = e.getMessage();
                }
                final int finalCount = count;
                final String finalErr = err;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (finalErr != null) {
                            Toast.makeText(a, "Patch import failed: " + finalErr, Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(a, "Imported & enabled " + finalCount + " patch file(s)!", Toast.LENGTH_LONG).show();
                        }
                        if (statusLoc != null) {
                            statusLoc.setText(textoLoc(a));
                            statusLoc.setTextColor(temPatchAtivo(a) ? VERDE : AVISO);
                        }
                        if (statusHeader != null) statusHeader.setText(statusDados(a));
                    }
                });
            }
        }, "MGS2-ImportPatch").start();
    }

    // ---- Save Data Export / Import

    private static File pastaSaves(Activity a) {
        File files = a.getExternalFilesDir(null);
        if (files == null) return null;
        File sd = new File(files, "savedata");
        if (sd.isDirectory()) return sd;
        File bp = new File(files, "_bp/savedata");
        if (bp.isDirectory()) return bp;
        return sd;
    }

    static String textoSaves(Activity a) {
        File sd = pastaSaves(a);
        if (sd == null || !sd.exists()) return "Save folder: not created yet (launch game once).";
        File[] list = sd.listFiles();
        int count = list == null ? 0 : list.length;
        return "Save folder ready (" + count + " item(s) in savedata/).";
    }

    static void pedeExportSave(Activity a) {
        File sd = pastaSaves(a);
        if (sd == null || !sd.exists()) {
            Toast.makeText(a, "No savedata folder found yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        i.putExtra(Intent.EXTRA_TITLE, "mgs2_savedata_backup.zip");
        try { a.startActivityForResult(i, PEDIDO_EXPORT_SAVE); }
        catch (Exception e) { Toast.makeText(a, "File picker error: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    static void pedeImportSave(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        try { a.startActivityForResult(i, PEDIDO_IMPORT_SAVE); }
        catch (Exception e) { Toast.makeText(a, "File picker error: " + e.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    static void exportaSave(Activity a, Uri uri) {
        File sd = pastaSaves(a);
        if (sd == null || !sd.exists()) return;
        try (OutputStream os = a.getContentResolver().openOutputStream(uri);
             ZipOutputStream zos = new ZipOutputStream(os)) {
            int n = zipDir(sd, sd, zos);
            Toast.makeText(a, "Exported " + n + " save file(s).", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(a, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static int zipDir(File root, File cur, ZipOutputStream zos) throws IOException {
        int count = 0;
        File[] files = cur.listFiles();
        if (files == null) return 0;
        byte[] buf = new byte[16384];
        for (File f : files) {
            if (f.isDirectory()) {
                count += zipDir(root, f, zos);
            } else {
                String rel = root.toURI().relativize(f.toURI()).getPath();
                zos.putNextEntry(new ZipEntry(rel));
                try (FileInputStream fis = new FileInputStream(f)) {
                    int r;
                    while ((r = fis.read(buf)) > 0) zos.write(buf, 0, r);
                }
                zos.closeEntry();
                count++;
            }
        }
        return count;
    }

    static void importaSave(Activity a, Uri uri) {
        File sd = pastaSaves(a);
        if (sd == null) return;
        if (!sd.exists()) sd.mkdirs();
        try (InputStream is = a.getContentResolver().openInputStream(uri);
             ZipInputStream zis = new ZipInputStream(is)) {
            int count = 0;
            byte[] buf = new byte[16384];
            ZipEntry ze;
            String canonicalRoot = sd.getCanonicalPath() + File.separator;
            while ((ze = zis.getNextEntry()) != null) {
                if (ze.isDirectory()) continue;
                File out = new File(sd, ze.getName());
                if (!out.getCanonicalPath().startsWith(canonicalRoot)) continue;
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    int r;
                    while ((r = zis.read(buf)) > 0) fos.write(buf, 0, r);
                }
                out.setReadable(true, false);
                out.setWritable(true, false);
                count++;
            }
            Toast.makeText(a, "Imported " + count + " save file(s).", Toast.LENGTH_LONG).show();
            if (statusSave != null) statusSave.setText(textoSaves(a));
        } catch (Exception e) {
            Toast.makeText(a, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private TelaAjustes(Activity a) {
        this.a = a;
        DisplayMetrics dm = a.getResources().getDisplayMetrics();
        dens = dm.density;
        estreita = dm.widthPixels / dens < 640;
        fps = AjustesMGS2.fps(a);
        esticar = AjustesMGS2.esticar(a);
        resolucao = AjustesMGS2.resolucao(a);
        medidor = AjustesMGS2.medidorFps(a);
        vibrar = AjustesMGS2.vibrar(a);
        pulo = AjustesMGS2.pulo(a);
        dynamicHud = AjustesMGS2.dynamicHud(a);
        controles = AjustesMGS2.controles(a);
        opacidade = AjustesMGS2.de(a).getInt("ctl_opacidade", ControleNaTela.OPACIDADE_PADRAO);
        lsfg = AjustesMGS2.lsfg(a);
        lsfgFluxo = AjustesMGS2.lsfgFluxo(a);
    }

    private int dp(float v) { return (int) (v * dens + 0.5f); }

    static View montaLauncher(Activity a, AcoesWrapper acoes) {
        return new TelaAjustes(a).constroi(null, acoes);
    }

    static View monta(Activity a, AoSair aoSair) {
        return new TelaAjustes(a).constroi(aoSair, null);
    }

    static GradientDrawable caixa(int cor, int borda, float raio, float dens) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(raio * dens);
        if (borda != 0) g.setStroke((int) (dens + 0.5f), borda);
        return g;
    }

    private TextView texto(String t, float sp, int cor, boolean negrito) {
        TextView v = new TextView(a);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(cor);
        if (negrito) v.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        return v;
    }

    private View divisoria() {
        View v = new View(a);
        v.setBackgroundColor(BORDA);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2)));
        return v;
    }

    private LinearLayout criaAcordeon(LinearLayout parent, final String titulo, boolean abertoInicial) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(caixa(CARTAO, BORDA, 10, dens));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(10);
        parent.addView(card, clp);

        final TextView hdr = texto((abertoInicial ? "−  " : "+  ") + titulo, 14f, TEXTO, true);
        hdr.setLetterSpacing(0.06f);
        hdr.setPadding(dp(14), dp(13), dp(14), dp(13));
        hdr.setFocusable(true);
        hdr.setClickable(true);
        card.addView(hdr);

        final LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), 0, dp(14), dp(12));
        body.setVisibility(abertoInicial ? View.VISIBLE : View.GONE);
        card.addView(body);

        hdr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean abrir = body.getVisibility() != View.VISIBLE;
                body.setVisibility(abrir ? View.VISIBLE : View.GONE);
                hdr.setText((abrir ? "−  " : "+  ") + titulo);
            }
        });
        return body;
    }

    private LinearLayout linha(String titulo, String explica, View controle) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(estreita ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        l.setGravity(estreita ? Gravity.START : Gravity.CENTER_VERTICAL);
        l.setPadding(0, dp(11), 0, dp(11));
        LinearLayout txt = new LinearLayout(a);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(texto(titulo, 14.5f, TEXTO, true));
        if (explica != null) {
            TextView e = texto(explica, 12, TEXTO2, false);
            e.setPadding(0, dp(3), estreita ? 0 : dp(12), 0);
            txt.addView(e);
        }
        if (estreita) {
            l.addView(txt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(9);
            l.addView(controle, lp);
        } else {
            l.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            l.addView(controle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return l;
    }

    interface AoEscolher { void escolheu(int i); }

    private LinearLayout segmentado(final String[] opcoes, int marcada, final AoEscolher ao) {
        final LinearLayout g = new LinearLayout(a);
        g.setOrientation(LinearLayout.HORIZONTAL);
        g.setBackground(caixa(0xFF08100E, BORDA, 20, dens));
        g.setPadding(dp(3), dp(3), dp(3), dp(3));
        final TextView[] bts = new TextView[opcoes.length];
        for (int i = 0; i < opcoes.length; i++) {
            final int k = i;
            TextView b = texto(opcoes[i], estreita ? 12.5f : 13.5f, TEXTO, true);
            b.setSingleLine(true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(estreita ? 6 : 12), dp(8), dp(estreita ? 6 : 12), dp(8));
            b.setMinWidth(estreita ? 0 : dp(78));
            b.setFocusable(true);
            b.setClickable(true);
            bts[i] = b;
            LinearLayout.LayoutParams lp = estreita
                    ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            g.addView(b, lp);
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                marca(bts, k); ao.escolheu(k);
            } });
        }
        marca(bts, marcada);
        return g;
    }

    private void marca(TextView[] bts, int k) {
        for (int i = 0; i < bts.length; i++) {
            boolean s = i == k;
            StateListDrawable st = new StateListDrawable();
            st.addState(new int[] { android.R.attr.state_focused }, caixa(s ? VERDE : VERDE_ESCURO, s ? 0 : VERDE, 17, dens));
            st.addState(new int[] {}, s ? caixa(VERDE, 0, 17, dens) : new ColorDrawable(Color.TRANSPARENT));
            bts[i].setBackground(st);
            bts[i].setTextColor(s ? 0xFF04140F : TEXTO);
        }
    }

    private TextView botao(String t, boolean principal) {
        TextView b = texto(t, principal ? 15f : 13.5f, principal ? 0xFF04140F : TEXTO, true);
        b.setAllCaps(true);
        b.setLetterSpacing(0.08f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(18), dp(10), dp(18), dp(10));
        b.setMinWidth(dp(96));
        StateListDrawable st = new StateListDrawable();
        st.addState(new int[] { android.R.attr.state_pressed }, caixa(principal ? VERDE_BOTAO : VERDE_ESCURO, VERDE, 8, dens));
        st.addState(new int[] { android.R.attr.state_focused }, caixa(principal ? VERDE : VERDE_ESCURO, 0xFFFFFFFF, 8, dens));
        st.addState(new int[] {}, caixa(principal ? VERDE : 0xFF0E1816, principal ? 0 : BORDA, 8, dens));
        b.setBackground(st);
        b.setFocusable(true);
        b.setClickable(true);
        return b;
    }

    private void persiste() {
        AjustesMGS2.de(a).edit()
                .putInt("fps", fps)
                .putBoolean("esticar", esticar)
                .putString("resolucao", resolucao)
                .putBoolean("medidor_fps", medidor)
                .putString("controles", controles)
                .putBoolean("dynamic_hud", dynamicHud)
                .putInt("ctl_opacidade", opacidade)
                .putBoolean("vibrar", vibrar)
                .putBoolean("pulo", pulo)
                .putInt("lsfg", lsfg)
                .putInt("lsfg_fluxo", lsfgFluxo)
                .apply();
        AjustesMGS2.gravaNativo(a);
    }

    static String statusDados(Activity a) {
        boolean obbOk = ExtratorObb.pronto(a);
        String s1 = obbOk ? "Game Data: Ready" : "Game Data: OBB extraction needed";
        String s2 = temPatchAtivo(a) ? "Arabic Mod: Active"
                : temPatchDesativado(a) ? "Arabic Mod: Disabled" : "Arabic Mod: Not Installed";
        return s1 + "   •   " + s2;
    }

    private View constroi(final AoSair aoSair, final AcoesWrapper acoes) {
        FrameLayout raiz = new FrameLayout(a);
        raiz.setBackgroundColor(FUNDO);

        int arte = a.getResources().getIdentifier("splash", "drawable", a.getPackageName());
        if (arte != 0) {
            ImageView iv = new ImageView(a);
            iv.setImageResource(arte);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setAlpha(0.07f);
            raiz.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        LinearLayout coluna = new LinearLayout(a);
        coluna.setOrientation(LinearLayout.VERTICAL);
        raiz.addView(coluna, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 1. Tactical Header Bar
        LinearLayout headerBar = new LinearLayout(a);
        headerBar.setOrientation(LinearLayout.VERTICAL);
        headerBar.setBackgroundColor(VERDE_HEADER);
        headerBar.setPadding(dp(16), dp(24), dp(16), dp(12));
        TextView titleTv = texto("METAL GEAR SOLID 2: SONS OF LIBERTY", 15.5f, 0xFFFFFFFF, true);
        titleTv.setLetterSpacing(0.05f);
        headerBar.addView(titleTv);
        coluna.addView(headerBar);

        // 2. Elevated Sub-Header
        LinearLayout subBar = new LinearLayout(a);
        subBar.setOrientation(LinearLayout.VERTICAL);
        subBar.setBackgroundColor(ELEVADO);
        subBar.setPadding(dp(16), dp(9), dp(16), dp(9));
        TextView badgeTv = texto("WRAPPER  •  HD EDITION  •  MGS2 TACTICAL UI", 11f, VERDE, true);
        badgeTv.setLetterSpacing(0.08f);
        subBar.addView(badgeTv);
        statusHeader = texto(statusDados(a), 12f, TEXTO2, false);
        statusHeader.setPadding(0, dp(3), 0, 0);
        subBar.addView(statusHeader);
        coluna.addView(subBar);

        View sep = new View(a);
        sep.setBackgroundColor(BORDA);
        coluna.addView(sep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        // 3. Scrollable Accordion Body (strictly MATCH_PARENT width so nothing clips)
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout cont = new LinearLayout(a);
        cont.setOrientation(LinearLayout.VERTICAL);
        cont.setPadding(dp(12), dp(12), dp(12), dp(16));
        sv.addView(cont, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        coluna.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // --- Accordion 1: Localization Mod (top priority!)
        LinearLayout cLoc = criaAcordeon(cont, "LOCALIZATION MOD (ARABIC)", true);
        final Switch swLoc = new Switch(a);
        swLoc.setChecked(temPatchAtivo(a));
        swLoc.getThumbDrawable().setTint(VERDE);
        swLoc.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                if (!alternaPatch(a, v)) {
                    b.setChecked(temPatchAtivo(a));
                }
                if (statusLoc != null) {
                    statusLoc.setText(textoLoc(a));
                    statusLoc.setTextColor(temPatchAtivo(a) ? VERDE : AVISO);
                }
                if (statusHeader != null) statusHeader.setText(statusDados(a));
            }
        });
        statusLoc = texto(textoLoc(a), 12, temPatchAtivo(a) ? VERDE : AVISO, false);
        LinearLayout lLocToggle = linha("Enable Arabic Patch (_bp)", null, swLoc);
        ((LinearLayout) lLocToggle.getChildAt(0)).addView(statusLoc);
        cLoc.addView(lLocToggle);
        cLoc.addView(divisoria());

        TextView btnImportPatch = botao("Import ZIP", false);
        btnImportPatch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pedeImportPatch(a); }
        });
        cLoc.addView(linha("Import mgs2_ar_patch.zip", "Extracts Arabic subtitles & textures directly into files/.", btnImportPatch));

        // --- Accordion 2: Graphics & Performance
        LinearLayout c1 = criaAcordeon(cont, Textos.t("VÍDEO") + " & PERFORMANCE", false);
        final int[] fpsVal = { 30, 60, 0 };
        c1.addView(linha(Textos.t("Limite de quadros"), Textos.t("Quantos quadros por segundo vão para a tela. Com velocidade constante o jogo anda sempre em 60; sem ela, 30 deixa o jogo na metade da velocidade e Sem limite pode acelerá-lo."),
                segmentado(new String[] { "30", "60", Textos.t("Sem limite") }, fps == 30 ? 0 : fps == 60 ? 1 : 2,
                        new AoEscolher() { @Override public void escolheu(int i) { fps = fpsVal[i]; } })));
        c1.addView(divisoria());
        Switch swPulo = new Switch(a);
        swPulo.setChecked(pulo);
        swPulo.getThumbDrawable().setTint(VERDE);
        swPulo.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) { pulo = v; }
        });
        c1.addView(linha(Textos.t("Velocidade constante"), Textos.t("O jogo anda sempre na velocidade certa (60 passos por segundo). Se o aparelho não acompanhar, ou com o limite em 30, alguns quadros deixam de ser desenhados em vez de o jogo ficar lento."), swPulo));
        c1.addView(divisoria());
        c1.addView(linha(Textos.t("Imagem"), Textos.t("16:9 mantém a proporção do jogo. Esticar ocupa a tela toda, deformando um pouco."),
                segmentado(new String[] { "16:9", Textos.t("Esticar") }, esticar ? 1 : 0,
                        new AoEscolher() { @Override public void escolheu(int i) { esticar = i == 1; } })));
        c1.addView(divisoria());
        final String[] resVal = { "854x480", "1280x720", "1600x900", "1920x1080", "2560x1440", "3840x2160" };
        final String[] resLbl = { "480p", "720p", "900p", "1080p", "1440p", "4K" };
        final String[] resFull = { "480p (854x480)", "720p (1280x720) - Default", "900p (1600x900)", "1080p (1920x1080)", "1440p (2560x1440)", "4K (3840x2160)" };
        int resIdxInit = 1;
        for (int i = 0; i < resVal.length; i++) {
            if (resVal[i].equals(resolucao)) { resIdxInit = i; break; }
        }
        final TextView btnRes = botao(resLbl[resIdxInit] + " \u25BE", false);
        btnRes.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int sel = 1;
                for (int i = 0; i < resVal.length; i++) {
                    if (resVal[i].equals(resolucao)) { sel = i; break; }
                }
                new android.app.AlertDialog.Builder(a)
                        .setTitle("Resolution (16:9)")
                        .setSingleChoiceItems(resFull, sel, new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int which) {
                                resolucao = resVal[which];
                                btnRes.setText(resLbl[which] + " \u25BE");
                                d.dismiss();
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });
        c1.addView(linha("Resolution (16:9)", "Internal rendering resolution (854x480 to 3840x2160). 720p is default; higher values sharpen 3D graphics but increase GPU load.", btnRes));
        c1.addView(divisoria());
        Switch swFps = new Switch(a);
        swFps.setChecked(medidor);
        swFps.getThumbDrawable().setTint(VERDE);
        swFps.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) { medidor = v; }
        });
        c1.addView(linha(Textos.t("Medidor de FPS"), Textos.t("No canto da tela: quadros por segundo na tela e a velocidade do jogo (100% = velocidade normal)."), swFps));

        // --- Accordion 3: Controls & Dynamic HUD
        LinearLayout c2 = criaAcordeon(cont, Textos.t("CONTROLES NA TELA") + " & HUD", false);
        final String[] ctlVal = { AjustesMGS2.CONTROLES_AUTO, AjustesMGS2.CONTROLES_SEMPRE, AjustesMGS2.CONTROLES_NUNCA };
        c2.addView(linha(Textos.t("Mostrar"), Textos.t("Automático esconde os botões quando um controle Bluetooth ou USB está ligado."),
                segmentado(new String[] { Textos.t("Automático"), Textos.t("Sempre"), Textos.t("Nunca") },
                        AjustesMGS2.CONTROLES_SEMPRE.equals(controles) ? 1 : AjustesMGS2.CONTROLES_NUNCA.equals(controles) ? 2 : 0,
                        new AoEscolher() { @Override public void escolheu(int i) { controles = ctlVal[i]; } })));
        c2.addView(divisoria());

        Switch swDyn = new Switch(a);
        swDyn.setChecked(dynamicHud);
        swDyn.getThumbDrawable().setTint(VERDE);
        swDyn.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) { dynamicHud = v; }
        });
        c2.addView(linha("Dynamic HUD (MGS2)", "Context-aware HUD mode switching (Exploration, Aiming, Codec, Cutscene).", swDyn));
        c2.addView(divisoria());

        LinearLayout op = new LinearLayout(a);
        op.setGravity(Gravity.CENTER_VERTICAL);
        final TextView valor = texto(opacidade + "%", 14, VERDE, true);
        valor.setMinWidth(dp(48));
        valor.setGravity(Gravity.END);
        SeekBar sb = new SeekBar(a);
        sb.setMax(90);
        sb.setProgress(opacidade - 10);
        sb.getProgressDrawable().setTint(VERDE);
        sb.getThumb().setTint(VERDE);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) { opacidade = v + 10; valor.setText(opacidade + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        op.addView(sb, new LinearLayout.LayoutParams(estreita ? 0 : dp(220), ViewGroup.LayoutParams.WRAP_CONTENT, estreita ? 1f : 0f));
        op.addView(valor);
        c2.addView(linha(Textos.t("Opacidade dos botões"), Textos.t("Mais baixo deixa os botões discretos por cima do jogo."), op));
        c2.addView(divisoria());

        Switch swVib = new Switch(a);
        swVib.setChecked(vibrar);
        swVib.getThumbDrawable().setTint(VERDE);
        swVib.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) { vibrar = v; }
        });
        c2.addView(linha(Textos.t("Vibrar ao tocar"), Textos.t("Um toque curto de vibração em cada botão."), swVib));

        if (acoes != null) {
            c2.addView(divisoria());
            TextView btnEditor = botao(Textos.t("Controles na tela"), false);
            btnEditor.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { persiste(); acoes.aoEditarHud(); }
            });
            c2.addView(linha("HUD Layout Editor", "Drag, resize, and customize on-screen button positions.", btnEditor));
        }

        // --- Accordion 4: Frame Generation (LSFG)
        LinearLayout c3 = criaAcordeon(cont, Textos.t("GERAÇÃO DE QUADROS (LSFG)"), false);
        c3.addView(linha(Textos.t("Geração de quadros"), Textos.t("Cria um quadro intermediário entre cada quadro do jogo: 60 viram 120 sem acelerar o jogo. Usa os shaders do Lossless Scaling (Steam) e acrescenta cerca de 1 quadro de atraso no controle."),
                segmentado(new String[] { Textos.t("Desligada"), "2x (120)" }, lsfg > 0 ? 1 : 0,
                        new AoEscolher() { @Override public void escolheu(int i) { lsfg = i; } })));
        c3.addView(divisoria());
        final int[] fluxoVal = { 100, 75, 50 };
        c3.addView(linha(Textos.t("Precisão do movimento"), Textos.t("Menor deixa a GPU mais livre, com mais erro nas bordas de objetos rápidos."),
                segmentado(new String[] { "100%", "75%", "50%" }, lsfgFluxo >= 100 ? 0 : lsfgFluxo >= 75 ? 1 : 2,
                        new AoEscolher() { @Override public void escolheu(int i) { lsfgFluxo = fluxoVal[i]; } })));
        c3.addView(divisoria());
        TextView importarDll = botao(Textos.t("Importar"), false);
        importarDll.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pedeDll(a); } });
        statusDll = texto(textoDll(a), 12, AjustesMGS2.temDll(a) ? VERDE : AVISO, false);
        LinearLayout ld = linha("Lossless.dll", null, importarDll);
        ((LinearLayout) ld.getChildAt(0)).addView(statusDll);
        c3.addView(ld);

        // --- Accordion 5: Data & Saves
        LinearLayout c4 = criaAcordeon(cont, "DATA & SAVES", false);
        statusSave = texto(textoSaves(a), 12, TEXTO2, false);
        LinearLayout saveBtns = new LinearLayout(a);
        saveBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnExport = botao("Export", false);
        TextView btnImport = botao("Import", false);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbp.leftMargin = dp(8);
        saveBtns.addView(btnExport);
        saveBtns.addView(btnImport, sbp);
        btnExport.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pedeExportSave(a); } });
        btnImport.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pedeImportSave(a); } });
        LinearLayout lSave = linha("Save Data Backup", null, saveBtns);
        ((LinearLayout) lSave.getChildAt(0)).addView(statusSave);
        c4.addView(lSave);

        // 4. Sticky Bottom Action Bar
        View topoBarra = new View(a);
        topoBarra.setBackgroundColor(BORDA);
        coluna.addView(topoBarra, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        LinearLayout barra = new LinearLayout(a);
        barra.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        barra.setBackgroundColor(0xF5050908);
        barra.setPadding(dp(16), dp(10), dp(16), dp(14));

        if (acoes != null) {
            TextView btnSalvar = botao(Textos.t("Salvar"), false);
            TextView btnJogar = botao(Textos.t("Jogar"), true);
            LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lb.leftMargin = dp(10);
            barra.addView(btnSalvar);
            barra.addView(btnJogar, lb);
            btnSalvar.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                persiste();
                Toast.makeText(a, "Settings saved.", Toast.LENGTH_SHORT).show();
            } });
            btnJogar.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                persiste();
                acoes.aoJogar();
            } });
            btnJogar.requestFocus();
        } else {
            TextView voltar = botao(Textos.t("Voltar"), false), salvar = botao(Textos.t("Salvar"), true);
            LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lb.leftMargin = dp(12);
            barra.addView(voltar, lb);
            barra.addView(salvar, lb);
            voltar.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (aoSair != null) aoSair.saiu(); } });
            salvar.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { persiste(); if (aoSair != null) aoSair.saiu(); } });
            salvar.requestFocus();
        }
        coluna.addView(barra, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return raiz;
    }
}
