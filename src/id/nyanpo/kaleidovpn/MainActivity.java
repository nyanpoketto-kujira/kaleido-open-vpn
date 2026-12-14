package id.nyanpo.kaleidovpn;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.VpnService;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * UI satu layar gaya pastel neubrutalism Kaleido (token persis panel admin
 * + launcher nyanpo home): latar krem #f6f4ee, kartu putih, border hitam
 * 3dp, radius 14dp, hard shadow offset tanpa blur, palet lilac/mint/coral/
 * butter/sky sebagai strip aksen dan chip, ikon garis gaya Lucide di dalam
 * chip kotak pastel berborder hitam. Tanpa unicode/emoji sebagai ikon.
 *
 * Ini restyle UI saja; logika VPN ada di KaleidoVpnService dan tidak berubah.
 */
public class MainActivity extends Activity {
    // Token warna panel admin Kaleido (persis).
    private static final int CREAM = Color.parseColor("#f6f4ee");
    private static final int LILAC = Color.parseColor("#c4b5fd");
    private static final int MINT = Color.parseColor("#86efac");
    private static final int CORAL = Color.parseColor("#fda4af");
    private static final int BUTTER = Color.parseColor("#fde68a");
    private static final int SKY = Color.parseColor("#93c5fd");
    private static final int INK = Color.parseColor("#0b0b0f");
    private static final int MUTED = Color.parseColor("#4a4a52");
    private static final int WHITE = Color.WHITE;

    private TextView statusText;
    private TextView statusDesc;
    private TextView statusPill;
    private FrameLayout powerChip;
    private TextView toggle;
    private LayerDrawable toggleBg;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(CREAM);
        getWindow().setNavigationBarColor(CREAM);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(CREAM);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(header());
        root.addView(statusCard(), topMargin(18));
        toggle = toggleButton();
        root.addView(toggle, topMargin(16));
        root.addView(stepsCard(), topMargin(18));
        root.addView(infoCard(), topMargin(16));
        root.addView(footer(), topMargin(20));

        unclip(root);
        setContentView(scroll);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    // ---------- potongan layar ----------

    private View header() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        row.addView(glyphChip("shield", LILAC, 48, -4f));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("Kaleido VPN", 30f, INK, true, true, true);
        col.addView(title);
        TextView sub = text("Jembatan login OverField CN\nke server Kaleido", 13f, MUTED, false, false, false);
        sub.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams subLp = wrap();
        subLp.topMargin = dp(3);
        col.addView(sub, subLp);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.leftMargin = dp(12);
        row.addView(col, colLp);

