package org.benfreedomwalker.littlegallery;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int REQUEST_MEDIA = 1;
    private static final int REQUEST_DELETE = 2;
    private static final int REQUEST_WRITE = 3;
    private static final int REQUEST_VIEWER = 4;

    private static final class Photo {
        final Uri uri;
        final long bucketId;
        final String bucketName;
        Photo(Uri uri, long bucketId, String bucketName) {
            this.uri = uri; this.bucketId = bucketId; this.bucketName = bucketName;
        }
    }
    private static final class Album {
        final long id;
        final String name;
        final Uri cover;
        int count;
        Album(long id, String name, Uri cover) {
            this.id = id; this.name = name; this.cover = cover; this.count = 1;
        }
    }

    private final ArrayList<Photo> photos = new ArrayList<>();
    private final ArrayList<Album> albums = new ArrayList<>();
    private final LinkedHashSet<Uri> selected = new LinkedHashSet<>();
    private final ExecutorService thumbnails = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };

    private LinearLayout root, toolbar;
    private GridView grid;
    private TextView title, message, modeButton, settingsButton, shareButton, deleteButton, cancelButton;
    private PhotoAdapter adapter;
    private boolean albumMode, selectionMode;
    private int savedFirstVisible, savedFirstTop;
    private long activeAlbum = Long.MIN_VALUE;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff171717);
        getWindow().setNavigationBarColor(0xff171717);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff171717);
        root.setSystemUiVisibility(0);

        title = new TextView(this);
        title.setText("Little Gallery");
        title.setTextColor(0xffffffff);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(16), dp(8), dp(16), dp(8));
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(52)));

        toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(8), dp(2), dp(8), dp(2));
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(48)));

        modeButton = action("▤");
        modeButton.setTextSize(22);
        modeButton.setContentDescription("Switch photo view");
        settingsButton = action("⚙");
        settingsButton.setTextSize(22);
        settingsButton.setContentDescription("Open preferences");
        settingsButton.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        shareButton = action("Share");
        deleteButton = action("Delete");
        cancelButton = action("Cancel");
        modeButton.setOnClickListener(v -> {
            if (selectionMode) leaveSelection();
            if (activeAlbum != Long.MIN_VALUE) activeAlbum = Long.MIN_VALUE;
            else albumMode = !albumMode;
            updateToolbar();
            adapter.notifyDataSetChanged();
        });
        cancelButton.setOnClickListener(v -> leaveSelection());
        shareButton.setOnClickListener(v -> shareSelected());
        deleteButton.setOnClickListener(v -> deleteSelected());

        message = new TextView(this);
        message.setTextColor(0xffdddddd);
        message.setTextSize(15);
        message.setGravity(Gravity.CENTER);
        message.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.addView(message, new LinearLayout.LayoutParams(-1, dp(88)));

        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(112));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(0);
        grid.setVerticalSpacing(0);
        grid.setPadding(0, 0, 0, 0);
        grid.setClipToPadding(true);
        adapter = new PhotoAdapter();
        grid.setAdapter(adapter);
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        grid.setOnItemClickListener((parent, view, position, id) -> {
            if (albumMode && activeAlbum == Long.MIN_VALUE) {
                activeAlbum = albums.get(position).id;
                title.setText(albums.get(position).name);
                updateToolbar();
                adapter.notifyDataSetChanged();
            } else {
                Photo photo = visiblePhotos().get(position);
                if (selectionMode) {
                    if (!selected.add(photo.uri)) selected.remove(photo.uri);
                    updateToolbar();
                    updateVisibleSelectionMarks();
                } else {
                    Intent intent = new Intent(this, ImageViewerActivity.class);
                    ArrayList<Uri> viewerUris = new ArrayList<>();
                    for (Photo item : visiblePhotos()) viewerUris.add(item.uri);
                    intent.putParcelableArrayListExtra("photos", viewerUris);
                    intent.putExtra("position", position);
                    startActivityForResult(intent, REQUEST_VIEWER);
                }
            }
        });
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            if (albumMode && activeAlbum == Long.MIN_VALUE) return true;
            if (!selectionMode) selectionMode = true;
            Uri uri = visiblePhotos().get(position).uri;
            if (!selected.add(uri)) selected.remove(uri);
            updateToolbar();
            updateVisibleSelectionMarks();
            return true;
        });

        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(0, bars.top, 0, bars.bottom);
                return insets;
            });
        } else {
            root.setFitsSystemWindows(true);
        }
        setContentView(root);
        albumMode = getSharedPreferences("gallery_settings", MODE_PRIVATE)
            .getBoolean("start_in_album_mode", false);
        updateToolbar();
        refresh(true);
        android.content.SharedPreferences viewport = getSharedPreferences("gallery_viewport", MODE_PRIVATE);
        savedFirstVisible = viewport.getInt("first_visible", 0);
        savedFirstTop = viewport.getInt("first_top", 0);
        grid.post(() -> {
            if (adapter != null && adapter.getCount() > 0) {
                grid.setSelectionFromTop(Math.min(savedFirstVisible, adapter.getCount() - 1), savedFirstTop);
            }
        });
    }

    private TextView action(String label) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextColor(0xffffffff);
        view.setTextSize(14);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(9), dp(8), dp(9), dp(8));
        toolbar.addView(view, new LinearLayout.LayoutParams(0, -1, 1));
        return view;
    }

    private void updateToolbar() {
        toolbar.removeAllViews();
        if (selectionMode) {
            title.setText(selected.size() + " selected");
            addAction(cancelButton); addAction(shareButton); addAction(deleteButton);
        } else {
            title.setText(activeAlbum != Long.MIN_VALUE ? albumName(activeAlbum) : "Little Gallery");
            if (activeAlbum != Long.MIN_VALUE) {
                TextView back = action("‹");
                back.setTextSize(26);
                back.setContentDescription("Back to folders");
                back.setOnClickListener(v -> { activeAlbum = Long.MIN_VALUE; updateToolbar(); adapter.notifyDataSetChanged(); });
            } else addAction(modeButton);
            addAction(settingsButton);
        }
        // Grid always means all pictures; folders always means grouped folders.
        modeButton.setText(albumMode ? "▦" : "▤");
        modeButton.setContentDescription(albumMode ? "Switch to all pictures" : "Switch to grouped folders");
        message.setVisibility((albumMode && activeAlbum == Long.MIN_VALUE ? albums.isEmpty()
                : visiblePhotos().isEmpty()) ? View.VISIBLE : View.GONE);
        message.setText(albumMode && activeAlbum == Long.MIN_VALUE ? "No albums found." : "No photos found.");
    }

    private void addAction(TextView view) {
        toolbar.addView(view, new LinearLayout.LayoutParams(0, -1, 1));
    }

    private String albumName(long id) {
        for (Album album : albums) if (album.id == id) return album.name;
        return "Album";
    }

    private void leaveSelection() {
        selectionMode = false;
        selected.clear();
        updateToolbar();
        updateVisibleSelectionMarks();
    }

    private void updateVisibleSelectionMarks() {
        ArrayList<Photo> visible = visiblePhotos();
        int first = grid.getFirstVisiblePosition();
        int last = Math.min(visible.size(), first + grid.getChildCount());
        for (int position = first; position < last; position++) {
            View child = grid.getChildAt(position - first);
            if (child instanceof LinearLayout) {
                applySelectionState((LinearLayout) child, visible.get(position).uri);
            }
        }
    }

    private void applySelectionState(LinearLayout cell, Uri uri) {
        if (cell.getChildCount() == 0) return;
        FrameLayout frame = (FrameLayout) cell.getChildAt(0);
        ImageView image = (ImageView) frame.getChildAt(0);
        TextView mark = (TextView) frame.getChildAt(1);
        boolean isSelected = selectionMode && selected.contains(uri);
        mark.setVisibility(isSelected ? View.VISIBLE : View.GONE);
        mark.setText(isSelected ? "✓" : "");
        int inset = isSelected ? dp(3) : 0;
        frame.setPadding(inset, inset, inset, inset);
        frame.setBackgroundColor(isSelected ? 0xff64b5f6 : 0xff292929);
        image.setAlpha(isSelected ? 0.58f : 1.0f);
    }

    private void saveGalleryViewport() {
        if (grid == null || grid.getChildCount() == 0) return;
        savedFirstVisible = grid.getFirstVisiblePosition();
        View firstChild = grid.getChildAt(0);
        savedFirstTop = firstChild == null ? 0 : firstChild.getTop();
        getSharedPreferences("gallery_viewport", MODE_PRIVATE).edit()
            .putInt("first_visible", savedFirstVisible)
            .putInt("first_top", savedFirstTop)
            .apply();
    }

    @Override protected void onPause() {
        saveGalleryViewport();
        super.onPause();
    }

    @Override public void onBackPressed() {
        if (selectionMode) {
            leaveSelection();
            return;
        }
        if (activeAlbum != Long.MIN_VALUE) {
            activeAlbum = Long.MIN_VALUE;
            updateToolbar();
            adapter.notifyDataSetChanged();
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        thumbnails.shutdownNow();
    }

    private android.graphics.drawable.Drawable createSelectionBadge() {
        android.graphics.drawable.GradientDrawable badge = new android.graphics.drawable.GradientDrawable();
        badge.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        badge.setColor(0xff1976d2);
        badge.setStroke(dp(2), 0xffffffff);
        return badge;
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
        int firstVisible = grid.getFirstVisiblePosition();
        View firstChild = grid.getChildAt(0);
        int firstTop = firstChild == null ? 0 : firstChild.getTop();
        if (!hasPhotoAccess()) {
            photos.clear(); albums.clear(); cache.evictAll();
            adapter.notifyDataSetChanged();
            message.setText("Allow photo access to view your pictures.");
            message.setVisibility(View.VISIBLE);
            if (requestIfMissing) {
                if (Build.VERSION.SDK_INT >= 34) requestPermissions(new String[] {
                    Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED }, REQUEST_MEDIA);
                else if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[] {
                    Manifest.permission.READ_MEDIA_IMAGES }, REQUEST_MEDIA);
                else requestPermissions(new String[] {
                    Manifest.permission.READ_EXTERNAL_STORAGE }, REQUEST_MEDIA);
            }
            return;
        }
        photos.clear();
        albums.clear();
        LinkedHashMap<Long, Album> grouped = new LinkedHashMap<>();
        Uri collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        String[] columns = { MediaStore.Images.Media._ID, MediaStore.Images.Media.BUCKET_ID,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME };
        try (Cursor cursor = getContentResolver().query(collection, columns, null, null,
                MediaStore.Images.Media.DATE_ADDED + " DESC")) {
            if (cursor != null) while (cursor.moveToNext()) {
                long id = cursor.getLong(0);
                long bucket = cursor.getLong(1);
                String name = cursor.getString(2);
                Uri uri = ContentUris.withAppendedId(collection, id);
                photos.add(new Photo(uri, bucket, name == null ? "Unknown" : name));
                Album album = grouped.get(bucket);
                if (album == null) grouped.put(bucket, new Album(bucket, name == null ? "Unknown" : name, uri));
                else album.count++;
            }
        } catch (Exception ignored) { }
        albums.addAll(grouped.values());
        cache.evictAll();
        adapter.notifyDataSetChanged();
        // Wait until GridView has rebuilt its children before restoring the viewport.
        final int restorePosition = Math.min(firstVisible, Math.max(0, adapter.getCount() - 1));
        grid.post(() -> {
            if (grid.getAdapter() == adapter && adapter.getCount() > 0) {
                grid.setSelectionFromTop(restorePosition, firstTop);
            }
        });
        updateToolbar();
    }

    private ArrayList<Photo> visiblePhotos() {
        if (!albumMode || activeAlbum == Long.MIN_VALUE) return photos;
        ArrayList<Photo> result = new ArrayList<>();
        for (Photo photo : photos) if (photo.bucketId == activeAlbum) result.add(photo);
        return result;
    }

    private void shareSelected() {
        if (selected.isEmpty()) return;
        ArrayList<Uri> items = new ArrayList<>(selected);
        Intent send = new Intent(Intent.ACTION_SEND_MULTIPLE);
        send.setType("image/*");
        send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, items);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, "Share photos"));
    }

    private void deleteSelected() {
        if (selected.isEmpty()) return;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                PendingIntent request = MediaStore.createDeleteRequest(getContentResolver(), new ArrayList<>(selected));
                startIntentSenderForResult(request.getIntentSender(), REQUEST_DELETE, null, 0, 0, 0);
            } catch (Exception e) {
                Toast.makeText(this, "Unable to request deletion.", Toast.LENGTH_SHORT).show();
            }
        } else {
            new android.app.AlertDialog.Builder(this)
                .setMessage("Delete " + selected.size() + " selected photo(s)?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    int removed = 0;
                    for (Uri uri : new ArrayList<>(selected)) {
                        try { if (getContentResolver().delete(uri, null, null) > 0) removed++; }
                        catch (SecurityException ignored) { }
                    }
                    Toast.makeText(this, removed + " photo(s) deleted.", Toast.LENGTH_SHORT).show();
                    leaveSelection();
                    refresh(false);
                }).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_VIEWER) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri returnedPhoto = data.getData();
                ArrayList<Photo> visible = visiblePhotos();
                int targetPosition = -1;
                for (int i = 0; i < visible.size(); i++) {
                    if (visible.get(i).uri.equals(returnedPhoto)) {
                        targetPosition = i;
                        break;
                    }
                }
                if (targetPosition >= 0) {
                    final int restorePosition = targetPosition;
                    grid.post(() -> {
                        if (grid != null && adapter != null && grid.getAdapter() == adapter
                                && restorePosition < adapter.getCount()) {
                            grid.setSelectionFromTop(restorePosition, 0);
                            grid.requestLayout();
                        }
                    });
                }
            }
            return;
        }
        if (requestCode == REQUEST_DELETE) {
            leaveSelection();
            refresh(false);
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_MEDIA) refresh(false);
    }

    private final class PhotoAdapter extends BaseAdapter {
        @Override public int getCount() {
            return albumMode && activeAlbum == Long.MIN_VALUE ? albums.size() : visiblePhotos().size();
        }
        @Override public Object getItem(int position) {
            return albumMode && activeAlbum == Long.MIN_VALUE ? albums.get(position) : visiblePhotos().get(position);
        }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            LinearLayout cell = recycled instanceof LinearLayout ? (LinearLayout)recycled : new LinearLayout(MainActivity.this);
            cell.setOrientation(LinearLayout.VERTICAL);
            ImageView image;
            TextView caption;
            FrameLayout imageFrame;
            TextView selectionMark;
            if (cell.getChildCount() == 0) {
                imageFrame = new FrameLayout(MainActivity.this);
                imageFrame.setBackgroundColor(0xff292929);
                image = new ImageView(MainActivity.this);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setBackgroundColor(0xff292929);
                imageFrame.addView(image, new FrameLayout.LayoutParams(-1, -1));

                selectionMark = new TextView(MainActivity.this);
                selectionMark.setGravity(Gravity.CENTER);
                selectionMark.setTextColor(0xffffffff);
                selectionMark.setTextSize(18);
                selectionMark.setTypeface(null, android.graphics.Typeface.BOLD);
                selectionMark.setBackground(createSelectionBadge());
                FrameLayout.LayoutParams markParams = new FrameLayout.LayoutParams(dp(30), dp(30),
                    Gravity.TOP | Gravity.RIGHT);
                markParams.setMargins(0, dp(6), dp(6), 0);
                imageFrame.addView(selectionMark, markParams);
                cell.addView(imageFrame, new LinearLayout.LayoutParams(-1, dp(112)));

                caption = new TextView(MainActivity.this);
                caption.setTextColor(0xffeeeeee);
                caption.setTextSize(11);
                caption.setMaxLines(1);
                caption.setGravity(Gravity.CENTER_VERTICAL);
                caption.setPadding(dp(4), 0, dp(4), 0);
                cell.addView(caption, new LinearLayout.LayoutParams(-1, dp(24)));
            }
            imageFrame = (FrameLayout)cell.getChildAt(0);
            image = (ImageView)imageFrame.getChildAt(0);
            selectionMark = (TextView)imageFrame.getChildAt(1);
            caption = (TextView)cell.getChildAt(1);
            Uri uri;
            String key;
            if (albumMode && activeAlbum == Long.MIN_VALUE) {
                Album album = albums.get(position);
                uri = album.cover; key = uri.toString();
                caption.setText(album.name + " (" + album.count + ")");
            } else {
                Photo photo = visiblePhotos().get(position);
                uri = photo.uri; key = uri.toString();
                caption.setText("");
            }
            caption.setVisibility(albumMode && activeAlbum == Long.MIN_VALUE ? View.VISIBLE : View.GONE);
            caption.getLayoutParams().height = albumMode && activeAlbum == Long.MIN_VALUE ? dp(24) : 0;
            image.setTag(key);
            image.setImageResource(android.R.drawable.ic_menu_gallery);
            boolean isSelected = selectionMode && selected.contains(uri);
            selectionMark.setVisibility(isSelected ? View.VISIBLE : View.GONE);
            selectionMark.setText(isSelected ? "✓" : "");
            imageFrame.setForeground(null);
            imageFrame.setPadding(isSelected ? dp(3) : 0, isSelected ? dp(3) : 0,
                isSelected ? dp(3) : 0, isSelected ? dp(3) : 0);
            imageFrame.setBackgroundColor(isSelected ? 0xff64b5f6 : 0xff292929);
            image.setAlpha(isSelected ? 0.58f : 1.0f);
            cell.setBackgroundColor(0xff171717);
            Bitmap cached = cache.get(key);
            if (cached != null) image.setImageBitmap(cached);
            else {
                final ImageView target = image;
                thumbnails.execute(() -> {
                    Bitmap bitmap = null;
                    try {
                        if (Build.VERSION.SDK_INT >= 29)
                            bitmap = getContentResolver().loadThumbnail(uri, new android.util.Size(dp(160), dp(160)), null);
                        else
                            bitmap = MediaStore.Images.Thumbnails.getThumbnail(getContentResolver(),
                                ContentUris.parseId(uri), MediaStore.Images.Thumbnails.MINI_KIND, null);
                    } catch (Exception ignored) { }
                    if (bitmap != null) {
                        cache.put(key, bitmap);
                        Bitmap ready = bitmap;
                        main.post(() -> {
                            if (key.equals(target.getTag())) target.setImageBitmap(ready);
                        });
                    }
                });
            }
            return cell;
        }
    }
}
