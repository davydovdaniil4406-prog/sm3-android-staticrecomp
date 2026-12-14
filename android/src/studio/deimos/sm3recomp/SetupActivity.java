package studio.deimos.sm3recomp;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Map;

public class SetupActivity extends Activity {
    private static final int COL_BG = 0xFF101216;
    private static final int COL_PANEL = 0xFF191C22;
    private static final int COL_STROKE = 0xFF2B313D;
    private static final int COL_CRIMSON = 0xFFB71C1C;
    private static final int COL_BTN = 0xFF262B36;
    private static final int COL_TEXT = 0xFFF3F4F6;
    private static final int COL_MUTED = 0xFF9CA3AF;

    private TextView filesView;
    private TextView infoView;
    private Button playBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LauncherTools.ensureDriversExtracted(this);
        LauncherTools.ensureConfigExists(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(COL_BG);
        root.setPadding(dp(20), dp(16), dp(20), dp(16));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setBackground(LauncherTools.cardBg(COL_PANEL, COL_STROKE, 12, this));
        left.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.35f);
        llp.rightMargin = dp(14);

        TextView title = new TextView(this);
        title.setText("SPIDER-MAN 3");
        title.setTextColor(COL_TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        left.addView(title);

        TextView sub = new TextView(this);
        sub.setText("ReXGlue Static Recompilation // TitleID 415607E2 // arm64 Vulkan");
        sub.setTextColor(COL_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setPadding(0, dp(2), 0, dp(12));
        left.addView(sub);

        ScrollView sv = new ScrollView(this);
        filesView = new TextView(this);
        filesView.setTextColor(COL_TEXT);
        filesView.setTypeface(Typeface.MONOSPACE);
        filesView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sv.addView(filesView);
        left.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(left, llp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);

        LinearLayout infoCard = new LinearLayout(this);
        infoCard.setOrientation(LinearLayout.VERTICAL);
        infoCard.setBackground(LauncherTools.cardBg(COL_PANEL, COL_STROKE, 12, this));
        infoCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        infoView = new TextView(this);
        infoView.setTextColor(COL_MUTED);
        infoView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        infoCard.addView(infoView);
        LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        iclp.bottomMargin = dp(12);
        right.addView(infoCard, iclp);

        playBtn = makeBtn("PLAY", COL_CRIMSON, 17);
        playBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SetupActivity.this, Sm3Activity.class));
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        plp.bottomMargin = dp(10);
        right.addView(playBtn, plp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        Button settingsBtn = makeBtn("SETTINGS", COL_BTN, 13);
        settingsBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SetupActivity.this, LauncherSettings.class));
            }
        });
        row.addView(settingsBtn, new LinearLayout.LayoutParams(0, dp(44), 1f));

        Button importBtn = makeBtn("IMPORT DATA", COL_BTN, 13);
        LinearLayout.LayoutParams imlp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        imlp.leftMargin = dp(8);
        importBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                startActivityForResult(i, LauncherTools.REQ_GAME_FOLDER);
            }
        });
        row.addView(importBtn, imlp);

        right.addView(row);
        root.addView(right, rlp);
        setContentView(root);
    }

    private void refreshStatus() {
        boolean ready = LauncherTools.isGameReady(this);
        filesView.setText(LauncherTools.verifyGameFiles(this) + "\n\n--- Last Log ---\n" + LauncherTools.readLogTail(this, 8));
        Map<String, String> cfg = LauncherTools.readSettings(this);
        infoView.setText(
            "Driver: " + cfg.get("android_gpu_driver")
            + "\nScale: " + cfg.get("resolution_scale")
            + " | Resolve: " + cfg.get("readback_resolve")
            + "\nVSync: " + cfg.get("vsync")
            + " (" + cfg.get("vulkan_present_mode") + ")"
            + "\nData path:\n" + LauncherTools.getGameRoot(this).getAbsolutePath()
        );
        playBtn.setEnabled(ready);
        playBtn.setAlpha(ready ? 1.0f : 0.45f);
        playBtn.setText(ready ? "PLAY" : "PUSH OR IMPORT GAME DATA");
    }

    private Button makeBtn(String text, int color, int sp) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(COL_TEXT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        b.setBackground(LauncherTools.buttonBg(color, 10, this));
        return b;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == LauncherTools.REQ_GAME_FOLDER && res == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            filesView.setText("Importing game folder...");
            new Thread(new Runnable() {
                @Override
                public void run() {
                    LauncherTools.importGameTree(SetupActivity.this, uri);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            refreshStatus();
                        }
                    });
                }
            }).start();
        }
    }
}