        TextView tag = cornerTag("v1.1", BUTTER, 4f);
        LinearLayout.LayoutParams tagLp = wrap();
        tagLp.gravity = Gravity.TOP;
        row.addView(tag, tagLp);
        return row;
    }

    private View statusCard() {
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);

        powerChip = glyphChip("power", CORAL, 46, -3f);
        inner.addView(powerChip);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(labelText("Status VPN"));
        statusText = text("Mati", 20f, INK, true, true, true);
        LinearLayout.LayoutParams stLp = wrap();
        stLp.topMargin = dp(2);
        col.addView(statusText, stLp);
        statusDesc = text("", 13f, MUTED, false, false, false);
        statusDesc.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams sdLp = wrap();
        sdLp.topMargin = dp(2);
        col.addView(statusDesc, sdLp);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.leftMargin = dp(12);
        inner.addView(col, colLp);

        statusPill = pill("MATI", CORAL, -3f);
        LinearLayout.LayoutParams pillLp = wrap();
        pillLp.gravity = Gravity.TOP;
        pillLp.leftMargin = dp(8);
        inner.addView(statusPill, pillLp);

        return card(SKY, inner);
    }

    private TextView toggleButton() {
        TextView btn = text("Nyalakan VPN", 17f, INK, true, true, true);
        btn.setGravity(Gravity.CENTER);
        toggleBg = shadowBg(MINT, 14, 3, 4);
        btn.setBackground(toggleBg);
        // Padding kanan/bawah dilebihkan sebesar ruang shadow (4+3)
        // supaya teks tetap terpusat di wajah tombol.
        btn.setPadding(dp(16), dp(14), dp(23), dp(21));
        btn.setMinHeight(dp(64));
        btn.setClickable(true);
        btn.setFocusable(true);
        pressable(btn);
        btn.setOnClickListener(v -> onToggle());
        return btn;
    }

    private View stepsCard() {
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.addView(cardHeader("check", BUTTER, "Cara pakai"));
        inner.addView(stepRow(1, MINT, -3f, "Tekan tombol Nyalakan VPN di atas."), topMargin(12));
        inner.addView(stepRow(2, SKY, 2f, "Izinkan permintaan VPN dari Android."), topMargin(10));
        inner.addView(stepRow(3, LILAC, -2f, "Buka game OverField dan login seperti biasa."), topMargin(10));
        inner.addView(stepRow(4, CORAL, 3f, "Selesai main, balik ke sini lalu tekan Matikan VPN."), topMargin(10));
        return card(BUTTER, inner);
    }

    private View stepRow(int number, int fill, float rotate, String body) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView num = text(String.valueOf(number), 15f, INK, true, true, true);
        num.setGravity(Gravity.CENTER);
        num.setBackground(shadowBg(fill, 9, 3, 3));
        num.setPadding(0, dp(3), dp(6), dp(9));
        num.setRotation(rotate);
        row.addView(num, new LinearLayout.LayoutParams(dp(36), dp(36)));

        TextView tv = text(body, 14f, INK, false, false, false);
        tv.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tvLp.leftMargin = dp(11);
        row.addView(tv, tvLp);
        return row;
    }

    private View infoCard() {
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.addView(cardHeader("globe", LILAC, "Yang dibelokkan"));
        inner.addView(domainRow(SKY, "server.of.yuuyuu.cc", "Dispatch server game"), topMargin(12));
        inner.addView(domainRow(MINT, "sdkapi-of.inutan.com", "Login SDK"), topMargin(10));
        TextView note = text("Hanya trafik game OverField yang lewat VPN ini. "
                + "Aplikasi lain jalan langsung, tidak terpengaruh.",
                13f, MUTED, false, false, false);
        note.setLineSpacing(0f, 1.2f);
        inner.addView(note, topMargin(12));
        return card(LILAC, inner);
    }

    private View domainRow(int fill, String domain, String desc) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(glyphChip("server", fill, 34, 0f));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(domain, 14f, INK, true, false, false));
        col.addView(text(desc, 12f, MUTED, false, false, false));
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.leftMargin = dp(10);
        row.addView(col, colLp);
        return row;
    }

    private View cardHeader(String glyph, int fill, String title) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(glyphChip(glyph, fill, 36, -3f));
        TextView tv = text(title, 17f, INK, true, true, true);
        LinearLayout.LayoutParams tvLp = wrap();
        tvLp.leftMargin = dp(10);
        row.addView(tv, tvLp);
        return row;
    }

    private View footer() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.addView(new GlyphView(this, "sparkle"),
                new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView tv = text("Kaleido • nyanpo.my.id", 12f, MUTED, true, true, true);
        LinearLayout.LayoutParams tvLp = wrap();
        tvLp.leftMargin = dp(7);
        tvLp.rightMargin = dp(7);
        row.addView(tv, tvLp);
        row.addView(new GlyphView(this, "sparkle"),
                new LinearLayout.LayoutParams(dp(16), dp(16)));
        return row;
    }

    // ---------- keadaan + aksi (logika lama, tidak berubah) ----------

    private void refresh() {
        boolean on = KaleidoVpnService.running;
        statusText.setText(on ? "Aktif" : "Mati");
        statusDesc.setText(on
                ? "Silakan buka game-nya, login seperti biasa."
                : "Nyalakan dulu sebelum membuka game.");
        statusPill.setText(on ? "AKTIF" : "MATI");
        statusPill.setBackground(shadowBg(on ? MINT : CORAL, 999, 3, 3));
        powerChip.setBackground(shadowBg(on ? MINT : CORAL, 10, 3, 3));
        toggle.setText(on ? "Matikan VPN" : "Nyalakan VPN");
        toggleBg = shadowBg(on ? CORAL : MINT, 14, 3, 4);
        toggle.setBackground(toggleBg);
    }

    private void onToggle() {
        if (KaleidoVpnService.running) {
            Intent i = new Intent(this, KaleidoVpnService.class);
            i.setAction(KaleidoVpnService.ACTION_STOP);
            startService(i);
            toggle.postDelayed(this::refresh, 500);
            return;
        }
        Intent prepare = VpnService.prepare(this);
        if (prepare != null) {
            startActivityForResult(prepare, 1);
        } else {
            startVpn();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1 && resultCode == RESULT_OK) startVpn();
        refresh();
    }

    private void startVpn() {
        Intent i = new Intent(this, KaleidoVpnService.class);
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
        toggle.postDelayed(this::refresh, 800);
    }

    // ---------- komponen gaya kita ----------

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private float dpF(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams topMargin(int marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(marginDp);
        return lp;
    }

    /**
     * Wajah berwarna + border hitam + hard shadow offset di kanan-bawah,
     * tanpa blur. Ruang napas ekstra 3dp di kanan/bawah supaya sudut
     * shadow (termasuk saat elemen dimiringkan) tidak kepotong tepi view.
     */
    private LayerDrawable shadowBg(int fill, int radiusDp, int borderDp, int shadowDp) {
        GradientDrawable shadow = new GradientDrawable();
        shadow.setShape(GradientDrawable.RECTANGLE);
        shadow.setCornerRadius(dpF(radiusDp));
        shadow.setColor(INK);
        GradientDrawable main = new GradientDrawable();
        main.setShape(GradientDrawable.RECTANGLE);
        main.setCornerRadius(dpF(radiusDp));
        main.setColor(fill);
        main.setStroke(dp(borderDp), INK);
        int extraDp = 3;
        LayerDrawable layer = new LayerDrawable(new Drawable[]{shadow, main});
        layer.setLayerInset(0, dp(shadowDp), dp(shadowDp), dp(extraDp), dp(extraDp));
        layer.setLayerInset(1, 0, 0, dp(shadowDp + extraDp), dp(shadowDp + extraDp));
        return layer;
    }

    /** Kartu putih berstrip aksen pastel + hard shadow, gaya panel admin. */
    private FrameLayout card(int stripColor, LinearLayout inner) {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(shadowBg(WHITE, 14, 3, 4));
        frame.setClipChildren(false);
        frame.setClipToPadding(false);

        View strip = new View(this);
        // Sudut atas strip melengkung radius 11dp (= radius kartu 14dp
        // dikurangi border 3dp) supaya mengikuti lengkungan kartu,
        // tidak kotak siku yang menonjol di sudut.
        GradientDrawable stripBg = new GradientDrawable();
        stripBg.setShape(GradientDrawable.RECTANGLE);
        float r = dpF(11f);
        stripBg.setCornerRadii(new float[]{r, r, r, r, 0f, 0f, 0f, 0f});
        stripBg.setColor(stripColor);
        strip.setBackground(stripBg);
        FrameLayout.LayoutParams stripLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(9));
        stripLp.setMargins(dp(3), dp(3), dp(10), 0);
        frame.addView(strip, stripLp);

        View divider = new View(this);
        divider.setBackgroundColor(INK);
        FrameLayout.LayoutParams divLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        divLp.setMargins(dp(3), dp(12), dp(10), 0);
        frame.addView(divider, divLp);

        inner.setPadding(dp(14), dp(21), dp(21), dp(19));
        frame.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return frame;
    }

    /** Ikon garis gaya Lucide di dalam chip kotak pastel berborder hitam. */
    private FrameLayout glyphChip(String kind, int fill, int sizeDp, float rotate) {
        FrameLayout chip = new FrameLayout(this);
        chip.setBackground(shadowBg(fill, 10, 3, 3));
        chip.setRotation(rotate);
        GlyphView glyph = new GlyphView(this, kind);
        // Padding dalam lega: ±19% wajah chip tiap sisi, jadi kotak glyph
        // ±62% wajah chip dan tidak mepet ke border.
        // (Wajah chip = sizeDp - 3; sisa 6dp layout adalah ruang shadow.)
        int pad = dp(Math.round((sizeDp - 3) * 0.19f));
        glyph.setPadding(pad, pad, pad, pad);
        FrameLayout.LayoutParams glyphLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        glyphLp.setMargins(0, 0, dp(6), dp(6));
        chip.addView(glyph, glyphLp);
        chip.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp + 3), dp(sizeDp + 3)));
        return chip;
    }

    private TextView pill(String s, int fill, float rotate) {
        TextView tv = text(s, 11f, INK, true, true, true);
        tv.setBackground(shadowBg(fill, 999, 3, 3));
        tv.setPadding(dp(11), dp(4), dp(17), dp(10));
        tv.setRotation(rotate);
        tv.setLetterSpacing(0.06f);
        return tv;
    }

    private TextView cornerTag(String s, int fill, float rotate) {
        TextView tv = text(s, 10f, INK, true, true, true);
        tv.setBackground(shadowBg(fill, 7, 3, 3));
        tv.setPadding(dp(8), dp(3), dp(14), dp(9));
        tv.setRotation(rotate);
        tv.setLetterSpacing(0.06f);
        return tv;
    }

    private TextView text(String s, float sizeSp, int color,
                          boolean bold, boolean italic, boolean skew) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        int style = bold && italic ? Typeface.BOLD_ITALIC
                : bold ? Typeface.BOLD
                : italic ? Typeface.ITALIC
                : Typeface.NORMAL;
        tv.setTypeface(Typeface.create(Typeface.SANS_SERIF, style));
        if (skew) tv.getPaint().setTextSkewX(-0.18f);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    private TextView labelText(String s) {
        TextView tv = text(s.toUpperCase(Locale.ROOT), 10.5f, MUTED, true, true, true);
        tv.setLetterSpacing(0.07f);
        return tv;
    }

    /**
     * Tombol fisik neubrutalism: saat ditekan wajah tombol bergeser ke arah
     * hard shadow-nya dan shadow menyusut (diam di layar); dilepas balik.
     */
    private void pressable(View view) {
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    setPressedLook(v, true);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    setPressedLook(v, false);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    private void setPressedLook(View v, boolean pressed) {
        int shift = pressed ? dp(3) : 0;
        v.setTranslationX(shift);
        v.setTranslationY(shift);
        if (toggleBg != null && toggleBg.getNumberOfLayers() > 1) {
            // Shadow digeser balik di dalam view supaya diam di layar:
            // inset kiri/atas shadow 4dp -> 1dp saat wajah maju 3dp.
            int inset = pressed ? dp(1) : dp(4);
            toggleBg.setLayerInset(0, inset, inset, dp(3), dp(3));
        }
    }

    /**
     * Matikan clipping di container supaya hard shadow dan sudut elemen
     * miring Y2K menggambar utuh melewati batas baris induknya.
     */
    private void unclip(View view) {
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            group.setClipChildren(false);
            group.setClipToPadding(false);
            for (int i = 0; i < group.getChildCount(); i++) unclip(group.getChildAt(i));
        }
    }

    /** Ikon garis gaya Lucide, digambar sendiri di Canvas (grid 24). */
    static class GlyphView extends View {
        private final String kind;
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        GlyphView(Context context, String kind) {
            super(context);
            this.kind = kind;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setColor(INK);
            stroke.setStrokeWidth(2.3f);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(INK);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            // Hormati padding: glyph di kotak konten di dalam padding,
            // terpusat — tanpa ini glyph mepet ke border chip.
            int contentW = Math.max(1, getWidth() - getPaddingLeft() - getPaddingRight());
            int contentH = Math.max(1, getHeight() - getPaddingTop() - getPaddingBottom());
            float s = Math.min(contentW, contentH) / 24f;
            canvas.save();
            canvas.translate(getPaddingLeft() + (contentW - 24f * s) / 2f,
                    getPaddingTop() + (contentH - 24f * s) / 2f);
            canvas.scale(s, s);
            switch (kind) {
                case "shield": {
                    Path p = new Path();
                    p.moveTo(12f, 2.8f);
                    p.lineTo(19f, 5.6f);
                    p.lineTo(19f, 11f);
                    p.cubicTo(19f, 16f, 16f, 19.2f, 12f, 21.2f);
                    p.cubicTo(8f, 19.2f, 5f, 16f, 5f, 11f);
                    p.lineTo(5f, 5.6f);
                    p.close();
                    canvas.drawPath(p, stroke);
                    Path check = new Path();
                    check.moveTo(8.8f, 11.8f);
                    check.lineTo(11f, 14f);
                    check.lineTo(15.4f, 9.4f);
                    canvas.drawPath(check, stroke);
                    break;
                }
                case "power": {
                    canvas.drawLine(12f, 3f, 12f, 11f, stroke);
                    canvas.drawArc(new RectF(5.2f, 6.2f, 18.8f, 19.8f),
                            -52f, 284f, false, stroke);
                    break;
                }
                case "check": {
                    Path p = new Path();
                    p.moveTo(4f, 12.5f);
                    p.lineTo(9.5f, 18f);
                    p.lineTo(20f, 6.5f);
                    canvas.drawPath(p, stroke);
                    break;
                }
                case "globe": {
                    canvas.drawCircle(12f, 12f, 9f, stroke);
                    canvas.drawLine(3f, 12f, 21f, 12f, stroke);
                    Path p = new Path();
                    p.moveTo(12f, 3f);
                    p.cubicTo(15.2f, 6f, 15.2f, 18f, 12f, 21f);
                    p.cubicTo(8.8f, 18f, 8.8f, 6f, 12f, 3f);
                    canvas.drawPath(p, stroke);
                    break;
                }
                case "server": {
                    canvas.drawRoundRect(new RectF(3f, 4f, 21f, 11f), 2f, 2f, stroke);
                    canvas.drawRoundRect(new RectF(3f, 13f, 21f, 20f), 2f, 2f, stroke);
                    canvas.drawCircle(7f, 7.5f, 0.9f, fill);
                    canvas.drawCircle(7f, 16.5f, 0.9f, fill);
                    break;
                }
                case "sparkle": {
                    Paint sparkFill = new Paint(Paint.ANTI_ALIAS_FLAG);
                    sparkFill.setStyle(Paint.Style.FILL);
                    sparkFill.setColor(BUTTER);
                    Paint sparkStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
                    sparkStroke.setStyle(Paint.Style.STROKE);
                    sparkStroke.setColor(INK);
                    sparkStroke.setStrokeWidth(1.6f);
                    sparkStroke.setStrokeJoin(Paint.Join.ROUND);
                    Path p = new Path();
                    p.moveTo(12f, 1f);
                    p.lineTo(14.5f, 9.5f);
                    p.lineTo(23f, 12f);
                    p.lineTo(14.5f, 14.5f);
                    p.lineTo(12f, 23f);
                    p.lineTo(9.5f, 14.5f);
                    p.lineTo(1f, 12f);
                    p.lineTo(9.5f, 9.5f);
                    p.close();
                    canvas.drawPath(p, sparkFill);
                    canvas.drawPath(p, sparkStroke);
                    break;
                }
                default:
                    canvas.drawCircle(12f, 12f, 8f, stroke);
                    break;
            }
            canvas.restore();
        }
    }
}
