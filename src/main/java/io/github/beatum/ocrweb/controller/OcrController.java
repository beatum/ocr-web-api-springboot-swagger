package io.github.beatum.ocrweb.controller;

import io.github.beatum.ocrweb.dto.OcrResponse;
import io.github.beatum.ocrweb.service.OcrEngineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/ocr")
@Tag(name = "OCR", description = "Image OCR APIs")
public class OcrController {
    private final OcrEngineService service;

    public OcrController(OcrEngineService service) {
        this.service = service;
    }

    @GetMapping("/health")
    @Operation(summary = "Simple OCR service health check")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "service", "ocr-web-api");
    }

    @PostMapping(value = "/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Recognize text from an uploaded image",
            description = "Upload JPG/PNG/BMP image. The API runs detection, crops each detected box, runs recognition, and returns JSON OCR lines.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "OCR completed",
                            content = @Content(schema = @Schema(implementation = OcrResponse.class))),
                    @ApiResponse(responseCode = "400", description = "Invalid image or parameters"),
                    @ApiResponse(responseCode = "500", description = "OCR runtime error")
            }
    )
    public OcrResponse recognizeImage(
            @Parameter(description = "Image file", required = true)
            @RequestParam("file") MultipartFile file,

            @Parameter(description = "Pixel-level detection threshold. Default from application.yml.", example = "0.3")
            @RequestParam(required = false) Double detThresh,

            @Parameter(description = "Box-level detection confidence threshold. Default from application.yml.", example = "0.6")
            @RequestParam(required = false) Double boxThresh,

            @Parameter(description = "Detected box expansion ratio. Default from application.yml.", example = "1.6")
            @RequestParam(required = false) Double unclipRatio,

            @Parameter(description = "Minimum recognition confidence. Default from application.yml.", example = "0.0")
            @RequestParam(required = false) Double recScoreThresh,

            @Parameter(description = "Max detection side length. Smaller is faster but may reduce accuracy.", example = "960")
            @RequestParam(required = false) Integer maxSideLen,

            @Parameter(description = "Whether to save annotated JPG/TXT/JSON files to ocr.output-dir.", example = "false")
            @RequestParam(defaultValue = "false") boolean saveFiles
    ) throws Exception {
        return service.recognize(file, detThresh, boxThresh, unclipRatio, recScoreThresh, maxSideLen, saveFiles);
    }
}
