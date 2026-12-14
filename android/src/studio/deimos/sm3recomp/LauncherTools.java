package studio.deimos.sm3recomp;

import android.content.Context;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Log;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LauncherTools {
    private static final String TAG = "Sm3Launcher";
    public static final int REQ_GAME_FOLDER = 4101;
    public static final String CONFIG_REL = "spiderman3.toml";
    public static final String DRIVER_BASE = "files";

    private LauncherTools() {}

    public static File getExternalRoot(Context ctx) {
        File ext = ctx.getExternalFilesDir(null);
        return ext != null ? ext : ctx.getFilesDir();
    }

    public static File getGameRoot(Context ctx) {
        return new File(getExternalRoot(ctx), "game/base");
    }

    public static File getStateRoot(Context ctx) {
        return new File(getExternalRoot(ctx), "state");
    }

    public static File getLogFile(Context ctx) {
        return new File(getStateRoot(ctx), "logs/spiderman3.log");
    }

    public static File getConfigFile(Context ctx) {
        return new File(getExternalRoot(ctx), CONFIG_REL);
    }

    public static File getDriversRoot(Context ctx) {
        return new File(getExternalRoot(ctx), "state/drivers");
    }

    public static boolean hasTurnipDriver(Context ctx) {
        try {
            String[] items = ctx.getAssets().list("drivers/turnip-gen8-v37");
            return items != null && items.length > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void ensureDriversExtracted(Context ctx) {
        try {
            String[] items = ctx.getAssets().list("drivers");
            if (items == null || items.length == 0) return;
            File outRoot = getDriversRoot(ctx);
            copyAssetDir(ctx.getAssets(), "drivers", outRoot);
        } catch (Throwable t) {
            Log.w(TAG, "ensureDriversExtracted: " + t.getMessage());
        }
    }

    private static void copyAssetDir(AssetManager am, String assetPath, File destDir) throws Exception {
        String[] children = am.list(assetPath);
        if (children == null || children.length == 0) {
            File parent = destDir.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            if (destDir.exists() && destDir.length() > 0) return;
            try (InputStream in = am.open(assetPath); OutputStream out = new FileOutputStream(destDir)) {
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            return;
        }
        if (!destDir.exists()) destDir.mkdirs();
        for (String child : children) {
            copyAssetDir(am, assetPath + "/" + child, new File(destDir, child));
        }
    }

    public static Map<String, String> defaultSettings() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        m.put("android_gpu_driver", "auto");
        m.put("vulkan_fh1_native_executor", "false");
        m.put("fh1_untile_predicated_tiling", "false");
        m.put("sm3_touch_controls", "on");
        m.put("resolution_scale", "1.0");
        m.put("readback_resolve", "fast");
        m.put("native_2x_msaa", "false");
        m.put("async_shader_compilation", "true");
        m.put("vsync", "true");
        m.put("vulkan_present_mode", "fifo");
        m.put("present_letterbox", "true");
        m.put("present_effect", "none");
        m.put("swap_post_effect", "none");
        return m;
    }

    public static void ensureConfigExists(Context ctx) {
        File f = getConfigFile(ctx);
        if (!f.exists()) {
            writeSettings(ctx, defaultSettings());
        }
    }

    public static Map<String, String> readSettings(Context ctx) {
        Map<String, String> out = defaultSettings();
        File f = getConfigFile(ctx);
        if (!f.exists()) return out;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#") || t.startsWith("[")) continue;
                int eq = t.indexOf('=');
                if (eq <= 0) continue;
                String k = t.substring(0, eq).trim();
                String v = t.substring(eq + 1).trim();
                if (v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2) {
                    v = v.substring(1, v.length() - 1);
                }
                out.put(k, v);
            }
        } catch (Throwable t) {
            Log.w(TAG, "readSettings: " + t.getMessage());
        }
        return out;
    }

    public static void writeSettings(Context ctx, Map<String, String> values) {
        File f = getConfigFile(ctx);
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        StringBuilder sb = new StringBuilder();
        sb.append("# Spider-Man 3 Recomp Android config\n");
        for (Map.Entry<String, String> e : values.entrySet()) {
            String k = e.getKey();
            String v = e.getValue();
            if ("true".equals(v) || "false".equals(v) || isNumeric(v)) {
                sb.append(k).append(" = ").append(v).append("\n");
            } else {
                sb.append(k).append(" = \"").append(v).append("\"\n");
            }
        }
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            Log.w(TAG, "writeSettings: " + t.getMessage());
        }
    }

    public static void resetSettings(Context ctx) {
        writeSettings(ctx, defaultSettings());
    }

    private static boolean isNumeric(String s) {
        if (s == null || s.isEmpty()) return false;
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static boolean isGameReady(Context ctx) {
        File root = getGameRoot(ctx);
        File xex = new File(root, "default.xex");
        File toc = new File(root, "amalga.toc");
        return xex.isFile() && xex.length() > 0 && toc.isFile();
    }

    public static String verifyGameFiles(Context ctx) {
        File root = getGameRoot(ctx);
        String[] reqFiles = new String[]{"default.xex", "amalga.toc"};
        String[] reqDirs = new String[]{"packs", "movies", "sound"};
        StringBuilder sb = new StringBuilder();
        boolean ok = true;
        for (String name : reqFiles) {
            File f = new File(root, name);
            if (f.isFile() && f.length() > 0) {
                sb.append("[OK] ").append(name).append(" (").append(f.length() / (1024 * 1024)).append(" MB)\n");
            } else {
                sb.append("[MISSING] ").append(name).append("\n");
                ok = false;
            }
        }
        for (String dir : reqDirs) {
            File d = new File(root, dir);
            String[] list = d.isDirectory() ? d.list() : null;
            if (list != null && list.length > 0) {
                sb.append("[OK] ").append(dir).append("/ (").append(list.length).append(" items)\n");
            } else {
                sb.append("[MISSING] ").append(dir).append("/\n");
                ok = false;
            }
        }
        sb.append(ok ? "\nGame files ready." : "\nPush game files to:\n" + root.getAbsolutePath());
        return sb.toString();
    }

    public static String readLogTail(Context ctx, int maxLines) {
        File log = getLogFile(ctx);
        if (!log.isFile()) return "No log yet.";
        List<String> lines = new ArrayList<String>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(log), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                lines.add(line);
                if (lines.size() > maxLines) lines.remove(0);
            }
        } catch (Throwable t) {
            return "Log read error: " + t.getMessage();
        }
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append("\n");
        return sb.length() == 0 ? "Empty log." : sb.toString();
    }

    public static int importGameTree(Context ctx, Uri treeUri) {
        File destRoot = getGameRoot(ctx);
        if (!destRoot.exists()) destRoot.mkdirs();
        String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
        return copyDocTree(ctx, treeUri, rootDocId, destRoot, true);
    }

    private static int copyDocTree(Context ctx, Uri treeUri, String docId, File destDir, boolean isRoot) {
        int count = 0;
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
        String[] proj = new String[]{
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        };
        try (Cursor c = ctx.getContentResolver().query(childrenUri, proj, null, null, null)) {
            if (c == null) return 0;
            while (c.moveToNext()) {
                String childId = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (name == null) continue;
                if (isRoot && "$SystemUpdate".equalsIgnoreCase(name)) continue;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    File sub = new File(destDir, name);
                    if (!sub.exists()) sub.mkdirs();
                    count += copyDocTree(ctx, treeUri, childId, sub, false);
                } else {
                    Uri fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId);
                    File target = new File(destDir, name);
                    try (InputStream in = ctx.getContentResolver().openInputStream(fileUri);
                         OutputStream out = new FileOutputStream(target)) {
                        if (in == null) continue;
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        count++;
                    } catch (Throwable t) {
                        Log.w(TAG, "Copy failed for " + name + ": " + t.getMessage());
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "copyDocTree: " + t.getMessage());
        }
        return count;
    }

    public static GradientDrawable cardBg(int fill, int stroke, float radiusDp, Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setStroke((int) Math.max(1, d), stroke);
        gd.setCornerRadius(radiusDp * d);
        return gd;
    }

    public static GradientDrawable buttonBg(int fill, float radiusDp, Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(radiusDp * d);
        return gd;
    }
}
