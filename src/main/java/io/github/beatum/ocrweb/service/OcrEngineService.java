package io.github.beatum.ocrweb.service;

import io.github.beatum.ocr.OCRPipeline;
import io.github.beatum.ocrweb.config.OcrProperties;
import io.github.beatum.ocrweb.dto.OcrLineResponse;
import io.github.beatum.ocrweb.dto.OcrResponse;
import jakarta.annotation.PostConstruct;
import org.opencv.core.Mat;
import org.opencv.core.MatOfByte;
import org.opencv.imgcodecs.Imgcodecs;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OcrEngineService {
    private final OcrProperties properties;
    private OCRPipeline pipeline;

    public OcrEngineService(OcrProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() throws Exception {
        // If you use org.openpnp:opencv, uncomment this line if native loading is needed:
        nu.pattern.OpenCV.loadLocally();
        this.pipeline = new OCRPipeline(
                properties.getModelsDir(),
                properties.isDetectorUseGpu(),
                properties.getDetectorGpuDeviceId()
        );
    }

    /**
     * Synchronized by default because ONNX/OpenCV model sessions are commonly shared native resources.
     * If you need higher throughput, create a bounded pool of OCRPipeline instances instead.
     */
    public synchronized OcrResponse recognize(
            MultipartFile file,
            Double detThresh,
            Double boxThresh,
            Double unclipRatio,
            Double recScoreThresh,
            Integer maxSideLen,
            boolean saveFiles
    ) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded image file is empty.");
        }

        byte[] bytes = file.getBytes();
        Mat image = Imgcodecs.imdecode(new MatOfByte(bytes), Imgcodecs.IMREAD_COLOR);
        if (image.empty()) {
            throw new IllegalArgumentException("Cannot decode uploaded image. Please upload a valid JPG/PNG/BMP image.");
        }

        String sourceName = safeSourceName(file.getOriginalFilename());
        double finalDetThresh = detThresh != null ? detThresh : properties.getDefaultDetThresh();
        double finalBoxThresh = boxThresh != null ? boxThresh : properties.getDefaultBoxThresh();
        double finalUnclipRatio = unclipRatio != null ? unclipRatio : properties.getDefaultUnclipRatio();
        double finalRecScoreThresh = recScoreThresh != null ? recScoreThresh : properties.getDefaultRecScoreThresh();
        int finalMaxSideLen = maxSideLen != null ? Math.max(160, maxSideLen) : properties.getDefaultMaxSideLen();

        try {
            List<OCRPipeline.OCRLine> lines;
            if (saveFiles) {
                Path outDir = properties.getOutputDir();
                lines = pipeline.run(image, sourceName, outDir, finalDetThresh, finalBoxThresh, finalUnclipRatio, finalRecScoreThresh);
            } else {
                lines = pipeline.runLive(image, sourceName, finalDetThresh, finalBoxThresh, finalUnclipRatio, finalRecScoreThresh, finalMaxSideLen);
            }

            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("source", sourceName);
            meta.put("sourceType", "multipart_upload");
            meta.put("width", image.cols());
            meta.put("height", image.rows());
            meta.put("detThresh", finalDetThresh);
            meta.put("boxThresh", finalBoxThresh);
            meta.put("unclipRatio", finalUnclipRatio);
            meta.put("recScoreThresh", finalRecScoreThresh);
            meta.put("maxSideLen", finalMaxSideLen);
            meta.put("saveFiles", saveFiles);
            meta.put("processedAt", OffsetDateTime.now().toString());

            List<OcrLineResponse> result = lines.stream()
                    .map(line -> new OcrLineResponse(
                            line.index,
                            line.text,
                            line.recognitionScore,
                            line.detectionScore,
                            line.box
                    ))
                    .toList();

            return new OcrResponse(meta, result);
        } finally {
            image.release();
        }
    }

    private static String safeSourceName(String original) {
        if (original == null || original.isBlank()) return "upload";
        return original.replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}
