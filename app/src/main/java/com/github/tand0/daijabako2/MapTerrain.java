package com.github.tand0.daijabako2;

import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.GameConst;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Random;

/**
 * マップの地形を乱数で作る。
 * 全体を多角形(ボロノイ図)に区切り、標高で海、砂浜、草原、森、山、雪に塗り分ける。
 * changeを呼ぶたびに海が引いて、陸が現れる。
 */
final class MapTerrain {

    static final int WIDTH = GameConst.WINDOW_MAP_X;
    static final int HEIGHT = GameConst.WINDOW_MAP_Y;

    /** 多角形の数 */
    private static final int CELLS = 420;
    /** 海にする多角形の割合 */
    private static final double SEA_RATE = 0.38;
    /** 海が引き終わるまでの段階の数。Stateがchangeを呼ぶ回数より少なくする */
    private static final int STEPS = 45;

    private static final int DEEP_SEA = 0xFF2861AE;
    private static final int SEA = 0xFF4A86C6;
    private static final int SHALLOW = 0xFF7DB6DD;
    private static final int SAND = 0xFFE6D8A2;
    private static final int GRASS = 0xFFA9C96A;
    private static final int FOREST = 0xFF5F9A4A;
    private static final int HILL = 0xFF8F8666;
    private static final int MOUNTAIN = 0xFFA8A098;
    private static final int SNOW = 0xFFF5F5F5;

    private final Random random;
    private final int[] pixels = new int[WIDTH * HEIGHT];
    private int step;

    /** 点ごとの、多角形の番号 */
    private int[] cells;
    /** 多角形ごとの標高 */
    private double[] heights;
    /** 多角形ごとの、陸になったときの色 */
    private int[] landColors;
    private double seaLevel;

    MapTerrain() {
        this(new Random());
    }

    MapTerrain(Random random) {
        this.random = random;
    }

