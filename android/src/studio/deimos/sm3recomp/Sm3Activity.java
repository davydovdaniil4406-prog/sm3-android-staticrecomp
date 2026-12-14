package studio.deimos.sm3recomp;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.system.Os;
import android.util.Log;
import android.view.WindowManager;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.libsdl.app.SDLActivity;

public class Sm3Activity extends SDLActivity {
    private static final String TAG = "Sm3Activity";

    private static void safeSetEnv(String key, String value) {
        try {
            Os.setenv(key, value, true);
        } catch (Throwable t) {
            Log.w(TAG, "setenv(" + key + ") failed: " + t.getMessage());
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        File base = LauncherTools.getExternalRoot(this);
        LauncherTools.ensureDriversExtracted(this);
        LauncherTools.ensureConfigExists(this);

        safeSetEnv("HOME", getFilesDir().getAbsolutePath());
        safeSetEnv("PINYON_SHIFT_STATE_ROOT", new File(base, "state").getAbsolutePath());
        safeSetEnv("PINYON_SHIFT_GAME_ROOT", new File(base, "game/base").getAbsolutePath());
        safeSetEnv("REX_ANDROID_DRIVERS_DIR", LauncherTools.getDriversRoot(this).getAbsolutePath());

        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onCreate(savedInstanceState);
    }

    @Override
    protected String[] getLibraries() {
        return new String[]{"c++_shared", "rexruntime", "main"};
    }

    @Override
    protected String[] getArguments() {
        File base = LauncherTools.getExternalRoot(this);
        new File(base, "state/user").mkdirs();
        new File(base, "state/cache").mkdirs();
        new File(base, "state/config").mkdirs();
        new File(base, "state/logs").mkdirs();

        List<String> args = new ArrayList<String>();
        args.add("--game_data_root=" + new File(base, "game/base").getAbsolutePath());
        args.add("--user_data_root=" + new File(base, "state/user").getAbsolutePath());
        args.add("--cache_root=" + new File(base, "state/cache").getAbsolutePath());
        args.add("--log_file=" + new File(base, "state/logs/spiderman3.log").getAbsolutePath());

        Map<String, String> cfg = LauncherTools.readSettings(this);
        for (Map.Entry<String, String> e : cfg.entrySet()) {
            String v = e.getValue();
            if (v != null && !v.isEmpty()) {
                args.add("--" + e.getKey() + "=" + v);
            }
        }

        Intent intent = getIntent();
        String[] extra = intent != null ? intent.getStringArrayExtra("args") : null;
        if (extra != null) {
            Collections.addAll(args, extra);
        }
        return args.toArray(new String[0]);
    }
}
