package io.github.beatum.ocrweb.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

@Schema(description = "OCR response wrapper")
public record OcrResponse(
        Map<String, Object> meta,
        List<OcrLineResponse> results
) {}
