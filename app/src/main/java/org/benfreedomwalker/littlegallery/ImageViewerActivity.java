package org.benfreedomwalker.littlegallery;

import android.app.Activity;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.InputStream;

public final class ImageViewerActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Uri uri = getIntent().getData();
        if (uri == null) { finish(); return; }

        ImageView image = new ImageView(this);
        image.setBackgroundColor(0xff000000);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription("Selected photo");
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(input, null, bounds);
            }
            int sample = 1;
            while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                image.setImageBitmap(BitmapFactory.decodeStream(input, null, options));
            }
        } catch (Exception ignored) {
            TextView error = new TextView(this);
            error.setText("Unable to open this photo.");
            error.setTextColor(0xffffffff);
            error.setGravity(Gravity.CENTER);
            setContentView(error);
            return;
        }
        image.setOnClickListener(v -> finish());
        setContentView(image);
    }
}