    /** 地形を1段階変える。最初に呼んだときの地域は、必ず陸になる */
    void change(Collection<EventLocation> locations) {
        if (cells == null) {
            create(locations);
        }
        if (step < STEPS) {
            step++;
            paint(1 - (1 - seaLevel) * step / STEPS);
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
    }

    static boolean isSea(int color) {
        return color == DEEP_SEA || color == SEA || color == SHALLOW;
    }

    private void create(Collection<EventLocation> locations) {
        double[] xs = new double[CELLS];
        double[] ys = new double[CELLS];
        for (int i = 0; i < CELLS; i++) {
            xs[i] = random.nextDouble() * WIDTH;
            ys[i] = random.nextDouble() * HEIGHT;
        }
        int[] nearest = findNearest(xs, ys);
        for (int i = 0; i < 2; i++) {
            // 中心を真ん中に寄せて、多角形の大きさをそろえる
            moveToCenter(nearest, xs, ys);
            nearest = findNearest(xs, ys);
        }

        double[][] ground = createNoise(3, 5);
        double[][] wet = createNoise(4, 4);
        heights = new double[CELLS];
        for (int i = 0; i < CELLS; i++) {
            // 端に近いほど低くして、海で囲む
            double edge = Math.max(Math.abs(xs[i] / WIDTH * 2 - 1), Math.abs(ys[i] / HEIGHT * 2 - 1));
            heights[i] = ground[(int) ys[i]][(int) xs[i]] - 0.6 * edge * edge * edge;
        }
        double[] sorted = heights.clone();
        Arrays.sort(sorted);
        double low = sorted[0];
        double range = sorted[CELLS - 1] - low;
        for (int i = 0; i < CELLS; i++) {
            heights[i] = (heights[i] - low) / range;
        }
        seaLevel = (sorted[(int) (CELLS * SEA_RATE)] - low) / range;
        for (EventLocation location : locations) {
            int cell = nearest[location.getY() * WIDTH + location.getX()];
            heights[cell] = Math.max(heights[cell], seaLevel + 0.1 * (1 - seaLevel));
        }

        landColors = new int[CELLS];
        for (int i = 0; i < CELLS; i++) {
            double height = (heights[i] - seaLevel) / (1 - seaLevel);
            landColors[i] = height < 0.05 ? SAND
                    : height < 0.5 ? (0.5 < wet[(int) ys[i]][(int) xs[i]] ? FOREST : GRASS)
                    : height < 0.68 ? HILL
                    : height < 0.84 ? MOUNTAIN : SNOW;
        }
        cells = nearest;
    }

    private static int[] findNearest(double[] xs, double[] ys) {
        int[] nearest = new int[WIDTH * HEIGHT];
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                double min = Double.MAX_VALUE;
                for (int i = 0; i < xs.length; i++) {
                    double dx = x - xs[i];
                    double dy = y - ys[i];
                    double distance = dx * dx + dy * dy;
                    if (distance < min) {
                        min = distance;
                        nearest[y * WIDTH + x] = i;
                    }
                }
            }
        }
        return nearest;
    }

    private static void moveToCenter(int[] nearest, double[] xs, double[] ys) {
        double[] sumX = new double[xs.length];
        double[] sumY = new double[xs.length];
        int[] count = new int[xs.length];
        for (int i = 0; i < nearest.length; i++) {
            sumX[nearest[i]] += i % WIDTH;
            sumY[nearest[i]] += i / WIDTH;
            count[nearest[i]]++;
        }
        for (int i = 0; i < xs.length; i++) {
            if (0 < count[i]) {
                xs[i] = sumX[i] / count[i];
                ys[i] = sumY[i] / count[i];
            }
        }
    }

    /** 粗い乱数に細かい乱数を重ねて、0から1のなめらかな起伏を作る */
    private double[][] createNoise(int frequency, int octaves) {
        double[][] noise = new double[HEIGHT][WIDTH];
        double amplitude = 1;
        for (int octave = 0; octave < octaves; octave++) {
            double scale = (double) frequency / HEIGHT;
            double[][] grid = new double[frequency + 2][(int) (WIDTH * scale) + 2];
            for (double[] row : grid) {
                for (int x = 0; x < row.length; x++) {
                    row[x] = random.nextDouble();
                }
            }
            for (int y = 0; y < HEIGHT; y++) {
                int gridY = (int) (y * scale);
                double v = smooth(y * scale - gridY);
                for (int x = 0; x < WIDTH; x++) {
                    int gridX = (int) (x * scale);
                    double u = smooth(x * scale - gridX);
                    double top = grid[gridY][gridX] * (1 - u) + grid[gridY][gridX + 1] * u;
                    double bottom = grid[gridY + 1][gridX] * (1 - u) + grid[gridY + 1][gridX + 1] * u;
                    noise[y][x] += amplitude * (top * (1 - v) + bottom * v);
                }
            }
            amplitude /= 2;
            frequency *= 2;
        }
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (double[] row : noise) {
            for (double value : row) {
                min = Math.min(min, value);
                max = Math.max(max, value);
            }
        }
        for (double[] row : noise) {
            for (int x = 0; x < WIDTH; x++) {
                row[x] = (row[x] - min) / (max - min);
            }
        }
        return noise;
    }

    private static double smooth(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    /** 海面が指定の高さのときの色を塗る */
    private void paint(double level) {
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int i = y * WIDTH + x;
                double height = heights[cells[i]];
                if (height <= level) {
                    pixels[i] = level - 0.04 < height ? SHALLOW : level - 0.12 < height ? SEA : DEEP_SEA;
                } else {
                    // 左上から光を当てて、多角形の境目に陰影を付ける
                    double left = heights[cells[x == 0 ? i : i - 1]];
                    double above = heights[cells[y == 0 ? i : i - WIDTH]];
                    double light = (height - left + height - above) * 2.5;
                    pixels[i] = shade(landColors[cells[i]], 1 + Math.max(-0.2, Math.min(0.2, light)));
                }
            }
        }
    }

    private static int shade(int color, double rate) {
        int red = Math.min(255, (int) ((color >> 16 & 0xFF) * rate));
        int green = Math.min(255, (int) ((color >> 8 & 0xFF) * rate));
        int blue = Math.min(255, (int) ((color & 0xFF) * rate));
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }
}
