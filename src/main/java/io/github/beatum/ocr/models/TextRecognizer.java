package io.github.beatum.ocr.models;

import java.nio.file.Path;
import java.util.List;

import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

import io.github.beatum.ocr.postprocess.CTCDecoder;
import io.github.beatum.ocr.utils.OCRUtils;

public class TextRecognizer extends ONNXRuntimeModel {
    private final List<String> characterList;
    private final int recC = 3, recH = 48, recW = 320;

    public TextRecognizer(Path modelPath, Path charConfig) throws Exception {
        super(modelPath);
        this.characterList = OCRUtils.loadCharacterList(charConfig);
    }

    public CTCDecoder.DecodeResult recognize(Mat cropBgr) throws Exception {
        CTCDecoder.DecodeResult best = recognizeSingle(cropBgr);

        if (best.text.isEmpty() || best.confidence < 0.82) {
            Mat enhanced = preprocessForRecognition(cropBgr);
            try {
                best = pickBetter(best, recognizeSingle(enhanced));
            } finally {
                enhanced.release();
            }
        }

        if (best.text.isEmpty() || best.confidence < 0.75) {
            Mat rotated = new Mat();
            Core.rotate(cropBgr, rotated, Core.ROTATE_180);
            try {
                best = pickBetter(best, recognizeSingle(rotated));
                Mat enhancedRotated = preprocessForRecognition(rotated);
                try {
                    best = pickBetter(best, recognizeSingle(enhancedRotated));
                } finally {
                    enhancedRotated.release();
                }
            } finally {
                rotated.release();
            }
        }
        return best;
    }

    private CTCDecoder.DecodeResult recognizeSingle(Mat cropBgr) throws Exception {
        float[][][][] blob = resizeNormImg(cropBgr);
        Object raw = forwardRaw(blob);
        if (raw == null) {
            throw new RuntimeException("Recognition model returned null output.");
        }
        float[][] probs;
        if (raw instanceof float[][][] arr3d) probs = softmax2D(arr3d[0]);
        else if (raw instanceof float[][] arr2d) probs = softmax2D(arr2d);
        else if (raw instanceof float[][][][] arr) {
            probs = arr[0].length == 1 ? softmax2D(arr[0][0]) : softmax2D(arr[0][0]);
        } else throw new RuntimeException("Unsupported recognition output: " + raw.getClass());
        return CTCDecoder.decode(probs, characterList);
    }

    private CTCDecoder.DecodeResult pickBetter(CTCDecoder.DecodeResult current, CTCDecoder.DecodeResult candidate) {
        if (candidate.confidence > current.confidence) return candidate;
        if (Math.abs(candidate.confidence - current.confidence) < 0.02 && candidate.text.length() > current.text.length()) {
            return candidate;
        }
        return current;
    }

    private Mat preprocessForRecognition(Mat srcBgr) {
        Mat work = new Mat();
        Mat gray = new Mat();
        Mat equalized = new Mat();
        Mat outBgr = new Mat();
        try {
            int minSide = Math.min(srcBgr.rows(), srcBgr.cols());
            if (minSide > 0 && minSide < 24) {
                double scale = 24.0 / minSide;
                Imgproc.resize(srcBgr, work, new Size(srcBgr.cols() * scale, srcBgr.rows() * scale), 0, 0, Imgproc.INTER_CUBIC);
            } else {
                srcBgr.copyTo(work);
            }
            Imgproc.cvtColor(work, gray, Imgproc.COLOR_BGR2GRAY);
            Imgproc.equalizeHist(gray, equalized);
            Imgproc.cvtColor(equalized, outBgr, Imgproc.COLOR_GRAY2BGR);
            return outBgr;
        } finally {
            work.release();
            gray.release();
            equalized.release();
        }
    }

    private float[][][][] resizeNormImg(Mat imgBgr) {
        Mat rgb = new Mat();
        Mat resized = new Mat();
        try {
            Imgproc.cvtColor(imgBgr, rgb, Imgproc.COLOR_BGR2RGB);
            int ih = rgb.rows(), iw = rgb.cols();
            double ratio = iw / (double) Math.max(1, ih);
            int resizedW = Math.min(recW, Math.max(1, (int) Math.ceil(recH * ratio)));
            int interpolation = resizedW > iw ? Imgproc.INTER_CUBIC : Imgproc.INTER_AREA;
            Imgproc.resize(rgb, resized, new Size(resizedW, recH), 0, 0, interpolation);
            float[][][][] out = new float[1][recC][recH][recW];
            byte[] data = new byte[recH * resizedW * 3];
            resized.get(0, 0, data);
            int idx = 0;
            for (int y = 0; y < recH; y++) {
                for (int x = 0; x < resizedW; x++) {
                    int r = data[idx++] & 0xff;
                    int g = data[idx++] & 0xff;
                    int b = data[idx++] & 0xff;
                    out[0][0][y][x] = (float) ((r / 255.0 - 0.5) / 0.5);
                    out[0][1][y][x] = (float) ((g / 255.0 - 0.5) / 0.5);
                    out[0][2][y][x] = (float) ((b / 255.0 - 0.5) / 0.5);
                }
            }
            return out;
        } finally {
            rgb.release();
            resized.release();
        }
    }

    private float[][] softmax2D(float[][] logits) {
        float[][] out = new float[logits.length][];
        for (int i = 0; i < logits.length; i++) out[i] = OCRUtils.softmax(logits[i]);
        return out;
    }
}
