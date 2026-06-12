package io.github.beatum.ocr.postprocess;

import io.github.beatum.ocr.utils.OCRUtils;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import java.util.*;

public class DBPostProcess {
    public static class DetectResult {
        public final List<Point[]> boxes;
        public final List<Double> scores;
        public DetectResult(List<Point[]> boxes, List<Double> scores) { this.boxes = boxes; this.scores = scores; }
    }

    public static DetectResult boxesFromBitmap(float[][] pred, double detThresh, int destWidth, int destHeight,
                                               double boxThresh, double unclipRatio, int minSize) {
        int height = pred.length, width = pred[0].length;
        Mat bitmap = new Mat(height, width, CvType.CV_8UC1);
        try {
            byte[] bitmapData = new byte[height * width];
            int k = 0;
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) bitmapData[k++] = (byte) (pred[y][x] > detThresh ? 255 : 0);
            bitmap.put(0, 0, bitmapData);

            List<MatOfPoint> contours = new ArrayList<MatOfPoint>();
            Imgproc.findContours(bitmap, contours, new Mat(), Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE);
            List<Point[]> boxes = new ArrayList<Point[]>();
            List<Double> scores = new ArrayList<Double>();

            for (MatOfPoint contour : contours) {
                if (contour.rows() < 4) continue;
                RotatedRect rect = Imgproc.minAreaRect(new MatOfPoint2f(contour.toArray()));
                double side = Math.min(rect.size.width, rect.size.height);
                if (side < minSize) continue;
                Point[] points = new Point[4];
                rect.points(points);
                points = OCRUtils.orderPointsClockwise(points);
                double score = polygonScoreFast(pred, points);
                if (score < boxThresh) continue;
                points = expandBox(points, unclipRatio);
                RotatedRect rect2 = Imgproc.minAreaRect(new MatOfPoint2f(points));
                Point[] finalPoints = new Point[4];
                rect2.points(finalPoints);
                finalPoints = OCRUtils.orderPointsClockwise(finalPoints);
                for (Point p : finalPoints) {
                    p.x = Math.max(0, Math.min(destWidth - 1, Math.round(p.x / width * destWidth)));
                    p.y = Math.max(0, Math.min(destHeight - 1, Math.round(p.y / height * destHeight)));
                }
                boxes.add(finalPoints);
                scores.add(score);
            }
            sortReadingOrder(boxes, scores);
            return new DetectResult(boxes, scores);
        } finally {
            bitmap.release();
        }
    }

    private static double polygonScoreFast(float[][] pred, Point[] box) {
        int h = pred.length, w = pred[0].length;
        int xmin = w - 1, xmax = 0, ymin = h - 1, ymax = 0;
        for (Point p : box) {
            xmin = Math.min(xmin, Math.max(0, (int) p.x));
            xmax = Math.max(xmax, Math.min(w - 1, (int) p.x));
            ymin = Math.min(ymin, Math.max(0, (int) p.y));
            ymax = Math.max(ymax, Math.min(h - 1, (int) p.y));
        }
        if (xmax <= xmin || ymax <= ymin) return 0.0;
        Mat mask = Mat.zeros(ymax - ymin + 1, xmax - xmin + 1, CvType.CV_8UC1);
        try {
            Point[] shifted = new Point[box.length];
            for (int i = 0; i < box.length; i++) shifted[i] = new Point(box[i].x - xmin, box[i].y - ymin);
            List<MatOfPoint> pts = new ArrayList<MatOfPoint>();
            pts.add(new MatOfPoint(shifted));
            Imgproc.fillPoly(mask, pts, new Scalar(1));
            byte[] maskData = new byte[(int) mask.total()];
            mask.get(0, 0, maskData);
            double sum = 0.0; int count = 0, idx = 0;
            for (int y = ymin; y <= ymax; y++) for (int x = xmin; x <= xmax; x++) {
                if ((maskData[idx] & 0xff) > 0) { sum += pred[y][x]; count++; }
                idx++;
            }
            return count == 0 ? 0.0 : sum / count;
        } finally {
            mask.release();
        }
    }

    private static Point[] expandBox(Point[] box, double ratio) {
        double cx = 0, cy = 0;
        for (Point p : box) { cx += p.x; cy += p.y; }
        cx /= box.length; cy /= box.length;
        Point[] out = new Point[box.length];
        for (int i = 0; i < box.length; i++) out[i] = new Point(cx + (box[i].x - cx) * ratio, cy + (box[i].y - cy) * ratio);
        return out;
    }

    private static void sortReadingOrder(List<Point[]> boxes, List<Double> scores) {
        List<Integer> order = new ArrayList<Integer>();
        for (int i = 0; i < boxes.size(); i++) order.add(i);
        Collections.sort(order, new Comparator<Integer>() {
            public int compare(Integer a, Integer b) {
                int cy = Double.compare(meanY(boxes.get(a)), meanY(boxes.get(b)));
                return cy != 0 ? cy : Double.compare(meanX(boxes.get(a)), meanX(boxes.get(b)));
            }
        });
        List<Point[]> nb = new ArrayList<Point[]>();
        List<Double> ns = new ArrayList<Double>();
        for (Integer i : order) { nb.add(boxes.get(i)); ns.add(scores.get(i)); }
        boxes.clear(); boxes.addAll(nb); scores.clear(); scores.addAll(ns);
    }

    private static double meanX(Point[] box) { double s = 0; for (Point p : box) s += p.x; return s / box.length; }
    private static double meanY(Point[] box) { double s = 0; for (Point p : box) s += p.y; return s / box.length; }
}
