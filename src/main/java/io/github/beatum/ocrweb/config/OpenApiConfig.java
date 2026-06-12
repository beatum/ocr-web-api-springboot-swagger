package io.github.beatum.ocrweb.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI ocrOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("OCR Web API")
                        .description("Spring Boot REST API for ONNX OCRPipeline: upload image, detect text boxes, recognize text, and return JSON result.")
                        .version("0.1.0")
                        .license(new License().name("Internal/Project License")));
    }
}
