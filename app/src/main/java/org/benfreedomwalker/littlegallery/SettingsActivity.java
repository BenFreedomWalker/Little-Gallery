package org.benfreedomwalker.littlegallery;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;

public final class SettingsActivity extends Activity {
    private static final String PREFS = "gallery_settings";
    private static final int DEFAULT_DISTANCE = 18;
    private static final int DEFAULT_VELOCITY = 650;
    private static final int DEFAULT_DURATION = 360;

    private SeekBar distanceBar, velocityBar, durationBar;
    private TextView allPhotosChoice, foldersChoice;
    private android.content.SharedPreferences prefs;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff171717);
        getWindow().setNavigationBarColor(0xff171717);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(20));
        root.setBackgroundColor(0xff171717);

        TextView heading = new TextView(this);
        heading.setText("⚙");
        heading.setContentDescription("Preferences");
        heading.setTextColor(0xffffffff);
        heading.setTextSize(28);
        heading.setPadding(0, dp(8), 0, dp(16));
        root.addView(heading);

        TextView startTitle = label("Start view", 18);
        root.addView(startTitle);
        TextView startDetail = label("Choose what opens when you launch the app.", 12);
        startDetail.setTextColor(0xffbbbbbb);
        root.addView(startDetail);

        LinearLayout choices = new LinearLayout(this);
        choices.setGravity(Gravity.CENTER);
        choices.setPadding(0, dp(10), 0, dp(8));
        allPhotosChoice = choice("▦", "All pictures");
        foldersChoice = choice("▤", "Grouped folders");
        choices.addView(allPhotosChoice, new LinearLayout.LayoutParams(0, dp(64), 1));
        choices.addView(foldersChoice, new LinearLayout.LayoutParams(0, dp(64), 1));
        root.addView(choices);
        allPhotosChoice.setOnClickListener(v -> setStartMode(false));
        foldersChoice.setOnClickListener(v -> setStartMode(true));
        updateStartMode();

        root.addView(label("Swipe controls", 18));
        distanceBar = addSlider(root, "Swipe distance threshold",
            "How far you need to drag before changing photos. Lower values make shorter drags work.",
            5, 45, prefs.getInt("swipe_distance_percent", DEFAULT_DISTANCE), "%", 0);

        velocityBar = addSlider(root, "Flick sensitivity",
            "How fast a short swipe must be. Lower values make quick flicks easier to trigger.",
            100, 1800, prefs.getInt("swipe_fling_velocity", DEFAULT_VELOCITY), " dp/s", 1);

        durationBar = addSlider(root, "Transition duration",
            "Controls how quickly the next photo slides into place.",
            180, 700, prefs.getInt("swipe_transition_duration", DEFAULT_DURATION), " ms", 2);

        Button reset = new Button(this);
        reset.setText("Reset swipe controls");
        reset.setOnClickListener(v -> {
            distanceBar.setProgress(DEFAULT_DISTANCE - 5);
            velocityBar.setProgress(DEFAULT_VELOCITY - 100);
            durationBar.setProgress(DEFAULT_DURATION - 180);
        });
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(-1, -2);
        resetParams.topMargin = dp(24);
        root.addView(reset, resetParams);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    private TextView choice(String icon, String description) {
        TextView view = new TextView(this);
        view.setText(icon + "\\n" + description);
        view.setTextColor(0xffffffff);
        view.setTextSize(16);
        view.setGravity(Gravity.CENTER);
        view.setContentDescription(description);
        view.setBackgroundColor(0xff292929);
        return view;
    }

    private void setStartMode(boolean folders) {
        prefs.edit().putBoolean("start_in_album_mode", folders).apply();
        updateStartMode();
    }

    private void updateStartMode() {
        boolean folders = prefs.getBoolean("start_in_album_mode", false);
        allPhotosChoice.setBackgroundColor(folders ? 0xff292929 : 0xff1565c0);
        foldersChoice.setBackgroundColor(folders ? 0xff1565c0 : 0xff292929);
        allPhotosChoice.setAlpha(folders ? 0.65f : 1f);
        foldersChoice.setAlpha(folders ? 1f : 0.65f);
    }

    private TextView label(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(0xffffffff);
        view.setTextSize(size);
        return view;
    }

    private SeekBar addSlider(LinearLayout root, String title, String description,
                              int min, int max, int value, String suffix, int setting) {
        TextView label = label(title, 16);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
        labelParams.topMargin = dp(22);
        root.addView(label, labelParams);

        TextView detail = label(description, 12);
        detail.setTextColor(0xffbbbbbb);
        root.addView(detail);

        TextView current = label("", 14);
        current.setTextColor(0xff80cbc4);
        current.setGravity(Gravity.RIGHT);
        root.addView(current);

        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Math.max(0, Math.min(max - min, value - min)));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        updateValue(current, min + bar.getProgress(), suffix);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int actual = min + progress;
                updateValue(current, actual, suffix);
                String key = setting == 0 ? "swipe_distance_percent"
                    : setting == 1 ? "swipe_fling_velocity" : "swipe_transition_duration";
                prefs.edit().putInt(key, actual).apply();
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
