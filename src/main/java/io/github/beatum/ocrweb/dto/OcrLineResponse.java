package io.github.beatum.ocrweb.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One OCR text-line result")
public record OcrLineResponse(
        @Schema(example = "1") int index,
        @Schema(example = "ABC123") String text,
        @Schema(example = "0.9621") double recognitionScore,
        @Schema(example = "0.8814") double detectionScore,
        @Schema(description = "Four-point quadrilateral box. Each item is [x, y].") double[][] box
) {}
