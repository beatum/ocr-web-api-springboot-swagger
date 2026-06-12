package io.github.beatum.ocr.postprocess;

import java.util.*;

public class CTCDecoder {
    public static class DecodeResult {
        public final String text;
        public final double confidence;
        public DecodeResult(String text, double confidence) { this.text = text; this.confidence = confidence; }
    }

    public static DecodeResult decode(float[][] probs, List<String> characterList) {
        StringBuilder text = new StringBuilder();
        List<Double> confs = new ArrayList<Double>();
        int last = -1;
        for (int t = 0; t < probs.length; t++) {
            int idx = argmax(probs[t]);
            float p = probs[t][idx];
            if (idx != 0 && idx != last && idx < characterList.size()) {
                text.append(characterList.get(idx));
                confs.add((double) p);
            }
            last = idx;
        }
        double conf = 0.0;
        if (!confs.isEmpty()) { double sum = 0.0; for (Double c : confs) sum += c; conf = sum / confs.size(); }
        return new DecodeResult(text.toString(), conf);
    }

    private static int argmax(float[] arr) {
        int best = 0; float bestVal = arr[0];
        for (int i = 1; i < arr.length; i++) if (arr[i] > bestVal) { bestVal = arr[i]; best = i; }
        return best;
    }
}
