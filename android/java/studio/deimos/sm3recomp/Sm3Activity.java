package studio.deimos.sm3recomp;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.system.Os;
import android.util.Log;
import android.view.WindowManager;

import org.libsdl.app.SDLActivity;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Sm3Activity extends SDLActivity {
    private static final String TAG = "Sm3Recomp";
    private File driversDir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        File external = getExternalFilesDir(null);
        File base = external != null ? external : getFilesDir();
        setDefaultEnvironment("HOME", getFilesDir().getAbsolutePath());
        setDefaultEnvironment("PINYON_SHIFT_STATE_ROOT", new File(base, "state").getAbsolutePath());
        setDefaultEnvironment("PINYON_SHIFT_GAME_ROOT", new File(base, "game/base").getAbsolutePath());
        driversDir = new File(base, "state/drivers");
        setDefaultEnvironment("REX_ANDROID_DRIVERS_DIR", driversDir.getAbsolutePath());
        installBundledDrivers();
        String adreno = adrenoModel();
        if (adreno != null) {
            setDefaultEnvironment("PINYON_SHIFT_ADRENO_MODEL", adreno);
            String rec = recommendedDriver(adreno);
            if (rec != null) setDefaultEnvironment("REX_ANDROID_RECOMMENDED_DRIVER", rec);
        }
        Intent intent = getIntent();
        Bundle extras = intent != null ? intent.getExtras() : null;
        if (extras != null) {
            for (String key : extras.keySet()) {
                if (key.startsWith("env.") && extras.get(key) != null) {
                    setEnvironment(key.substring(4), extras.get(key).toString());
                }
            }
        }
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
    }

    @Override
    protected String[] getLibraries() {
        return new String[] {"c++_shared", "rexruntime", "main"};
    }

    @Override
    public void loadLibraries() {
        if (!cpuHasFeatures("atomics", "asimdrdm")) {
            throw new UnsatisfiedLinkError("Spider-Man 3 Recomp needs an ARMv8.2 CPU.");
        }
        super.loadLibraries();
    }

    private static boolean cpuHasFeatures(String... features) {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/cpuinfo"))) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (!line.startsWith("Features")) continue;
                List<String> listed = java.util.Arrays.asList(line.substring(line.indexOf(':') + 1).trim().split("\\s+"));
                for (String f : features) if (!listed.contains(f)) return false;
                return true;
            }
        } catch (IOException ignored) {}
        return true;
    }

    @Override
    protected String[] getArguments() {
        Intent intent = getIntent();
        String[] given = intent != null ? intent.getStringArrayExtra("args") : null;
        List<String> arguments = new ArrayList<>();
        File base = getExternalFilesDir(null);
        if (base == null) base = getFilesDir();
        new File(base, "state/user").mkdirs();
        new File(base, "state/cache").mkdirs();
        new File(base, "state/config").mkdirs();
        new File(base, "state/logs").mkdirs();
        arguments.add("--game_data_root=" + new File(base, "game/base").getAbsolutePath());
        arguments.add("--user_data_root=" + new File(base, "state/user").getAbsolutePath());
        arguments.add("--cache_root=" + new File(base, "state/cache").getAbsolutePath());
        arguments.add("--log_file=" + new File(base, "state/logs/spiderman3.log").getAbsolutePath());
        arguments.add("--gpu_backend=vulkan");
        if (given != null) Collections.addAll(arguments, given);
        File argsFile = new File(base, SetupActivity.ARGUMENTS_FILE);
        if (argsFile.isFile()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(argsFile))) {
                for (String line; (line = reader.readLine()) != null; ) {
                    if (line.trim().startsWith("--")) arguments.add(line.trim());
                }
            } catch (IOException error) {
                Log.w(TAG, "launch arguments not read", error);
            }
        }
        return arguments.toArray(new String[0]);
    }

    private static String adrenoModel() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/sys/class/kgsl/kgsl-3d0/gpu_model"))) {
            String line = reader.readLine();
            Matcher m = line != null ? Pattern.compile("Adreno(\\d{3})").matcher(line) : null;
            if (m != null && m.find()) return m.group(1);
        } catch (IOException ignored) {}
        if (Build.VERSION.SDK_INT >= 31) {
            switch (Build.SOC_MODEL) {
                case "SM8450": case "SM8475": return "730";
                case "SM8550": case "QCS8550": return "740";
                case "SM8635": return "735";
                case "SM8650": return "750";
                case "SM7475": return "725";
                case "SM7550": return "720";
                case "SM7675": return "732";
                case "SM8735": return "825";
                case "SM8750": return "830";
                default: break;
            }
        }
        return null;
    }

    private static String recommendedDriver(String adreno) {
        return adreno.startsWith("7") || "830".equals(adreno) ? "turnip-gen8-v37" : null;
    }

    private void installBundledDrivers() {
        try {
            String[] names = getAssets().list("drivers");
            if (names == null) return;
            for (String name : names) {
                String[] files = getAssets().list("drivers/" + name);
                if (files == null || files.length == 0) continue;
                File folder = new File(driversDir, name);
                folder.mkdirs();
                for (String file : files) {
                    File target = new File(folder, file);
                    long size = 0;
                    try (InputStream in = getAssets().open("drivers/" + name + "/" + file)) {
                        byte[] buf = new byte[65536];
                        for (int r; (r = in.read(buf)) > 0; ) size += r;
                    }
                    if (target.length() == size) continue;
                    try (InputStream in = getAssets().open("drivers/" + name + "/" + file);
                         OutputStream out = new FileOutputStream(target)) {
                        byte[] buf = new byte[65536];
                        for (int r; (r = in.read(buf)) > 0; ) out.write(buf, 0, r);
                    }
                }
            }
        } catch (IOException error) {
            Log.w(TAG, "bundled drivers copy skipped", error);
        }
    }

    private static void setDefaultEnvironment(String name, String value) {
        if (Os.getenv(name) == null) setEnvironment(name, value);
    }
}
