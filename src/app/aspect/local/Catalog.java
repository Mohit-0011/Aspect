package app.aspect.local;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;
import android.util.LruCache;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class Catalog {
    public static final class ScanResult {
        public final List<Clip> clips;
        public final int skipped;

        public ScanResult(List<Clip> clips, int skipped) {
            this.clips = clips;
            this.skipped = skipped;
        }
    }

    private static final class DocEntry {
        final Uri uri;
        final String folderName;

        DocEntry(Uri uri, String folderName) {
            this.uri = uri;
            this.folderName = folderName;
        }
    }

    private static final String TAG = "AspectCatalog";
    private static final int MAX_DEPTH = 4;
    private static final LruCache<String, Bitmap> THUMB_CACHE = new LruCache<>(16 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : value.getByteCount();
        }
    };

    private Catalog() {}

    public static List<Clip> loadSamples(Context ctx) {
        List<File> files = SampleAssets.ensureExtracted(ctx);
        List<Clip> clips = new ArrayList<>();
        for (File f : files) {
            MediaExtractor ex = new MediaExtractor();
            try {
                ex.setDataSource(f.getAbsolutePath());
                String folder = f.getName().contains("16x9") ? "Horizontal" : "Samples";
                Clip c = probeExtractor(ex, "sample:" + f.getName(), "file://" + f.getAbsolutePath(),
                        f.getName(), folder, f.length(), true);
                if (c != null) clips.add(c);
            } catch (Throwable t) {
                Log.w(TAG, "Sample probe failed: " + f.getName() + " | " + t.getMessage());
            } finally {
                try { ex.release(); } catch (Throwable ignored) {}
            }
        }
        return clips;
    }

    public static ScanResult scanSources(Context ctx, List<String> sourceUris, boolean includeSamples) {
        return scanSources(ctx, sourceUris, includeSamples, false);
    }

    public static ScanResult scanSources(Context ctx, List<String> sourceUris,
                                         boolean includeSamples, boolean includeMediaStore) {
        List<Clip> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int skipped = 0;

        if (includeSamples) {
            for (Clip c : loadSamples(ctx)) {
                if (seen.add(c.key)) out.add(c);
            }
        }

        if (includeMediaStore) {
            skipped += scanMediaStore(ctx, seen, out);
        }

        ContentResolver resolver = ctx.getContentResolver();
        for (String raw : sourceUris) {
            try {
                Uri uri = Uri.parse(raw);
                if (DocumentsContract.isTreeUri(uri)) {
                    String treeDocId = DocumentsContract.getTreeDocumentId(uri);
                    String rootFolder = prettyFolderName(treeDocId);
                    List<DocEntry> docs = new ArrayList<>();
                    collectTreeVideos(resolver, uri, treeDocId, rootFolder, 0, docs);
                    for (DocEntry entry : docs) {
                        String key = entry.uri.toString();
                        if (!seen.add(key)) continue;
                        Clip c = probeSafUri(ctx, entry.uri, entry.folderName);
                        if (c != null) out.add(c);
                        else skipped++;
                    }
                } else {
                    String key = uri.toString();
                    if (!seen.add(key)) continue;
                    Clip c = probeSafUri(ctx, uri, "Selected");
                    if (c != null) out.add(c);
                    else skipped++;
                }
            } catch (Throwable t) {
                Log.w(TAG, "Source scan failed: " + raw + " | " + t.getMessage());
                skipped++;
            }
        }
        return new ScanResult(out, skipped);
    }

    public static Clip probeExternalUri(Context ctx, Uri uri) {
        if (uri == null) return null;
        return probeSafUri(ctx, uri, "External");
    }

    private static int scanMediaStore(Context ctx, Set<String> seen, List<Clip> out) {
        int skipped = 0;
        String[] proj = {
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.MIME_TYPE
        };
        try (Cursor cur = ctx.getContentResolver().query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, null, null,
                MediaStore.Video.Media.DATE_ADDED + " DESC")) {
            if (cur == null) return 0;
            int idIdx = cur.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
            int nameIdx = cur.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME);
            int bucketIdx = cur.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME);
            int durIdx = cur.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION);
            int wIdx = cur.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH);
            int hIdx = cur.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT);
            int szIdx = cur.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE);
            int mimeIdx = cur.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE);
            int added = 0;
            while (cur.moveToNext() && added < 200) {
                long id = cur.getLong(idIdx);
                Uri uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id);
                String key = uri.toString();
                if (!seen.add(key)) continue;
                int w = cur.getInt(wIdx);
                int h = cur.getInt(hIdx);
                long sz = cur.getLong(szIdx);
                if (sz <= 0L) { skipped++; continue; }
                String name = cur.getString(nameIdx);
                String bucket = cur.getString(bucketIdx);
                if (w > 0 && h > 0) {
                    out.add(new Clip(key, key, name == null ? "Video" : name,
                            (bucket == null || bucket.isEmpty()) ? "Device" : bucket,
                            sz, cur.getLong(durIdx), w, h, 30f, 0,
                            cur.getString(mimeIdx) == null ? "video/avc" : cur.getString(mimeIdx), false));
                    added++;
                } else {
                    Clip c = probeSafUri(ctx, uri, bucket == null ? "Device" : bucket);
                    if (c != null) { out.add(c); added++; }
                    else skipped++;
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "MediaStore scan skipped: " + t.getMessage());
        }
        return skipped;
    }

    private static void collectTreeVideos(ContentResolver resolver, Uri treeUri,
                                          String parentDocId, String folderLabel,
                                          int depth, List<DocEntry> out) {
        if (depth > MAX_DEPTH) return;
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId);
        String[] cols = new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
        };
        try (Cursor c = resolver.query(childrenUri, cols, null, null, null)) {
            if (c == null) return;
            while (c.moveToNext()) {
                String docId = c.getString(0);
                String mime = c.getString(1);
                String displayName = c.isNull(2) ? prettyFolderName(docId) : c.getString(2);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    collectTreeVideos(resolver, treeUri, docId, displayName, depth + 1, out);
                } else if (mime != null && mime.startsWith("video/")) {
                    out.add(new DocEntry(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId), folderLabel));
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Child query failed: " + t.getMessage());
        }
    }

    private static Clip probeSafUri(Context ctx, Uri uri, String folderName) {
        String title = "video.mp4";
        long size = 0L;
        try (Cursor c = ctx.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                if (!c.isNull(0)) title = c.getString(0);
                if (!c.isNull(1)) size = c.getLong(1);
            }
        } catch (Throwable ignored) {}

        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(ctx, uri, null);
            return probeExtractor(ex, uri.toString(), uri.toString(), title, folderName, size, false);
        } catch (Throwable t) {
            Log.w(TAG, "probeSafUri failed: " + uri + " | " + t.getMessage());
            return null;
        } finally {
            try { ex.release(); } catch (Throwable ignored) {}
        }
    }

    private static Clip probeExtractor(MediaExtractor ex, String key, String uriStr,
                                       String title, String folderName, long size, boolean isSample) {
        int width = 0, height = 0, rotation = 0;
        long durMs = 0L;
        float fps = 0f;
        String mime = "video/avc";
        boolean hasAudio = false;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat fmt = ex.getTrackFormat(i);
            String m = fmt.getString(MediaFormat.KEY_MIME);
            if (m != null && m.startsWith("audio/")) {
                hasAudio = true;
            } else if (m != null && m.startsWith("video/") && width == 0) {
                mime = m;
                width = fmt.containsKey(MediaFormat.KEY_WIDTH) ? fmt.getInteger(MediaFormat.KEY_WIDTH) : 0;
                height = fmt.containsKey(MediaFormat.KEY_HEIGHT) ? fmt.getInteger(MediaFormat.KEY_HEIGHT) : 0;
                rotation = fmt.containsKey(MediaFormat.KEY_ROTATION) ? fmt.getInteger(MediaFormat.KEY_ROTATION) : 0;
                if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    durMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L;
                }
                fps = readFps(ex, i, fmt);
            }
        }
        if (width <= 0 || height <= 0) return null;
        return new Clip(key, uriStr, title, folderName, size, durMs, width, height, fps, rotation, mime, isSample, hasAudio);
    }

    private static float readFps(MediaExtractor ex, int trackIdx, MediaFormat fmt) {
        if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
            try {
                int v = fmt.getInteger(MediaFormat.KEY_FRAME_RATE);
                if (v > 0) return v;
            } catch (ClassCastException e) {
                float f = fmt.getFloat(MediaFormat.KEY_FRAME_RATE);
                if (f > 0f) return f;
            }
        }
        try {
            ex.selectTrack(trackIdx);
            long first = -1L, last = -1L;
            int n = 0;
            while (n < 12) {
                long t = ex.getSampleTime();
                if (t < 0) break;
                if (first < 0) first = t;
                last = t;
                n++;
                if (!ex.advance()) break;
            }
            if (n >= 3 && last > first) {
                return (float) ((n - 1) * 1_000_000.0 / (last - first));
            }
        } catch (Throwable ignored) {}
        return 30f;
    }

    private static String prettyFolderName(String docId) {
        if (docId == null) return "Folder";
        int colon = docId.indexOf(':');
        String tail = colon >= 0 ? docId.substring(colon + 1) : docId;
        int slash = tail.lastIndexOf('/');
        String name = slash >= 0 ? tail.substring(slash + 1) : tail;
        return name.isEmpty() ? "Device" : name;
    }

    public static Bitmap getCachedThumbnail(String key, int maxPx) {
        return key == null ? null : THUMB_CACHE.get(key + "@" + maxPx);
    }

    public static Bitmap loadThumbnail(Context ctx, Clip clip, int maxPx) {
        if (clip == null) return null;
        String cacheKey = clip.key + "@" + maxPx;
        Bitmap cached = THUMB_CACHE.get(cacheKey);
        if (cached != null && !cached.isRecycled()) return cached;

        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            if (clip.uriString.startsWith("content://")) {
                mmr.setDataSource(ctx, Uri.parse(clip.uriString));
            } else {
                mmr.setDataSource(clip.uriString.replace("file://", ""));
            }
            Bitmap bmp = Build.VERSION.SDK_INT >= 27
                    ? mmr.getScaledFrameAtTime(300_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxPx, maxPx * 2)
                    : mmr.getFrameAtTime(300_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (bmp == null) bmp = mmr.getFrameAtTime(0L);
            if (bmp != null) THUMB_CACHE.put(cacheKey, bmp);
            return bmp;
        } catch (Throwable t) {
            return null;
        } finally {
            try { mmr.release(); } catch (Throwable ignored) {}
        }
    }
}
