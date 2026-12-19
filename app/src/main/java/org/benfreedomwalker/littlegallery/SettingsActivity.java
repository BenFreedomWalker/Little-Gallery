package org.benfreedomwalker.littlegallery;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

public final class SettingsActivity extends Activity {
    private static final String PREFS = "gallery_settings";
    private static final int DEFAULT_DISTANCE = 18;
    private static final int DEFAULT_VELOCITY = 650;
    private static final int DEFAULT_DURATION = 360;

    private SeekBar distanceBar, velocityBar, durationBar;
    private TextView distanceValue, velocityValue, durationValue;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff171717);
        getWindow().setNavigationBarColor(0xff171717);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(20));
        root.setBackgroundColor(0xff171717);

        TextView heading = new TextView(this);
        heading.setText("Settings");
        heading.setTextColor(0xffffffff);
        heading.setTextSize(24);
        heading.setPadding(0, dp(8), 0, dp(20));
        root.addView(heading);

        TextView section = new TextView(this);
        section.setText("Photo swiping");
        section.setTextColor(0xffffffff);
        section.setTextSize(18);
        root.addView(section);

        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        distanceBar = addSlider(root, "Swipe distance threshold",
            "How far you need to drag before changing photos. Lower values make shorter drags work.",
            5, 45, prefs.getInt("swipe_distance_percent", DEFAULT_DISTANCE), "%", 0);
        distanceValue = (TextView) distanceBar.getTag();

        velocityBar = addSlider(root, "Flick sensitivity",
            "How fast a short swipe must be. Lower values make quick flicks easier to trigger.",
            100, 1800, prefs.getInt("swipe_fling_velocity", DEFAULT_VELOCITY), " dp/s", 1);
        velocityValue = (TextView) velocityBar.getTag();

        durationBar = addSlider(root, "Transition duration",
            "Controls how quickly the next photo slides into place.",
            180, 700, prefs.getInt("swipe_transition_duration", DEFAULT_DURATION), " ms", 2);
        durationValue = (TextView) durationBar.getTag();

        Button reset = new Button(this);
        reset.setText("Reset swipe settings");
        reset.setOnClickListener(v -> {
            distanceBar.setProgress(DEFAULT_DISTANCE - 5);
            velocityBar.setProgress(DEFAULT_VELOCITY - 100);
            durationBar.setProgress(DEFAULT_DURATION - 180);
        });
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(-1, -2);
        resetParams.topMargin = dp(24);
        root.addView(reset, resetParams);

        Button done = new Button(this);
        done.setText("Done");
        done.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(-1, -2);
        doneParams.topMargin = dp(8);
        root.addView(done, doneParams);

        setContentView(root);
    }

    private SeekBar addSlider(LinearLayout root, String title, String description,
                              int min, int max, int value, String suffix, int setting) {
        TextView label = new TextView(this);
        label.setText(title);
        label.setTextColor(0xffffffff);
        label.setTextSize(16);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
        labelParams.topMargin = dp(22);
        root.addView(label, labelParams);

        TextView detail = new TextView(this);
        detail.setText(description);
        detail.setTextColor(0xffbbbbbb);
        detail.setTextSize(12);
        root.addView(detail);

        TextView current = new TextView(this);
        current.setTextColor(0xff80cbc4);
        current.setTextSize(14);
        current.setGravity(Gravity.RIGHT);
        root.addView(current);

        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Math.max(0, Math.min(max - min, value - min)));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        bar.setTag(current);
        updateValue(current, min + bar.getProgress(), suffix);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int actual = min + progress;
                updateValue(current, actual, suffix);
                String key = setting == 0 ? "swipe_distance_percent"
                    : setting == 1 ? "swipe_fling_velocity" : "swipe_transition_duration";
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(key, actual).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        return bar;
    }

    private void updateValue(TextView view, int value, String suffix) {
        view.setText(value + suffix);
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
