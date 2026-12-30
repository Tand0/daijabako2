package com.github.tand0.daijabako2;

import com.github.tand0.daijabako2.util.GameConst;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Random;

/** マップの地形を乱数で作る。changeを呼ぶたびに、同じ色がまとまって陸や海らしくなる */
final class MapTerrain {

    static final int WIDTH = GameConst.WINDOW_MAP_X;
    static final int HEIGHT = GameConst.WINDOW_MAP_Y;

    private static final int[] COLORS = {
            0xFF2861AE, 0xFFC7DB7A, 0xFF63A2D8, 0xFFA8A098, 0xFF7BC066,
            0xFF7B9945, 0xFFD0D0D0, 0xFFFFFFFF, 0xFF663401};

    private final Random random = new Random();
    private final int[] pixels = new int[WIDTH * HEIGHT];
    private boolean created;

    /** 地形を1段階変える */
    void change() {
        if (created) {
            move();
        } else {
            create();
            created = true;
        }
    }

    /** 今の地形の色。次にchangeを呼ぶと中身が変わる */
    int[] getPixels() {
        return pixels;
    }

    void save(DataOutputStream out) throws IOException {
        for (int pixel : pixels) {
            out.writeInt(pixel);
        }
    }

    void restore(DataInputStream in) throws IOException {
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = in.readInt();
        }
        created = true;
    }

    private void create() {
        for (int i = 0; i < pixels.length; i++) {
            int color = 0;
            while (color < COLORS.length - 1 && 40 <= random.nextInt(100)) {
                color++;
            }
            pixels[i] = COLORS[color];
        }
    }

    /** 各点を、上下左右のどれかの色に変える。外側は海とみなす */
    private void move() {
        int sea = COLORS[0];
        int[] next = new int[4];
        for (int k = 0; k < 3; k++) {
            for (int x = 0; x < WIDTH; x++) {
                int above = sea;
                for (int y = 0; y < HEIGHT; y++) {
                    int i = y * WIDTH + x;
                    next[0] = above;
                    next[1] = x == 0 ? sea : pixels[i - 1];
                    next[2] = x == WIDTH - 1 ? sea : pixels[i + 1];
                    next[3] = y == HEIGHT - 1 ? sea : pixels[i + WIDTH];
                    above = pixels[i];
                    pixels[i] = next[random.nextInt(next.length)];
                }
            }
        }
    }
}
