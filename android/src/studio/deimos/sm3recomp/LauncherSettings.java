package studio.deimos.sm3recomp;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class LauncherSettings extends Activity {
    private static final int COL_BG = 0xFF101216;
    private static final int COL_PANEL = 0xFF191C22;
    private static final int COL_STROKE = 0xFF2B313D;
    private static final int COL_CRIMSON = 0xFFB71C1C;
    private static final int COL_BTN = 0xFF262B36;
    private static final int COL_TEXT = 0xFFF3F4F6;
    private static final int COL_MUTED = 0xFF9CA3AF;

    private Map<String, String> cfg;
    private int activeTab = 0;
    private LinearLayout contentBox;
    private Button[] tabButtons;
    private TextView statusOut;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cfg = LauncherTools.readSettings(this);
        buildUi();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COL_BG);
        root.setPadding(dp(18), dp(14), dp(18), dp(14));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("SPIDER-MAN 3 // SETTINGS");
        title.setTextColor(COL_TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        top.addView(title, tlp);

        Button saveBtn = makeBtn("SAVE & BACK", COL_CRIMSON);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                LauncherTools.writeSettings(LauncherSettings.this, cfg);
                finish();
            }
        });
        top.addView(saveBtn);
        root.addView(top);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tblp.topMargin = dp(10);
        tblp.bottomMargin = dp(10);
        String[] labels = new String[]{"Graphics", "Display", "Driver & Files"};
        tabButtons = new Button[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            Button b = makeBtn(labels[i], i == activeTab ? COL_CRIMSON : COL_BTN);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            if (i > 0) blp.leftMargin = dp(8);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeTab = idx;
                    renderTab();
                }
            });
            tabButtons[i] = b;
            tabs.addView(b, blp);
        }
        root.addView(tabs, tblp);

        ScrollView scroll = new ScrollView(this);
        contentBox = new LinearLayout(this);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        contentBox.setBackground(LauncherTools.cardBg(COL_PANEL, COL_STROKE, 10, this));
        contentBox.setPadding(dp(16), dp(14), dp(16), dp(14));
        scroll.addView(contentBox);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        renderTab();
    }

    private void renderTab() {
        for (int i = 0; i < tabButtons.length; i++) {
            tabButtons[i].setBackground(LauncherTools.buttonBg(i == activeTab ? COL_CRIMSON : COL_BTN, 8, this));
        }
        contentBox.removeAllViews();
        if (activeTab == 0) {
            addChoice("resolution_scale", "Resolution Scale", new String[]{"0.5", "0.75", "1.0", "1.25", "1.5", "2.0"});
            addChoice("readback_resolve", "Readback Resolve", new String[]{"none", "fast", "full"});
            addToggle("native_2x_msaa", "Native 2x MSAA");
            addToggle("async_shader_compilation", "Async Shader Compilation");
        } else if (activeTab == 1) {
            addToggle("vsync", "VSync");
            addChoice("vulkan_present_mode", "Vulkan Present Mode", new String[]{"fifo", "mailbox", "immediate"});
            addToggle("present_letterbox", "Keep 16:9 Letterbox");
            addChoice("present_effect", "Present Effect", new String[]{"none", "cas", "fsr"});
            addChoice("swap_post_effect", "Swap Post Effect", new String[]{"none", "fxaa"});
        } else {
            List<String> drivers = new ArrayList<String>();
            drivers.add("auto");
            drivers.add("system");
            if (LauncherTools.hasTurnipDriver(this)) drivers.add("turnip-gen8-v37");
            addChoice("android_gpu_driver", "Vulkan GPU Driver", drivers.toArray(new String[0]));

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = dp(10);

            Button importBtn = makeBtn("IMPORT GAME FOLDER", COL_BTN);
            importBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    startActivityForResult(i, LauncherTools.REQ_GAME_FOLDER);
                }
            });
            actions.addView(importBtn, new LinearLayout.LayoutParams(0, dp(42), 1f));

            Button verifyBtn = makeBtn("VERIFY FILES", COL_BTN);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            vlp.leftMargin = dp(8);
            verifyBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    statusOut.setText(LauncherTools.verifyGameFiles(LauncherSettings.this));
                }
            });
            actions.addView(verifyBtn, vlp);

            Button resetBtn = makeBtn("RESET DEFAULTS", COL_CRIMSON);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            rlp.leftMargin = dp(8);
            resetBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    LauncherTools.resetSettings(LauncherSettings.this);
                    cfg = LauncherTools.readSettings(LauncherSettings.this);
                    renderTab();
                    Toast.makeText(LauncherSettings.this, "Settings reset", Toast.LENGTH_SHORT).show();
                }
            });
            actions.addView(resetBtn, rlp);
            contentBox.addView(actions, alp);

            statusOut = new TextView(this);
            statusOut.setTextColor(COL_MUTED);
            statusOut.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            statusOut.setTypeface(Typeface.MONOSPACE);
            statusOut.setPadding(0, dp(12), 0, 0);
            statusOut.setText(LauncherTools.verifyGameFiles(this));
            contentBox.addView(statusOut);
        }
    }

    private void addToggle(final String key, String label) {
        LinearLayout row = makeRow(label);
        final Switch sw = new Switch(this);
        sw.setChecked("true".equalsIgnoreCase(cfg.get(key)));
        sw.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cfg.put(key, sw.isChecked() ? "true" : "false");
                LauncherTools.writeSettings(LauncherSettings.this, cfg);
            }
        });
        row.addView(sw);
        contentBox.addView(row);
    }

    private void addChoice(final String key, String label, final String[] opts) {
        LinearLayout row = makeRow(label);
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, opts) {
            @Override
            public View getView(int pos, View conv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, conv, parent);
                tv.setTextColor(COL_TEXT);
                return tv;
            }
            @Override
            public View getDropDownView(int pos, View conv, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(pos, conv, parent);
                tv.setTextColor(Color.WHITE);
                tv.setBackgroundColor(COL_PANEL);
                tv.setPadding(dp(12), dp(10), dp(12), dp(10));
                return tv;
            }
        };
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        String cur = cfg.get(key);
        for (int i = 0; i < opts.length; i++) {
            if (opts[i].equals(cur)) {
                sp.setSelection(i);
                break;
            }
        }
        sp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) {
                cfg.put(key, opts[pos]);
                LauncherTools.writeSettings(LauncherSettings.this, cfg);
            }
            @Override
            public void onNothingSelected(android.widget.AdapterView<?> p) {}
        });
        row.addView(sp, new LinearLayout.LayoutParams(dp(180), ViewGroup.LayoutParams.WRAP_CONTENT));
        contentBox.addView(row);
    }

    private LinearLayout makeRow(String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(COL_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private Button makeBtn(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(COL_TEXT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setBackground(LauncherTools.buttonBg(color, 8, this));
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        return b;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == LauncherTools.REQ_GAME_FOLDER && res == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            if (statusOut != null) statusOut.setText("Copying files...");
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final int copied = LauncherTools.importGameTree(LauncherSettings.this, uri);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (statusOut != null) {
                                statusOut.setText("Copied " + copied + " files.\n\n" + LauncherTools.verifyGameFiles(LauncherSettings.this));
                            }
                        }
                    });
                }
            }).start();
        }
    }
}
