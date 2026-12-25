package android.view;

import android.graphics.Rect;

/** Where something goes in a larger space. */
public class Gravity {
    public Gravity() { }
    public static final int NO_GRAVITY = 0, AXIS_SPECIFIED = 1, AXIS_PULL_BEFORE = 2, AXIS_PULL_AFTER = 4, AXIS_CLIP = 8, AXIS_X_SHIFT = 0, AXIS_Y_SHIFT = 4;
    public static final int TOP = 48, BOTTOM = 80, LEFT = 3, RIGHT = 5, CENTER_VERTICAL = 16, FILL_VERTICAL = 112, CENTER_HORIZONTAL = 1, FILL_HORIZONTAL = 7, CENTER = 17, FILL = 119;
    public static final int CLIP_VERTICAL = 128, CLIP_HORIZONTAL = 8, HORIZONTAL_GRAVITY_MASK = 7, VERTICAL_GRAVITY_MASK = 112;
    public static final int DISPLAY_CLIP_VERTICAL = 0x10000000, DISPLAY_CLIP_HORIZONTAL = 0x01000000;
    public static final int RELATIVE_LAYOUT_DIRECTION = 0x00800000, START = RELATIVE_LAYOUT_DIRECTION | LEFT, END = RELATIVE_LAYOUT_DIRECTION | RIGHT, RELATIVE_HORIZONTAL_GRAVITY_MASK = START | END;

    /** One direction: the beginning and the end of a part of the size `n` in from .. to. `g` has the bits AXIS_... */
    private static long axis(int g, int n, int from, int to, int by) {
        int a, b;
        switch (g & (AXIS_PULL_BEFORE | AXIS_PULL_AFTER)) {
            case 0: a = from + (to - from - n) / 2 + by; b = a + n; break;
            case AXIS_PULL_BEFORE: a = from + by; b = a + n; break;
            case AXIS_PULL_AFTER: b = to - by; a = b - n; break;
            default: return pair(from + by, to + by);
        }
        if ((g & AXIS_CLIP) != 0) {
            if ((g & AXIS_PULL_BEFORE) == 0 && a < from) a = from;
            if ((g & AXIS_PULL_AFTER) == 0 && b > to) b = to;
        }
        return pair(a, b);
    }
    private static long pair(int a, int b) { return (long) a << 32 | b & 0xffffffffL; }

    public static void apply(int gravity, int w, int h, Rect container, Rect out) { apply(gravity, w, h, container, 0, 0, out); }
    public static void apply(int gravity, int w, int h, Rect container, Rect out, int direction) { apply(getAbsoluteGravity(gravity, direction), w, h, container, 0, 0, out); }
    public static void apply(int gravity, int w, int h, Rect container, int x, int y, Rect out, int direction) { apply(getAbsoluteGravity(gravity, direction), w, h, container, x, y, out); }
    public static void apply(int gravity, int w, int h, Rect container, int x, int y, Rect out) {
        long c = axis(gravity >> AXIS_X_SHIFT, w, container.left, container.right, x), r = axis(gravity >> AXIS_Y_SHIFT, h, container.top, container.bottom, y);
        out.set((int) (c >> 32), (int) (r >> 32), (int) c, (int) r);
    }

    /** Bring it back onto the display, by moving it or by cutting off what sticks out. */
    public static void applyDisplay(int gravity, Rect display, Rect it) {
        if ((gravity & DISPLAY_CLIP_VERTICAL) != 0) {
            it.top = Math.max(it.top, display.top);
            it.bottom = Math.min(it.bottom, display.bottom);
        } else {
            int by = it.top < display.top ? display.top - it.top : it.bottom > display.bottom ? display.bottom - it.bottom : 0;
            if (it.height() > display.height()) { it.top = display.top; it.bottom = display.bottom; } else { it.top += by; it.bottom += by; }
        }
        if ((gravity & DISPLAY_CLIP_HORIZONTAL) != 0) {
            it.left = Math.max(it.left, display.left);
            it.right = Math.min(it.right, display.right);
        } else {
            int by = it.left < display.left ? display.left - it.left : it.right > display.right ? display.right - it.right : 0;
            if (it.width() > display.width()) { it.left = display.left; it.right = display.right; } else { it.left += by; it.right += by; }
        }
    }
    public static void applyDisplay(int gravity, Rect display, Rect it, int direction) { applyDisplay(getAbsoluteGravity(gravity, direction), display, it); }

    public static boolean isVertical(int gravity) { return gravity > 0 && (gravity & VERTICAL_GRAVITY_MASK) != 0; }
    public static boolean isHorizontal(int gravity) { return gravity > 0 && (gravity & RELATIVE_HORIZONTAL_GRAVITY_MASK) != 0; }
    /** START and END as LEFT and RIGHT. The direction 1 is from right to left. */
    public static int getAbsoluteGravity(int gravity, int direction) {
        if ((gravity & RELATIVE_LAYOUT_DIRECTION) == 0) return gravity;
        boolean start = (gravity & START) == START, end = (gravity & END) == END;
        int g = gravity & ~RELATIVE_LAYOUT_DIRECTION;
        if (start) g = g & ~HORIZONTAL_GRAVITY_MASK | (direction == 1 ? RIGHT : LEFT); else if (end) g = g & ~HORIZONTAL_GRAVITY_MASK | (direction == 1 ? LEFT : RIGHT);
        return g;
    }
}
