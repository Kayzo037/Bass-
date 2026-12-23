package cz.kubayz.equalizer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.Virtualizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.DynamicsProcessing;
import android.os.Build;
import android.os.IBinder;

public class EqualizerService extends Service {
    public static Equalizer equalizer;
    public static BassBoost bassBoost;
    public static Virtualizer virtualizer;
    public static LoudnessEnhancer loudnessEnhancer;
    public static DynamicsProcessing dynamicsProcessing;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        Notification notification = new Notification.Builder(this, "equalizer")
                .setContentTitle("BassBoost EQ běží")
                .setContentText("Zvuk je upravený podle tvého nastavení")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build();
        startForeground(1, notification);
        startEffects();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(
                    "equalizer", "Equalizer", NotificationManager.IMPORTANCE_LOW));
        }
    }

    private void startEffects() {
        try {
            releaseEffects();
            equalizer = new Equalizer(0, 0);
            bassBoost = new BassBoost(0, 0);
            virtualizer = new Virtualizer(0, 0);
            loudnessEnhancer = new LoudnessEnhancer(0);

            SharedPreferences prefs = getSharedPreferences("equalizer", MODE_PRIVATE);
            short bands = equalizer.getNumberOfBands();
            short[] range = equalizer.getBandLevelRange();
            for (short i = 0; i < bands; i++) {
                int level = prefs.getInt("band" + i, 0);
                level = Math.max(range[0], Math.min(range[1], level));
                equalizer.setBandLevel(i, (short) level);
            }
            bassBoost.setStrength((short) prefs.getInt("bass", 0));
            virtualizer.setStrength((short) prefs.getInt("virtualizer", 0));
            // Záporná hodnota = preamp dolů, chrání před praskáním při silných basech.
            loudnessEnhancer.setTargetGain(Math.max(-1000, Math.min(1000, prefs.getInt("loudness", 0))));

            equalizer.setEnabled(prefs.getBoolean("equalizerOn", true));
            bassBoost.setEnabled(prefs.getBoolean("bassOn", true));
            virtualizer.setEnabled(prefs.getBoolean("virtualizerOn", true));
            loudnessEnhancer.setEnabled(prefs.getBoolean("loudnessOn", true));
        } catch (Exception ignored) {
        }
        // Limiter proti praskání (clippingu) při silných basech. Samostatný try,
        // aby případná nepodpora na zařízení neshodila ostatní efekty.
        try {
            SharedPreferences prefs = getSharedPreferences("equalizer", MODE_PRIVATE);
            if (prefs.getBoolean("limiterOn", false) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                DynamicsProcessing.Config config = new DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        2, false, 0, false, 0, false, 0, true).build();
                dynamicsProcessing = new DynamicsProcessing(0, 0, config);
                DynamicsProcessing.Limiter limiter = new DynamicsProcessing.Limiter(
                        true, true, 0, 1.0f, 60.0f, 20.0f, -1.0f, 0.0f);
                dynamicsProcessing.setLimiterAllChannelsTo(limiter);
                dynamicsProcessing.setEnabled(true);
            }
        } catch (Exception ignored) {
        }
    }

    public static void releaseEffects() {
        try { if (equalizer != null) equalizer.release(); } catch (Exception ignored) {}
        try { if (bassBoost != null) bassBoost.release(); } catch (Exception ignored) {}
        try { if (virtualizer != null) virtualizer.release(); } catch (Exception ignored) {}
        try { if (loudnessEnhancer != null) loudnessEnhancer.release(); } catch (Exception ignored) {}
        try { if (dynamicsProcessing != null) dynamicsProcessing.release(); } catch (Exception ignored) {}
        equalizer = null;
        bassBoost = null;
        virtualizer = null;
        loudnessEnhancer = null;
        dynamicsProcessing = null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Znovu načíst nastavení, aby se preset projevil i za běhu služby.
        startEffects();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        releaseEffects();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
