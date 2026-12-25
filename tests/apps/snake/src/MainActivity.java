package id.azzura.test.snake;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.util.*;

/** A game that draws itself: Canvas, Handler, touch and keys. */
public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle state) { super.onCreate(state); Game g = new Game(this); setContentView(g); g.requestFocus(); }

    static class Game extends View {
        static final int N = 18;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Handler handler = new Handler(Looper.getMainLooper());
        final Random random = new Random(7);
        final Deque<Point> body = new ArrayDeque<>();
        Point food = new Point(12, 9);
        int dx = 1, dy = 0, score = 0, steps = 0;
        boolean over;
        float downX, downY;

        Game(Context c) { super(c); setFocusable(true); for (int i = 0; i < 4; i++) body.addFirst(new Point(3 + i, 9)); handler.postDelayed(this::step, 120); }
        void step() {
            if (over) return;
            Point h = body.peekFirst(), n = new Point(Math.floorMod(h.x + dx, N), Math.floorMod(h.y + dy, N));
            if (body.contains(n)) over = true; else { body.addFirst(n); if (n.equals(food)) { score++; food = new Point(random.nextInt(N), random.nextInt(N)); } else body.removeLast(); }
            steps++;
            invalidate();
            handler.postDelayed(this::step, 120);
        }
        @Override protected void onDraw(Canvas c) {
            float cell = Math.min(getWidth(), getHeight()) / (float) N, top = (getHeight() - cell * N) / 2;
            c.drawColor(Color.parseColor("#101820"));
            paint.setShader(new LinearGradient(0, top, 0, top + cell * N, 0xFF1B2A36, 0xFF14202A, Shader.TileMode.CLAMP));
            c.drawRect(0, top, cell * N, top + cell * N, paint);
            paint.setShader(null);
            c.save();
            c.translate(0, top);
            paint.setColor(0xFFFF5252);
            c.drawCircle((food.x + .5f) * cell, (food.y + .5f) * cell, cell * .4f, paint);
            int i = 0;
            for (Point p : body) { paint.setColor(i++ == 0 ? 0xFFB9F6CA : 0xFF00C853); c.drawRoundRect(new RectF(p.x * cell + 1, p.y * cell + 1, (p.x + 1) * cell - 1, (p.y + 1) * cell - 1), 5, 5, paint); }
            c.restore();
            paint.setColor(Color.WHITE);
            paint.setTextSize(20);
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawText(over ? "Game over: " + score : "Score " + score, getWidth() / 2f, top / 2 + 8, paint);
        }
        void turn(int x, int y) { if (x != -dx || y != -dy) { dx = x; dy = y; } }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); }
            if (e.getAction() == MotionEvent.ACTION_UP) { float x = e.getX() - downX, y = e.getY() - downY; if (Math.abs(x) > Math.abs(y)) turn(x > 0 ? 1 : -1, 0); else turn(0, y > 0 ? 1 : -1); }
            return true;
        }
        @Override public boolean onKeyDown(int k, KeyEvent e) {
            switch (k) { case KeyEvent.KEYCODE_DPAD_UP: turn(0, -1); return true; case KeyEvent.KEYCODE_DPAD_DOWN: turn(0, 1); return true; case KeyEvent.KEYCODE_DPAD_LEFT: turn(-1, 0); return true; case KeyEvent.KEYCODE_DPAD_RIGHT: turn(1, 0); return true; }
            return super.onKeyDown(k, e);
        }
    }
}
