package app.aspect.local;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class SampleAssets {
    private static final String TAG = "AspectSamples";
    private static final String DIR_NAME = "samples";
    private static final String[] ORDER = new String[]{
            "sample_4k60_h264.mp4",
            "sample_4k60_hevc.mp4",
            "sample_1080p60_h264.mp4",
            "sample_720p30_h264.mp4",
            "sample_16x9_4k60_h264.mp4",
            "sample_16x9_1080p60_h264.mp4",
            "sample_16x9_720p30_h264.mp4"
    };

    private SampleAssets() {}

    public static File getSampleDir(Context ctx) {
        File dir = new File(ctx.getFilesDir(), DIR_NAME);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static List<File> ensureExtracted(Context ctx) {
        File dir = getSampleDir(ctx);
        AssetManager assets = ctx.getAssets();
        List<File> out = new ArrayList<>();
        List<String> names = new ArrayList<>();
        try {
            String[] listed = assets.list(DIR_NAME);
            if (listed != null) {
                for (String s : ORDER) {
                    for (String found : listed) {
                        if (s.equals(found)) {
                            names.add(s);
                            break;
                        }
                    }
                }
                for (String found : listed) {
                    if (found.endsWith(".mp4") && !names.contains(found)) {
                        names.add(found);
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed listing assets: " + t.getMessage());
            names.addAll(Arrays.asList(ORDER));
        }

        if (names.isEmpty()) {
            names.addAll(Arrays.asList(ORDER));
        }

        byte[] buf = new byte[65536];
        for (String name : names) {
            File target = new File(dir, name);
            try (InputStream in = assets.open(DIR_NAME + "/" + name)) {
                // Re-copy only if missing or empty
                if (!target.exists() || target.length() == 0L) {
                    try (FileOutputStream fos = new FileOutputStream(target)) {
                        int n;
                        while ((n = in.read(buf)) >= 0) {
                            fos.write(buf, 0, n);
                        }
                    }
                }
                if (target.exists() && target.length() > 0L) {
                    out.add(target);
                }
            } catch (Throwable t) {
                Log.w(TAG, "Failed extracting " + name + ": " + t.getMessage());
            }
        }
        Log.i(TAG, "Extracted " + out.size() + " sample clip(s)");
        return out;
    }
}
