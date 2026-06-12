package io.github.beatum.ocr;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint;
import org.opencv.core.Point;
import org.opencv.core.Scalar;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import io.github.beatum.ocr.models.TextDetector;
import io.github.beatum.ocr.models.TextRecognizer;
import io.github.beatum.ocr.postprocess.CTCDecoder;
import io.github.beatum.ocr.postprocess.DBPostProcess;
import io.github.beatum.ocr.utils.OCRUtils;

public class OCRPipeline {
    private final TextDetector detector;
    private final TextRecognizer recognizer;
    private final Font font;

    public OCRPipeline(Path modelsDir) throws Exception {
        this(modelsDir, false, 0);
    }

    public OCRPipeline(Path modelsDir, boolean detectorUseGpu, int detectorGpuDeviceId) throws Exception {
        this.detector = new TextDetector(
                modelsDir.resolve("PP-OCRv5_server_det_infer.onnx"),
                960,
                detectorUseGpu,
                detectorGpuDeviceId
        );
        this.recognizer = new TextRecognizer(
                modelsDir.resolve("PP-OCRv5_server_rec_infer.onnx"),
                modelsDir.resolve("PP-OCRv5_server_rec_infer.yml")
        );
        this.font = findFont().deriveFont(Font.BOLD, 18f);
    }

    private Font findFont() {
        String[] fontNames = {"SimSun", "Arial Unicode MS"};
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        String[] availableFonts = ge.getAvailableFontFamilyNames();
        for (String fontName : fontNames) {
            for (String availableFont : availableFonts) {
                if (availableFont.equalsIgnoreCase(fontName)) {
                    return new Font(fontName, Font.PLAIN, 12);
                }
            }
        }
        return new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    }

    public List<OCRLine> run(Path imagePath, Path outDir, double detThresh, double boxThresh,
                             double unclipRatio, double recScoreThresh) throws Exception {
        Mat image = Imgcodecs.imread(imagePath.toString());
        if (image.empty()) throw new RuntimeException("Cannot read image: " + imagePath);
        try {
            return run(image, removeExt(imagePath.getFileName().toString()), outDir,
                    detThresh, boxThresh, unclipRatio, recScoreThresh, imagePath.toString(), "image_file", true, 0);
        } finally {
            image.release();
        }
    }

    public List<OCRLine> run(Mat image, String sourceName, Path outDir, double detThresh, double boxThresh,
                             double unclipRatio, double recScoreThresh) throws Exception {
        return run(image, sourceName, outDir, detThresh, boxThresh, unclipRatio, recScoreThresh,
                sourceName, "webcam_snapshot", true, 0);
    }

    public List<OCRLine> runLive(Mat image, String sourceName, double detThresh, double boxThresh,
                                  double unclipRatio, double recScoreThresh) throws Exception {
        return run(image, sourceName, null, detThresh, boxThresh, unclipRatio, recScoreThresh,
                sourceName, "webcam_snapshot", false, 0);
    }

    public List<OCRLine> runLive(Mat image, String sourceName, double detThresh, double boxThresh,
                                  double unclipRatio, double recScoreThresh, int maxSideLenOverride) throws Exception {
        return run(image, sourceName, null, detThresh, boxThresh, unclipRatio, recScoreThresh,
                sourceName, "webcam_snapshot", false, maxSideLenOverride);
    }

