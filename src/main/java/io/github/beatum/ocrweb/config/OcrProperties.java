package io.github.beatum.ocrweb.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;

@Validated
@ConfigurationProperties(prefix = "ocr")
public class OcrProperties {
    @NotNull
    private Path modelsDir;
    @NotNull
    private Path outputDir;
    private boolean detectorUseGpu = false;
    @Min(0)
    private int detectorGpuDeviceId = 0;
    @DecimalMin("0.0")
    private double defaultDetThresh = 0.3;
    @DecimalMin("0.0")
    private double defaultBoxThresh = 0.6;
    @DecimalMin("0.1")
    private double defaultUnclipRatio = 1.6;
    @DecimalMin("0.0")
    private double defaultRecScoreThresh = 0.0;
    @Min(160)
    private int defaultMaxSideLen = 960;

    public Path getModelsDir() { return modelsDir; }
    public void setModelsDir(Path modelsDir) { this.modelsDir = modelsDir; }
    public Path getOutputDir() { return outputDir; }
    public void setOutputDir(Path outputDir) { this.outputDir = outputDir; }
    public boolean isDetectorUseGpu() { return detectorUseGpu; }
    public void setDetectorUseGpu(boolean detectorUseGpu) { this.detectorUseGpu = detectorUseGpu; }
    public int getDetectorGpuDeviceId() { return detectorGpuDeviceId; }
    public void setDetectorGpuDeviceId(int detectorGpuDeviceId) { this.detectorGpuDeviceId = detectorGpuDeviceId; }
    public double getDefaultDetThresh() { return defaultDetThresh; }
    public void setDefaultDetThresh(double defaultDetThresh) { this.defaultDetThresh = defaultDetThresh; }
    public double getDefaultBoxThresh() { return defaultBoxThresh; }
    public void setDefaultBoxThresh(double defaultBoxThresh) { this.defaultBoxThresh = defaultBoxThresh; }
    public double getDefaultUnclipRatio() { return defaultUnclipRatio; }
    public void setDefaultUnclipRatio(double defaultUnclipRatio) { this.defaultUnclipRatio = defaultUnclipRatio; }
    public double getDefaultRecScoreThresh() { return defaultRecScoreThresh; }
    public void setDefaultRecScoreThresh(double defaultRecScoreThresh) { this.defaultRecScoreThresh = defaultRecScoreThresh; }
    public int getDefaultMaxSideLen() { return defaultMaxSideLen; }
    public void setDefaultMaxSideLen(int defaultMaxSideLen) { this.defaultMaxSideLen = defaultMaxSideLen; }
}
