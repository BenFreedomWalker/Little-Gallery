package org.benfreedomwalker.littlegallery;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;

public final class MainActivity extends Activity {
    private static final int REQUEST_MEDIA = 1;
    private final ArrayList<Uri> photos = new ArrayList<>();
    private GridView grid;
    private TextView message;
    private PhotoAdapter adapter;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff171717);

        TextView title = new TextView(this);
        title.setText("Little Gallery");
        title.setTextColor(0xffffffff);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(52)));

        message = new TextView(this);
        message.setTextColor(0xffdddddd);
        message.setTextSize(15);
        message.setGravity(Gravity.CENTER);
        message.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.addView(message, new LinearLayout.LayoutParams(-1, dp(100)));

        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(112));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(dp(2));
        grid.setVerticalSpacing(dp(2));
        grid.setPadding(dp(2), dp(2), dp(2), dp(2));
        adapter = new PhotoAdapter();
        grid.setAdapter(adapter);
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        grid.setOnItemClickListener((parent, view, position, id) -> {
            Intent intent = new Intent(this, ImageViewerActivity.class);
            intent.setData(photos.get(position));
            startActivity(intent);
        });
        setContentView(root);
        refresh(true);
    }

    @Override protected void onResume() {
        super.onResume();
        if (grid != null) refresh(false);
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private boolean hasPhotoAccess() {
        if (Build.VERSION.SDK_INT >= 34) {
            return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED;
        }
        if (Build.VERSION.SDK_INT >= 33)
            return checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED;
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void refresh(boolean requestIfMissing) {
        if (!hasPhotoAccess()) {
            photos.clear();
            adapter.notifyDataSetChanged();
            message.setText("Allow photo access to view your pictures.");
            message.setVisibility(View.VISIBLE);
            if (!requestIfMissing) return;
            if (Build.VERSION.SDK_INT >= 34) {
                requestPermissions(new String[] { Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED }, REQUEST_MEDIA);
            } else if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[] { Manifest.permission.READ_MEDIA_IMAGES }, REQUEST_MEDIA);
            } else {
                requestPermissions(new String[] { Manifest.permission.READ_EXTERNAL_STORAGE }, REQUEST_MEDIA);
            }
            return;
        }

        photos.clear();
        Uri collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        try (Cursor cursor = getContentResolver().query(collection,
                new String[] { MediaStore.Images.Media._ID }, null, null,
                MediaStore.Images.Media.DATE_ADDED + " DESC")) {
            if (cursor != null) {
                int idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID);
                while (cursor.moveToNext())
                    photos.add(ContentUris.withAppendedId(collection, cursor.getLong(idColumn)));
            }
        } catch (Exception ignored) { }
        adapter.notifyDataSetChanged();
        message.setText(photos.isEmpty() ? "No photos found." : "");
        message.setVisibility(photos.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_MEDIA) refresh(false);
    }

    private final class PhotoAdapter extends BaseAdapter {
        @Override public int getCount() { return photos.size(); }
        @Override public Object getItem(int position) { return photos.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            ImageView image = recycled instanceof ImageView ? (ImageView)recycled : new ImageView(MainActivity.this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackgroundColor(0xff292929);
            image.setLayoutParams(new GridView.LayoutParams(-1, dp(112)));
            image.setImageDrawable(null);
            try {
                android.graphics.Bitmap thumbnail;
                if (Build.VERSION.SDK_INT >= 29) {
                    thumbnail = getContentResolver().loadThumbnail(photos.get(position),
                        new android.util.Size(dp(112), dp(112)), null);
                } else {
                    thumbnail = MediaStore.Images.Thumbnails.getThumbnail(getContentResolver(),
                        ContentUris.parseId(photos.get(position)),
                        MediaStore.Images.Thumbnails.MINI_KIND, null);
                }
                image.setImageBitmap(thumbnail);
            } catch (Exception ignored) {
                image.setImageResource(android.R.drawable.ic_menu_gallery);
            }
            return image;
        }
    }
}