package cz.kubayz.equalizer;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.media.audiofx.Equalizer;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private Equalizer probe;
    private LinearLayout bandsLayout;
    private short bandCount = 5;
    private short minLevel = -1500;
    private short maxLevel = 1500;
    private final Map<String, SeekBar> strengthBars = new HashMap<>();
    private final Map<String, Switch> toggles = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("equalizer", MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        try {
            probe = new Equalizer(0, 0);
            bandCount = probe.getNumberOfBands();
            short[] range = probe.getBandLevelRange();
            minLevel = range[0];
            maxLevel = range[1];
        } catch (Exception ignored) {
        }

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(40, 50, 40, 50);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.rgb(45, 0, 8), Color.BLACK, Color.rgb(10, 10, 18)});
        root.setBackground(background);
        scroll.addView(root);

        TextView title = text("BassBoost EQ", 38, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView info = text("Posouvej pásma a zvuk se změní hned. Nech aplikaci zapnutou na pozadí.", 16, Color.LTGRAY);
        info.setGravity(Gravity.CENTER);
        info.setText("Basy, prostor a čistý zvuk. Posouvej pásma a změnu uslyšíš hned.");
        root.addView(info);

        Button start = button("Zapnout BassBoost EQ");
        start.setOnClickListener(v -> startEqualizer());
        root.addView(start);

        Button stop = button("Vypnout BassBoost EQ");
        stop.setOnClickListener(v -> stopService(new Intent(this, EqualizerService.class)));
        root.addView(stop);

        LinearLayout presets = new LinearLayout(this);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(presets);
        addPreset(presets, "Normální", new int[]{0, 0, 0, 0, 0});
        addPreset(presets, "Basy", new int[]{900, 600, 0, 0, 300});
        addPreset(presets, "Rock", new int[]{600, 300, -300, 300, 600});
        addPreset(presets, "Pop", new int[]{-300, 300, 600, 300, -300});
        addPreset(presets, "Bass Boosted", new int[]{1500, 1200, 300, 0, 600});
        addPreset(presets, "Čistý hlas", new int[]{-600, 0, 900, 900, 300});
        addPreset(presets, "Hluboké basy", new int[]{1500, 900, 0, -300, 0});

        // Silné basy pro Redmi Buds 8 Pro, ale s preampem dolů proti praskání (clippingu).
        // Pásma: +10 dB / +7 dB basy, středy a výšky stažené, Bass Boost 650,
        // preamp (LoudnessEnhancer) -700 mB = -7 dB, prostorový zvuk vypnutý.
        Button maxBass = button("Redmi Buds 8 Pro MAX BASS");
        maxBass.setTextSize(19);
        maxBass.setOnClickListener(v -> applyPreset(
                new int[]{1000, 700, -500, -600, -100}, 650, 0, -700));
        root.addView(maxBass);
        TextView maxBassInfo = text("MAX BASS: silné basy, preamp -7 dB a limiter proti praskání. Hlasitost nech do cca 85 %.", 15, Color.LTGRAY);
        maxBassInfo.setGravity(Gravity.CENTER);
        root.addView(maxBassInfo);

        root.addView(toggle("Equalizer zapnutý", "equalizerOn"));
        root.addView(toggle("Bass Boost zapnutý", "bassOn"));
        root.addView(toggle("Prostorový zvuk zapnutý", "virtualizerOn"));
        root.addView(toggle("Zesílení hlasitosti zapnuté", "loudnessOn"));
        root.addView(toggle("Limiter proti praskání", "limiterOn"));

        bandsLayout = new LinearLayout(this);
        bandsLayout.setOrientation(LinearLayout.VERTICAL);
        root.addView(bandsLayout);
        buildBands();

        root.addView(text("Bass Boost", 20, Color.WHITE));
        root.addView(strengthBar("bass"));

        root.addView(text("Prostorový zvuk", 20, Color.WHITE));
        root.addView(strengthBar("virtualizer"));

        root.addView(text("Preamp / zesílení (doleva = tišší, bez praskání)", 20, Color.WHITE));
        root.addView(strengthBar("loudness"));

        setContentView(scroll);
        startEqualizer();
    }

    private void buildBands() {
        bandsLayout.removeAllViews();
        for (short i = 0; i < bandCount; i++) {
            final short band = i;
            int hz = 0;
            try {
                if (probe != null) hz = probe.getCenterFreq(band) / 1000;
            } catch (Exception ignored) {
            }
            bandsLayout.addView(text(hz + " Hz", 18, Color.WHITE));

            SeekBar bar = new SeekBar(this);
            bar.setProgressTintList(ColorStateList.valueOf(Color.rgb(229, 9, 20)));
            bar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
            bar.setMax(maxLevel - minLevel);
            bar.setProgress(prefs.getInt("band" + band, 0) - minLevel);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    int level = progress + minLevel;
                    prefs.edit().putInt("band" + band, level).apply();
                    try {
                        if (EqualizerService.equalizer != null) {
                            EqualizerService.equalizer.setBandLevel(band, (short) level);
                        }
                    } catch (Exception ignored) {
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            bandsLayout.addView(bar);
        }
    }

    private SeekBar strengthBar(String key) {
        SeekBar bar = new SeekBar(this);
            bar.setProgressTintList(ColorStateList.valueOf(Color.rgb(229, 9, 20)));
            bar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        boolean isPreamp = "loudness".equals(key);
        // Preamp smí jít i do mínusu (-1000..+1000 mB), ostatní efekty 0..1000.
        bar.setMax(isPreamp ? 2000 : 1000);
        bar.setProgress(prefs.getInt(key, 0) + (isPreamp ? 1000 : 0));
        strengthBars.put(key, bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int rawProgress, boolean fromUser) {
                int progress = rawProgress - (isPreamp ? 1000 : 0);
                prefs.edit().putInt(key, progress).apply();
                try {
                    if ("bass".equals(key) && EqualizerService.bassBoost != null) {
                        EqualizerService.bassBoost.setStrength((short) progress);
                    }
                    if ("virtualizer".equals(key) && EqualizerService.virtualizer != null) {
                        EqualizerService.virtualizer.setStrength((short) progress);
                    }
                    if ("loudness".equals(key) && EqualizerService.loudnessEnhancer != null) {
                        EqualizerService.loudnessEnhancer.setTargetGain(progress);
                    }
                } catch (Exception ignored) {
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        return bar;
    }

    private void addPreset(LinearLayout parent, String name, int[] levels) {
        Button button = button(name);
        button.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        button.setOnClickListener(v -> applyPreset(levels, null, null, null));
        parent.addView(button);
    }

    private void applyPreset(int[] levels, Integer bass, Integer virtualizer, Integer preamp) {
        SharedPreferences.Editor editor = prefs.edit();
        for (int i = 0; i < bandCount; i++) {
            int level = i < levels.length ? levels[i] : 0;
            level = Math.max(minLevel, Math.min(maxLevel, level));
            editor.putInt("band" + i, level);
        }
        editor.putBoolean("equalizerOn", true);
        if (bass != null) {
            editor.putInt("bass", bass);
            editor.putBoolean("bassOn", bass > 0);
        }
        if (virtualizer != null) {
            editor.putInt("virtualizer", virtualizer);
            editor.putBoolean("virtualizerOn", virtualizer > 0);
        }
        if (preamp != null) {
            editor.putInt("loudness", preamp);
            editor.putBoolean("loudnessOn", true);
            editor.putBoolean("limiterOn", true);
        }
        editor.apply();
        buildBands();
        refreshControls();
        startEqualizer();
    }

    private void refreshControls() {
        for (Map.Entry<String, SeekBar> entry : strengthBars.entrySet()) {
            int offset = "loudness".equals(entry.getKey()) ? 1000 : 0;
            entry.getValue().setProgress(prefs.getInt(entry.getKey(), 0) + offset);
        }
        for (Map.Entry<String, Switch> entry : toggles.entrySet()) {
            entry.getValue().setChecked(prefs.getBoolean(entry.getKey(), true));
        }
    }

    private Switch toggle(String label, String key) {
        Switch view = new Switch(this);
        view.setText(label);
        view.setTextColor(Color.WHITE);
        view.setTextSize(18);
        view.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        view.setTrackTintList(ColorStateList.valueOf(Color.rgb(229, 9, 20)));
        view.setChecked(prefs.getBoolean(key, true));
        toggles.put(key, view);
        view.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(key, isChecked).apply();
            try {
                if ("equalizerOn".equals(key) && EqualizerService.equalizer != null) EqualizerService.equalizer.setEnabled(isChecked);
                if ("bassOn".equals(key) && EqualizerService.bassBoost != null) EqualizerService.bassBoost.setEnabled(isChecked);
                if ("virtualizerOn".equals(key) && EqualizerService.virtualizer != null) EqualizerService.virtualizer.setEnabled(isChecked);
                if ("loudnessOn".equals(key) && EqualizerService.loudnessEnhancer != null) EqualizerService.loudnessEnhancer.setEnabled(isChecked);
                if ("limiterOn".equals(key)) startEqualizer();
            } catch (Exception ignored) {
            }
        });
        return view;
    }

    private void startEqualizer() {
        Intent intent = new Intent(this, EqualizerService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, 24, 0, 8);
        return view;
    }

    private Button button(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextColor(Color.WHITE);
        button.setTextSize(16);
        button.setAllCaps(false);
        GradientDrawable shape = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.rgb(229, 9, 20), Color.rgb(120, 0, 40)});
        shape.setCornerRadius(36);
        button.setBackground(shape);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(6, 10, 6, 10);
        button.setLayoutParams(params);
        return button;
    }

    @Override
    protected void onDestroy() {
        try { if (probe != null) probe.release(); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
