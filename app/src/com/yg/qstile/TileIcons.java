package com.yg.qstile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/**
 * 磁贴图标生成器。
 *
 * 关键点：磁贴图标必须是**纯白单色**，SystemUI 不会把灰色位图补成白色，
 * 所以直接用 android.R.drawable.ic_menu_* 这类“灰底位图”会显得暗淡、和原生磁贴不一致。
 * 这里在运行时画出纯白单色位图（ARGB_8888），并按 24dp 设定 intrinsic 尺寸，效果与原生图标一致。
 */
public final class TileIcons {

    private static final int WHITE = 0xFFFFFFFF;

    private TileIcons() {}

    private static int sizePx(Context c) {
        return Math.round(24f * c.getResources().getDisplayMetrics().density);
    }

    private static int dpi(Context c) {
        return c.getResources().getDisplayMetrics().densityDpi;
    }

    private static Bitmap newBitmap(Context c) {
        int px = sizePx(c);
        Bitmap bm = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        bm.setDensity(dpi(c)); // px = 24*density 且 density=dpi/160 → intrinsic = 24dp
        return bm;
    }

    /** “5G” 文字图标（纯白） */
    public static Bitmap fiveG(Context c) {
        Bitmap bm = newBitmap(c);
        float size = bm.getWidth();
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(WHITE);
        p.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size * 0.52f);
        Paint.FontMetrics fm = p.getFontMetrics();
        float baseline = size / 2f - (fm.ascent + fm.descent) / 2f;
        cv.drawText("5G", size / 2f, baseline, p);
        return bm;
    }

    /** 亮度（太阳）图标（纯白），用于“极暗模式” */
    public static Bitmap sunLow(Context c) {
        Bitmap bm = newBitmap(c);
        float size = bm.getWidth();
        Canvas cv = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(WHITE);
        float cx = size / 2f, cy = size / 2f;

        // 中心圆
        p.setStyle(Paint.Style.FILL);
        cv.drawCircle(cx, cy, size * 0.15f, p);

        // 八条短射线
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(size * 0.07f);
        p.setStrokeCap(Paint.Cap.ROUND);
        float r1 = size * 0.26f, r2 = size * 0.40f;
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            float x1 = (float) (cx + Math.cos(a) * r1);
            float y1 = (float) (cy + Math.sin(a) * r1);
            float x2 = (float) (cx + Math.cos(a) * r2);
            float y2 = (float) (cy + Math.sin(a) * r2);
            cv.drawLine(x1, y1, x2, y2, p);
        }
        return bm;
    }
}
