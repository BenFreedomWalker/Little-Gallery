package org.benfreedomwalker.littlegallery;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.util.LruCache;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ImageViewerActivity extends Activity {
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private ArrayList<Uri> photos;
    private int position;
    private ZoomImage image;
    private ImageView neighbour;
    private TextView counter;
    private int dragDirection;
    private boolean neighbourReady;
    private float currentDragX;
    private final LruCache<Integer, Bitmap> adjacentCache = new LruCache<>(4);
    private float pendingEnterX;
    private boolean animateIncoming;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff000000);
        getWindow().setNavigationBarColor(0xff000000);
        photos = getIntent().getParcelableArrayListExtra("photos");
        position = getIntent().getIntExtra("position", 0);
        if (photos == null || photos.isEmpty()) { finish(); return; }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff000000);
        neighbour = new ImageView(this);
        neighbour.setBackgroundColor(0xff000000);
        neighbour.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(neighbour, new FrameLayout.LayoutParams(-1, -1));
        image = new ZoomImage(this);
        root.addView(image, new FrameLayout.LayoutParams(-1, -1));
        counter = new TextView(this);
        counter.setTextColor(0xffffffff);
        counter.setTextSize(14);
        counter.setGravity(Gravity.CENTER);
        counter.setPadding(16, 8, 16, 8);
        counter.setBackgroundColor(0x66000000);
        FrameLayout.LayoutParams label = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        label.topMargin = dp(18);
        root.addView(counter, label);
        image.setSwipeListener(new SwipeListener() {
            @Override public void onDrag(float dx) { updateDrag(dx); }
            @Override public void onRelease(float dx, float velocityX) { finishDrag(dx, velocityX); }
        });
        setContentView(root);
        show(position);
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void updateDrag(float dx) {
        if (image == null || image.getWidth() == 0 || Math.abs(dx) < 1) return;
        currentDragX = dx;

        // Keep the current neighbour while the finger jitters around the centre.
        // Only switch sides after the drag clearly crosses a small dead zone.
        final float directionDeadZone = dp(24);
        int requestedDirection = dx < 0 ? 1 : -1;
        if (dragDirection == 0) {
            if (Math.abs(dx) < dp(12)) return;
            dragDirection = requestedDirection;
        } else if (requestedDirection != dragDirection) {
            if (Math.abs(dx) < directionDeadZone) {
                if (neighbourReady) applyDragPosition(dx, dragDirection);
                return;
            }
            dragDirection = requestedDirection;
            neighbourReady = false;
            neighbour.animate().cancel();
            neighbour.setVisibility(View.INVISIBLE);
        }

        final int direction = dragDirection;
        if (!neighbourReady) {
            int target = position + direction;
            Bitmap cached = target >= 0 && target < photos.size() ? adjacentCache.get(target) : null;
            if (cached != null) {
                neighbour.setImageBitmap(cached);
                neighbourReady = true;
            } else if (target >= 0 && target < photos.size()) {
                final Uri uri = photos.get(target);
                loader.execute(() -> {
                    Bitmap bitmap = decode(uri);
                    if (bitmap != null) adjacentCache.put(target, bitmap);
                    runOnUiThread(() -> {
                        if (!isFinishing() && dragDirection == direction
                                && position + direction == target && bitmap != null) {
                            neighbour.setImageBitmap(bitmap);
                            neighbourReady = true;
                            applyDragPosition(currentDragX, direction);
                        }
                    });
                });
            }
        }
        if (neighbourReady) applyDragPosition(dx, direction);
    }

    private void applyDragPosition(float dx, int direction) {
        float width = image.getWidth();
        image.setTranslationX(dx);
        neighbour.setTranslationX(dx + (direction > 0 ? width : -width));
        neighbour.setVisibility(View.VISIBLE);
    }

    private void finishDrag(float dx, float velocityX) {
        float width = image.getWidth();
        int direction = dx < 0 ? 1 : -1;
        android.content.SharedPreferences prefs = getSharedPreferences("gallery_settings", MODE_PRIVATE);
        int distancePercent = prefs.getInt("swipe_distance_percent", 18);
        int flingVelocity = prefs.getInt("swipe_fling_velocity", 650);
        int transitionDuration = prefs.getInt("swipe_transition_duration", 360);
        float flingThreshold = dp(flingVelocity);
        boolean distanceCommit = Math.abs(dx) > Math.max(dp(12), width * distancePercent / 100f);
        boolean flingCommit = Math.abs(velocityX) > flingThreshold
            && Math.signum(velocityX) == Math.signum(dx) && Math.abs(dx) > dp(24);
        boolean commit = neighbourReady && (distanceCommit || flingCommit)
            && position + direction >= 0 && position + direction < photos.size();
        dragDirection = 0;
        PathInterpolator easing = new PathInterpolator(0.4f, 0f, 0.2f, 1f);
        if (commit) {
            image.animate().translationX(direction > 0 ? -width : width)
                .setInterpolator(easing).setDuration(transitionDuration).start();
            neighbour.animate().translationX(0)
                .setInterpolator(easing).setDuration(transitionDuration).withEndAction(() -> {
                    Bitmap next = adjacentCache.get(position + direction);
                    if (next == null && neighbour.getDrawable() instanceof android.graphics.drawable.BitmapDrawable)
                        next = ((android.graphics.drawable.BitmapDrawable) neighbour.getDrawable()).getBitmap();
                    if (next != null) {
                        position += direction;
                        image.setImageBitmap(next);
                        counter.setText((position + 1) + " / " + photos.size());
                        preloadAdjacent(position);
                    }
                    image.setTranslationX(0);
                    neighbour.setTranslationX(0);
                    neighbour.setVisibility(View.INVISIBLE);
                    dragDirection = 0;
                    neighbourReady = false;
                }).start();
        } else {
            image.animate().translationX(0).setInterpolator(easing).setDuration(transitionDuration).start();
            neighbour.animate().translationX(direction > 0 ? width : -width)
                .setInterpolator(easing).setDuration(transitionDuration)
                .withEndAction(() -> { neighbour.setVisibility(View.INVISIBLE); dragDirection = 0; neighbourReady = false; }).start();
        }
    }

    private void preloadAdjacent(int index) {
        int[] targets = { index - 1, index + 1 };
        for (int target : targets) {
            if (target < 0 || target >= photos.size() || adjacentCache.get(target) != null) continue;
            final Uri uri = photos.get(target);
            loader.execute(() -> {
                Bitmap bitmap = decode(uri);
                if (bitmap != null) adjacentCache.put(target, bitmap);
            });
        }
    }

    private Bitmap decode(Uri uri) {
        Bitmap bitmap = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(input, null, bounds);
            }
            int sample = 1;
            while (bounds.outWidth / sample > 4096 || bounds.outHeight / sample > 4096) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                bitmap = BitmapFactory.decodeStream(input, null, options);
            }
        } catch (Exception ignored) { }
        return bitmap;
    }

    private void show(int next) {
        if (next < 0 || next >= photos.size()) return;
        position = next;
        image.animate().cancel();
        image.setTranslationX(0f);
        image.setAlpha(1f);
        counter.setText((position + 1) + " / " + photos.size());
        final Uri uri = photos.get(position);
        loader.execute(() -> {
            Bitmap bitmap = decode(uri);
            final Bitmap result = bitmap;
            runOnUiThread(() -> {
                if (!isFinishing() && photos.get(position).equals(uri)) {
                    if (result != null) {
                        image.setImageBitmap(result);
                        animateIncoming = false;
                        preloadAdjacent(position);
                    } else {
                        animateIncoming = false;
                        counter.setText("Unable to open photo");
                    }
                }
            });
        });
    }

    @Override protected void onDestroy() {
        loader.shutdownNow();
        super.onDestroy();
    }

    private interface SwipeListener {
        void onDrag(float dx);
        void onRelease(float dx, float velocityX);
    }

    private static final class ZoomImage extends ImageView {
        private final Matrix matrix = new Matrix();
        private final ScaleGestureDetector scaleDetector;
        private final android.view.GestureDetector gestureDetector;
        private SwipeListener swipeListener;
        private float scale = 1f, lastX, lastY, downX, downY;
        private boolean moved;
        private boolean dragging;
        private boolean fitted;
        private VelocityTracker velocityTracker;

        ZoomImage(Activity activity) {
            super(activity);
            setBackgroundColor(0xff000000);
            setScaleType(ScaleType.MATRIX);
            scaleDetector = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector detector) {
                    float next = Math.max(1f, Math.min(5f, scale * detector.getScaleFactor()));
                    float factor = next / scale;
                    matrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
                    scale = next;
                    setImageMatrix(matrix);
                    return true;
                }
            });
            gestureDetector = new android.view.GestureDetector(activity, new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDoubleTap(MotionEvent event) {
                    if (scale > 1.1f) reset();
                    else {
                        float factor = 2.5f;
                        matrix.postScale(factor, factor, event.getX(), event.getY());
                        scale = factor;
                        setImageMatrix(matrix);
                    }
                    return true;
                }
            });
        }

        void setSwipeListener(SwipeListener listener) { swipeListener = listener; }

        @Override public void setImageBitmap(Bitmap bitmap) {
            fitted = false;
            super.setImageBitmap(bitmap);
            scale = 1f;
            matrix.reset();
            setImageMatrix(matrix);
            fit();
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            // Never render a newly loaded bitmap with the identity matrix.
            if (fitted) super.onDraw(canvas);
        }

        private void fit() {
            Bitmap bitmap = getDrawable() instanceof android.graphics.drawable.BitmapDrawable
                ? ((android.graphics.drawable.BitmapDrawable)getDrawable()).getBitmap() : null;
            if (bitmap == null || getWidth() == 0 || getHeight() == 0) {
                fitted = false;
                return;
            }
            float factor = Math.min((float)getWidth() / bitmap.getWidth(), (float)getHeight() / bitmap.getHeight());
            float x = (getWidth() - bitmap.getWidth() * factor) / 2f;
            float y = (getHeight() - bitmap.getHeight() * factor) / 2f;
            matrix.reset();
            matrix.setScale(factor, factor);
            matrix.postTranslate(x, y);
            scale = 1f;
            setImageMatrix(matrix);
            fitted = true;
            invalidate();
        }

        private void reset() { fit(); }

        @Override public boolean onTouchEvent(MotionEvent event) {
            gestureDetector.onTouchEvent(event);
            scaleDetector.onTouchEvent(event);
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if (velocityTracker != null) velocityTracker.recycle();
                velocityTracker = VelocityTracker.obtain();
                velocityTracker.addMovement(event);
                dragging = false;
                downX = lastX = event.getX();
                downY = lastY = event.getY();
                moved = false;
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                if (velocityTracker != null) velocityTracker.addMovement(event);
                float dx = event.getX() - lastX, dy = event.getY() - lastY;
                if (scale > 1.01f && event.getPointerCount() == 1) {
                    matrix.postTranslate(dx, dy);
                    setImageMatrix(matrix);
                    moved = true;
                } else if (Math.abs(event.getX() - downX) > 12
                        && Math.abs(event.getX() - downX) > Math.abs(event.getY() - downY) * 1.2f) {
                    moved = true;
                    dragging = true;
                    if (swipeListener != null) swipeListener.onDrag(event.getX() - downX);
                } else if (Math.abs(event.getY() - downY) > 12) moved = true;
                lastX = event.getX();
                lastY = event.getY();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                if (velocityTracker != null) velocityTracker.addMovement(event);
                float dx = event.getX() - downX;
                float velocityX = 0f;
                if (velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000);
                    velocityX = velocityTracker.getXVelocity();
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                if (dragging && swipeListener != null) swipeListener.onRelease(dx, velocityX);
                dragging = false;
                performClick();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                if (dragging && swipeListener != null) swipeListener.onRelease(0f, 0f);
                dragging = false;
            }
            return true;
        }

        @Override public boolean performClick() { super.performClick(); return true; }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            fit();
        }
    }
}
