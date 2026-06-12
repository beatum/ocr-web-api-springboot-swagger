package io.github.beatum.ocr.models;

import ai.onnxruntime.*;
import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import java.nio.file.*;
import java.util.*;

public class ONNXRuntimeModel implements AutoCloseable {
    protected final OrtEnvironment env;
    protected final OrtSession session;
    protected final String inputName;

    public ONNXRuntimeModel(Path modelPath) throws Exception {
        this(modelPath, null);
    }

    public ONNXRuntimeModel(Path modelPath, OrtSession.SessionOptions options) throws Exception {
        if (!Files.exists(modelPath)) throw new RuntimeException("Model not found: " + modelPath);
        this.env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions sessionOptions = options != null ? options : new OrtSession.SessionOptions();
        this.session = env.createSession(modelPath.toString(), sessionOptions);
        this.inputName = session.getInputNames().iterator().next();
    }

    protected Object forwardRaw(float[][][][] input) throws Exception {
        long n = input.length, c = input[0].length, h = input[0][0].length, w = input[0][0][0].length;
        OnnxTensor tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(flatten4D(input)), new long[]{n, c, h, w});
        Map<String, OnnxTensor> inputs = new HashMap<String, OnnxTensor>();
        inputs.put(inputName, tensor);
        OrtSession.Result result = session.run(inputs);
        Object value = result.get(0).getValue();
        tensor.close();
        result.close();
        return value;
    }

    protected float[][][][] forward4D(float[][][][] input) throws Exception {
        Object value = forwardRaw(input);
        if (value instanceof float[][][][]) return (float[][][][]) value;
        if (value instanceof float[][][]) return new float[][][][]{(float[][][]) value};
        throw new RuntimeException("Unsupported ONNX output type: " + value.getClass());
    }

    private static float[] flatten4D(float[][][][] arr) {
        int n = arr.length, c = arr[0].length, h = arr[0][0].length, w = arr[0][0][0].length;
        float[] flat = new float[n * c * h * w];
        int idx = 0;
        for (int i = 0; i < n; i++) for (int j = 0; j < c; j++) for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) flat[idx++] = arr[i][j][y][x];
        return flat;
    }

    protected static OrtSession.SessionOptions buildSessionOptions(boolean useCuda, int deviceId) throws OrtException {
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        if (useCuda) {
            boolean enabled = tryEnableCuda(options, deviceId);
            if (!enabled) {
                System.err.println("CUDA not available, falling back to CPU.");
            }
        }
        return options;
    }

    private static boolean tryEnableCuda(OrtSession.SessionOptions options, int deviceId) {
        try {
            Method addCudaWithDevice = options.getClass().getMethod("addCUDA", int.class);
            addCudaWithDevice.invoke(options, Math.max(0, deviceId));
            return true;
        } catch (Exception ignored) {
        }
        try {
            Method addCuda = options.getClass().getMethod("addCUDA");
            addCuda.invoke(options);
            return true;
        } catch (Exception ignored) {
        }
        return false;
    }

    @Override
    public void close() throws Exception { session.close(); }
}
