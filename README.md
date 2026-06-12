# OCR Web API - Spring Boot + Swagger

This project is a REST API wrapper around your existing `io.github.beatum.ocr.OCRPipeline`.

## 1. Copy your existing OCR source files

Copy your existing packages into this project:

```text
src/main/java/io/github/beatum/ocr/
src/main/java/io/github/beatum/ocr/models/
src/main/java/io/github/beatum/ocr/postprocess/
src/main/java/io/github/beatum/ocr/utils/
```

Required classes include:

```text
OCRPipeline.java
ONNXRuntimeModel.java
TextDetector.java
TextRecognizer.java
DBPostProcess.java
CTCDecoder.java
OCRUtils.java
```

## 2. Prepare model files

Put these files under `./models` by default:

```text
models/PP-OCRv5_server_det_infer.onnx
models/PP-OCRv5_server_rec_infer.onnx
models/PP-OCRv5_server_rec_infer.yml
```

Or change `ocr.models-dir` in `src/main/resources/application.yml`.

## 3. Run

```bash
mvn clean spring-boot:run
```

## 4. Swagger UI

Open:

```text
http://localhost:8080/swagger-ui.html
```

OpenAPI JSON:

```text
http://localhost:8080/v3/api-docs
```

## 5. Test with curl

```bash
curl -X POST "http://localhost:8080/api/ocr/image" \
  -F "file=@sample.jpg" \
  -F "detThresh=0.3" \
  -F "boxThresh=0.6" \
  -F "unclipRatio=1.6" \
  -F "recScoreThresh=0.0" \
  -F "maxSideLen=960" \
  -F "saveFiles=false"
```

## 6. Notes

- `saveFiles=false` is recommended for API/live usage.
- `saveFiles=true` writes annotated image, TXT, and JSON files under `ocr.output-dir`.
- For higher throughput, replace the synchronized service method with a bounded pool of `OCRPipeline` instances.
- If OpenCV native loading fails, uncomment `nu.pattern.OpenCV.loadLocally();` in `OcrEngineService`.

## 7. Run with Docker Compose or Podman Compose

This project includes:

```text
Dockerfile
compose.yaml
.dockerignore
.env.example
```

### Prepare folders

```bash
mkdir -p models ocr-output
```

Put your OCR model files in `./models`:

```text
models/PP-OCRv5_server_det_infer.onnx
models/PP-OCRv5_server_rec_infer.onnx
models/PP-OCRv5_server_rec_infer.yml
```

### Build and run with Docker

```bash
docker compose -f compose.yaml up --build -d
```

Check logs:

```bash
docker compose -f compose.yaml logs -f ocr-api
```

Stop:

```bash
docker compose -f compose.yaml down
```

### Build and run with Podman

On Fedora, either `podman compose` or `podman-compose` can be used depending on what is installed.

```bash
podman compose -f compose.yaml up --build -d
```

If your system uses the standalone provider:

```bash
podman-compose -f compose.yaml up --build -d
```

Check logs:

```bash
podman compose -f compose.yaml logs -f ocr-api
```

Stop:

```bash
podman compose -f compose.yaml down
```

### Test the containerized API

```bash
curl http://localhost:8080/api/ocr/health
```

Swagger UI:

```text
http://localhost:8080/swagger-ui.html
```

OCR upload test:

```bash
curl -X POST "http://localhost:8080/api/ocr/image" \
  -F "file=@sample.jpg" \
  -F "detThresh=0.3" \
  -F "boxThresh=0.6" \
  -F "unclipRatio=1.6" \
  -F "recScoreThresh=0.0" \
  -F "maxSideLen=960" \
  -F "saveFiles=false"
```

### Fedora / SELinux note

The bind mounts in `compose.yaml` use `:Z`:

```yaml
- ./models:/app/models:ro,Z
- ./ocr-output:/app/ocr-output:Z
```

This is intentional for Fedora/SELinux and works well with rootless Podman. If your Docker environment does not support SELinux relabel options, remove `,Z` from those two mount lines.

### Important build note

The Docker build compiles the Spring Boot project inside the container. Before running `docker compose up --build` or `podman compose up --build`, make sure your existing OCR Java classes have been copied into `src/main/java/io/github/beatum/ocr/...`; otherwise Maven will fail because `OcrEngineService` imports `io.github.beatum.ocr.OCRPipeline`.
