package io.github.beatum.ocr.utils;

import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class OCRUtils {
    public static void ensureDir(Path path) throws IOException { Files.createDirectories(path); }

    public static Mat resizeKeepRatio(Mat img, int maxSideLen, int multiple) {
        int h = img.rows(), w = img.cols();
        double ratio = 1.0;
        int maxSide = Math.max(h, w);
        if (maxSide > maxSideLen) ratio = maxSideLen / (double) maxSide;
        int resizeH = (int) Math.round(h * ratio / multiple) * multiple;
        int resizeW = (int) Math.round(w * ratio / multiple) * multiple;
        resizeH = Math.max(multiple, resizeH);
        resizeW = Math.max(multiple, resizeW);
        Mat resized = new Mat();
        Imgproc.resize(img, resized, new Size(resizeW, resizeH));
        return resized;
    }

    public static float[][][][] normalizeCHW(Mat imgBgr) {
        Mat rgb = new Mat();
        try {
            Imgproc.cvtColor(imgBgr, rgb, Imgproc.COLOR_BGR2RGB);
            int h = rgb.rows(), w = rgb.cols();
            float[][][][] out = new float[1][3][h][w];
            double[] mean = {0.485, 0.456, 0.406};
            double[] std = {0.229, 0.224, 0.225};
            byte[] data = new byte[h * w * 3];
            rgb.get(0, 0, data);
            int idx = 0;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int r = data[idx++] & 0xff, g = data[idx++] & 0xff, b = data[idx++] & 0xff;
                out[0][0][y][x] = (float) ((r / 255.0 - mean[0]) / std[0]);
                out[0][1][y][x] = (float) ((g / 255.0 - mean[1]) / std[1]);
                out[0][2][y][x] = (float) ((b / 255.0 - mean[2]) / std[2]);
            }
            return out;
        } finally {
            rgb.release();
        }
    }

    public static Point[] orderPointsClockwise(Point[] pts) {
        Point[] rect = new Point[4];
        double minSum = Double.MAX_VALUE, maxSum = -Double.MAX_VALUE, minDiff = Double.MAX_VALUE, maxDiff = -Double.MAX_VALUE;
        for (Point p : pts) {
            double sum = p.x + p.y;
            double diff = p.y - p.x;
            if (sum < minSum) { minSum = sum; rect[0] = p; }
            if (sum > maxSum) { maxSum = sum; rect[2] = p; }
            if (diff < minDiff) { minDiff = diff; rect[1] = p; }
            if (diff > maxDiff) { maxDiff = diff; rect[3] = p; }
        }
        return rect;
    }

    public static Mat cropRotateTextLine(Mat img, Point[] box) {
        Point[] ordered = orderPointsClockwise(box);
        double w1 = distance(ordered[0], ordered[1]), w2 = distance(ordered[2], ordered[3]);
        double h1 = distance(ordered[0], ordered[3]), h2 = distance(ordered[1], ordered[2]);
        int width = Math.max(1, (int) Math.max(w1, w2));
        int height = Math.max(1, (int) Math.max(h1, h2));
        MatOfPoint2f src = new MatOfPoint2f(ordered[0], ordered[1], ordered[2], ordered[3]);
        MatOfPoint2f dst = new MatOfPoint2f(new Point(0, 0), new Point(width - 1, 0), new Point(width - 1, height - 1), new Point(0, height - 1));
        Mat m = Imgproc.getPerspectiveTransform(src, dst);
        Mat crop = new Mat();
        Imgproc.warpPerspective(img, crop, m, new Size(width, height), Imgproc.INTER_LINEAR, Core.BORDER_REPLICATE, new Scalar(0, 0, 0));
        m.release();
        if (crop.rows() > crop.cols() * 1.5) {
            Mat rotated = new Mat();
            Core.rotate(crop, rotated, Core.ROTATE_90_CLOCKWISE);
            crop.release();
            return rotated;
        }
        return crop;
    }

    public static double distance(Point a, Point b) {
        double dx = a.x - b.x, dy = a.y - b.y;
        return Math.sqrt(dx * dx + dy * dy);
    }

    public static float[] softmax(float[] x) {
        float max = -Float.MAX_VALUE;
        for (float v : x) if (v > max) max = v;
        double sum = 0.0;
        float[] e = new float[x.length];
        for (int i = 0; i < x.length; i++) { e[i] = (float) Math.exp(x[i] - max); sum += e[i]; }
        for (int i = 0; i < e.length; i++) e[i] = (float) (e[i] / sum);
        return e;
    }

    @SuppressWarnings("unchecked")
    public static List<String> loadCharacterList(Path path) throws IOException {
        List<String> chars = new ArrayList<String>();
        chars.add("blank");
        if (!Files.exists(path)) throw new IOException("Character config not found: " + path);
        String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        try {
            Object data = new Yaml().load(text);
            if (data instanceof Map) {
                Map<Object, Object> map = (Map<Object, Object>) data;
                Object ppObj = map.get("PostProcess");
                Map<Object, Object> pp = ppObj instanceof Map ? (Map<Object, Object>) ppObj : map;
                Object dictPath = pp.get("character_dict_path");
                if (dictPath == null) dictPath = map.get("character_dict_path");
                if (dictPath != null) {
                    Path dictFile = Paths.get(dictPath.toString());
                    if (!dictFile.isAbsolute()) dictFile = path.getParent().resolve(dictFile);
                    if (Files.exists(dictFile)) {
                        addDictLines(chars, Files.readAllLines(dictFile, StandardCharsets.UTF_8));
                        return chars;
                    }
                }
                for (String key : new String[]{"character_dict", "characters", "character"}) {
                    Object val = pp.get(key);
                    if (val == null) val = map.get(key);
                    if (val instanceof List) {
                        for (Object o : (List<Object>) val) if (o != null && o.toString().length() > 0) chars.add(o.toString());
                        return chars;
                    }
                    if (val instanceof String) {
                        String s = (String) val;
                        for (int i = 0; i < s.length(); i++) chars.add(String.valueOf(s.charAt(i)));
                        return chars;
                    }
                }
            }
        } catch (Exception ignored) { }
        addDictLines(chars, Arrays.asList(text.split("\\R")));
        return chars;
    }

    private static void addDictLines(List<String> chars, List<String> lines) {
        for (String line : lines) {
            String s = line.trim();
            if (s.length() == 0 || s.startsWith("#")) continue;
            chars.add(s);
        }
    }
}