    private List<OCRLine> run(Mat image, String sourceName, Path outDir, double detThresh, double boxThresh,
                              double unclipRatio, double recScoreThresh, String source, String sourceType, boolean saveFiles, int maxSideLenOverride) throws Exception {
        if (saveFiles) {
            OCRUtils.ensureDir(outDir);
        }
        if (image == null || image.empty()) throw new RuntimeException("Input image/frame is empty.");

        DBPostProcess.DetectResult det = detector.detect(image, detThresh, boxThresh, unclipRatio, maxSideLenOverride);
        Mat annotated = image.clone();
        List<OCRLine> results = new ArrayList<>();
        int index = 1;

        for (int i = 0; i < det.boxes.size(); i++) {
            Point[] box = det.boxes.get(i);
            double dscore = det.scores.get(i);
            Mat crop = OCRUtils.cropRotateTextLine(image, box);
            CTCDecoder.DecodeResult rec;
            try {
                rec = recognizer.recognize(crop);
            } finally {
                crop.release();
            }
            if (rec.confidence < recScoreThresh) continue;
            OCRLine line = new OCRLine(index, rec.text, rec.confidence, dscore, box);
            results.add(line);
            drawBox(annotated, box, rec.text);
            index++;
        }

        if (saveFiles) {
            String stem = sanitizeFileName(sourceName == null || sourceName.trim().isEmpty() ? "ocr" : sourceName);
            Path annPath = outDir.resolve(stem + "_annotated.jpg");
            Path txtPath = outDir.resolve(stem + "_ocr.txt");
            Path jsonPath = outDir.resolve(stem + "_ocr.json");

            Imgcodecs.imwrite(annPath.toString(), annotated);
            annotated.release();

            List<String> lines = new ArrayList<>();
            for (OCRLine r : results) lines.add(r.text);
            Files.write(txtPath, lines, StandardCharsets.UTF_8);

            Map<String, Object> json = new LinkedHashMap<>();
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("source", source);
            meta.put("source_type", sourceType);
            meta.put("width", image.cols());
            meta.put("height", image.rows());
            json.put("meta", meta);
            json.put("results", results);
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            Files.write(jsonPath, gson.toJson(json).getBytes(StandardCharsets.UTF_8));

            System.out.println("Annotated image: " + annPath);
            System.out.println("JSON: " + jsonPath);
            System.out.println("TXT: " + txtPath);
        } else {
            annotated.release();
        }

        System.out.println("Detected lines: " + results.size());
        return results;
    }

    private void drawBox(Mat img, Point[] box, String label) {
        List<MatOfPoint> pts = new ArrayList<>();
        pts.add(new MatOfPoint(box));
        Imgproc.polylines(img, pts, true, new Scalar(0, 255, 0), 2);

        BufferedImage bImage = toBufferedImage(img);
        Graphics2D g2d = bImage.createGraphics();
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setFont(font);
        FontMetrics fm = g2d.getFontMetrics();

        double minX = Arrays.stream(box).mapToDouble(p -> p.x).min().orElse(0);
        double minY = Arrays.stream(box).mapToDouble(p -> p.y).min().orElse(0);

        int imgW = bImage.getWidth();
        int imgH = bImage.getHeight();
        int paddingX = 6;
        int paddingY = 3;

        int textW = fm.stringWidth(label);
        int textH = fm.getHeight();
        int bgX = Math.max(0, Math.min((int) minX, Math.max(0, imgW - (textW + paddingX * 2))));
        int preferredTopY = (int) minY - textH - paddingY * 2 - 2;
        int bgY = preferredTopY >= 0 ? preferredTopY : Math.min(Math.max(0, (int) minY + 2), Math.max(0, imgH - (textH + paddingY * 2)));

        g2d.setColor(new Color(255, 255, 0));
        g2d.fillRoundRect(bgX, bgY, textW + paddingX * 2, textH + paddingY * 2, 8, 8);

        int textX = bgX + paddingX;
        int baselineY = bgY + paddingY + fm.getAscent();
        g2d.setColor(Color.BLACK);
        g2d.drawString(label, textX, baselineY);
        g2d.dispose();

        byte[] pixels = ((DataBufferByte) bImage.getRaster().getDataBuffer()).getData();
        img.put(0, 0, pixels);
    }

    private BufferedImage toBufferedImage(Mat m) {
        int type = BufferedImage.TYPE_BYTE_GRAY;
        if (m.channels() > 1) {
            type = BufferedImage.TYPE_3BYTE_BGR;
        }
        int bufferSize = m.channels() * m.cols() * m.rows();
        byte[] b = new byte[bufferSize];
        m.get(0, 0, b);
        BufferedImage image = new BufferedImage(m.cols(), m.rows(), type);
        final byte[] targetPixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        System.arraycopy(b, 0, targetPixels, 0, b.length);
        return image;
    }

    private static String removeExt(String name) {
        int idx = name.lastIndexOf('.');
        return idx >= 0 ? name.substring(0, idx) : name;
    }

    private static String sanitizeFileName(String s) {
        return s.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    public static class OCRLine {
        public final int index;
        public final String text;
        public final double recognitionScore;
        public final double detectionScore;
        public final double[][] box;

        public OCRLine(int index, String text, double recognitionScore, double detectionScore, Point[] points) {
            this.index = index;
            this.text = text;
            this.recognitionScore = recognitionScore;
            this.detectionScore = detectionScore;
            this.box = new double[points.length][2];
            for (int i = 0; i < points.length; i++) {
                this.box[i][0] = points[i].x;
                this.box[i][1] = points[i].y;
            }
        }
    }
}
