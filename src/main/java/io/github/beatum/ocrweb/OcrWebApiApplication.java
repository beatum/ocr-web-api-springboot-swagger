package io.github.beatum.ocrweb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(scanBasePackages = "io.github.beatum")
@ConfigurationPropertiesScan
public class OcrWebApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(OcrWebApiApplication.class, args);
    }
}
