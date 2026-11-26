package com.authenchart.kiosk.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.WebView;
import android.widget.FrameLayout;

import java.util.Locale;

/**
 * โหมดเคอร์เซอร์สำหรับรีโมททีวี
 * - ปุ่มลูกศร = เลื่อนลูกศรบนจอ (กดค้าง = เร็วขึ้น)
 * - ปุ่ม OK = แตะตรงตำแหน่งลูกศร (ส่ง touch event ให้ WebView เหมือนนิ้วแตะจอ)
 * - เลื่อนชนขอบจอ = เลื่อนหน้าเว็บ (เลื่อนกล่องที่ scroll ได้ใต้ลูกศร ถ้าไม่มีก็เลื่อนทั้งหน้า)
 */
public final class TvCursor {
    private final WebView web;
    private final PointerView pointer;
    private final float density;
    private boolean visible = true;
    private float x, y;

    public TvCursor(Context ctx, FrameLayout container, WebView web) {
        this.web = web;
        this.density = ctx.getResources().getDisplayMetrics().density;
        pointer = new PointerView(ctx);
        int size = Math.round(32 * density);
        container.addView(pointer, new FrameLayout.LayoutParams(size, size));
        container.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (x == 0 && y == 0) { x = (r - l) / 2f; y = (b - t) / 2f; }
            clamp();
            place();
        });
    }

    public void setVisible(boolean v) {
        visible = v;
        pointer.setVisibility(v ? View.VISIBLE : View.GONE);
    }

    public boolean isVisible() { return visible; }

    /** เลื่อนลูกศรตามปุ่ม — คืน true ถ้าจัดการแล้ว */
    public boolean move(KeyEvent e) {
        int dx = 0, dy = 0;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: dx = -1; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dx = 1; break;
            case KeyEvent.KEYCODE_DPAD_UP: dy = -1; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dy = 1; break;
            default: return false;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        int rep = Math.min(e.getRepeatCount(), 25);
        float step = (10 + rep * 2.2f) * density;   // กดค้าง = เร่งความเร็ว
        float w = web.getWidth(), h = web.getHeight();
        float nx = x + dx * step, ny = y + dy * step;
        float m = 2 * density;
        boolean atEdge = (dx < 0 && nx < m) || (dx > 0 && nx > w - m)
                || (dy < 0 && ny < m) || (dy > 0 && ny > h - m);
        x = nx; y = ny;
        clamp();
        place();
        if (atEdge) scroll(dx, dy, rep);
        return true;
    }

    /** แตะที่ตำแหน่งลูกศร */
    public void tap() {
        web.requestFocus();
        long t = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        MotionEvent up = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0);
        up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        web.dispatchTouchEvent(down);
        web.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
        pointer.flash();
    }

    private void scroll(int dx, int dy, int rep) {
        float w = Math.max(1, web.getWidth()), h = Math.max(1, web.getHeight());
        int amount = 60 + rep * 12;   // CSS px
        String js = String.format(Locale.US,
                "(function(fx,fy,dx,dy){var x=fx*innerWidth,y=fy*innerHeight,e=document.elementFromPoint(x,y);"
                        + "while(e&&e!==document.body&&e!==document.documentElement){var s=getComputedStyle(e);"
                        + "if((dy&&e.scrollHeight>e.clientHeight+1&&/(auto|scroll)/.test(s.overflowY))||"
                        + "(dx&&e.scrollWidth>e.clientWidth+1&&/(auto|scroll)/.test(s.overflowX))){"
                        + "var bt=e.scrollTop,bl=e.scrollLeft;e.scrollBy(dx,dy);if(e.scrollTop!==bt||e.scrollLeft!==bl)return;}"
                        + "e=e.parentElement;}window.scrollBy(dx,dy);})(%f,%f,%d,%d)",
                x / w, y / h, dx * amount, dy * amount);
        web.evaluateJavascript(js, null);
    }

    private void clamp() {
        float w = web.getWidth(), h = web.getHeight();
        if (w <= 0 || h <= 0) return;
        x = Math.max(0, Math.min(w - 1, x));
        y = Math.max(0, Math.min(h - 1, y));
    }

    private void place() {
        // ปลายลูกศรอยู่มุมซ้ายบนของ view
        pointer.setTranslationX(x);
        pointer.setTranslationY(y);
    }

    /** รูปลูกศรเมาส์ ขาวขอบดำ เห็นชัดทั้งพื้นสว่างและพื้นมืด */
    private static final class PointerView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private boolean pressed;

        PointerView(Context ctx) {
            super(ctx);
            setFocusable(false);
            setClickable(false);
            fill.setColor(Color.WHITE);
            stroke.setColor(Color.BLACK);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            setElevation(100f);
        }

        void flash() {
            pressed = true;
            invalidate();
            postDelayed(() -> { pressed = false; invalidate(); }, 150);
        }

        @Override
        protected void onDraw(Canvas c) {
            float s = getWidth() / 32f;
            stroke.setStrokeWidth(2 * s);
            fill.setColor(pressed ? 0xFFF59E0B : Color.WHITE);
            path.reset();
            path.moveTo(2 * s, 2 * s);
            path.lineTo(2 * s, 26 * s);
            path.lineTo(8.5f * s, 20 * s);
            path.lineTo(13 * s, 29 * s);
            path.lineTo(17 * s, 27 * s);
            path.lineTo(12.5f * s, 18.5f * s);
            path.lineTo(21 * s, 18.5f * s);
            path.close();
            c.drawPath(path, fill);
            c.drawPath(path, stroke);
        }
    }
}
