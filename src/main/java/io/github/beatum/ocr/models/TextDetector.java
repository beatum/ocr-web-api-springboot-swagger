package io.github.beatum.ocr.models;

import io.github.beatum.ocr.postprocess.DBPostProcess;
import io.github.beatum.ocr.utils.OCRUtils;
import org.opencv.core.Mat;
import java.nio.file.Path;

public class TextDetector extends ONNXRuntimeModel {
    private final int maxSideLen;

    public TextDetector(Path modelPath) throws Exception { this(modelPath, 960); }
    public TextDetector(Path modelPath, int maxSideLen) throws Exception { super(modelPath); this.maxSideLen = maxSideLen; }
    public TextDetector(Path modelPath, int maxSideLen, boolean useGpu, int gpuDeviceId) throws Exception {
        super(modelPath, buildSessionOptions(useGpu, gpuDeviceId));
        this.maxSideLen = maxSideLen;
    }

    public DBPostProcess.DetectResult detect(Mat imageBgr, double detThresh, double boxThresh, double unclipRatio) throws Exception {
        return detect(imageBgr, detThresh, boxThresh, unclipRatio, 0);
    }

    public DBPostProcess.DetectResult detect(Mat imageBgr, double detThresh, double boxThresh, double unclipRatio,
                                            int maxSideLenOverride) throws Exception {
        int srcH = imageBgr.rows();
        int srcW = imageBgr.cols();
        int effectiveMaxSideLen = maxSideLenOverride > 0 ? maxSideLenOverride : maxSideLen;
        Mat resized = OCRUtils.resizeKeepRatio(imageBgr, effectiveMaxSideLen, 32);
        try {
            float[][][][] blob = OCRUtils.normalizeCHW(resized);
            float[][][][] output = forward4D(blob);
            float[][] pred = output[0][0];
            return DBPostProcess.boxesFromBitmap(pred, detThresh, srcW, srcH, boxThresh, unclipRatio, 3);
        } finally {
            resized.release();
        }
    }

    public int getMaxSideLen() {
        return maxSideLen;
    }
}
