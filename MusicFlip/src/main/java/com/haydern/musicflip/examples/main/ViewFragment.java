package com.haydern.musicflip.examples.main;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.FrameLayout;
import android.widget.ImageSwitcher;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.constraintlayout.widget.ConstraintSet;
import androidx.fragment.app.Fragment;

import java.io.IOException;
import java.util.Locale;

public class ViewFragment extends Fragment {

    private static final String TAG = "ViewFragment";

    private Uri current = Uri.EMPTY;

    private Animation fromRight;
    private Animation fromLeft;
    private Animation toRight;
    private Animation toLeft;

    private ParcelFileDescriptor pdfDescriptor;
    protected PdfRenderer renderer;
    protected PdfRenderer.Page currentPage;
    protected int p = 0;

    private MediaPlayer flipSound;
    private MainActivity activity;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable hideBannerRunnable;

    public ViewFragment() {
        // Required empty public constructor
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof MainActivity) {
            activity = (MainActivity) context;
        }
    }

    @Override
    public void onDetach() {
        activity = null;
        super.onDetach();
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        flipSound = MediaPlayer.create(requireContext(), R.raw.page_flip);
        return inflater.inflate(R.layout.fragment_view, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        Context ctx = requireContext();
        fromRight = AnimationUtils.loadAnimation(ctx, R.anim.from_right);
        fromLeft = AnimationUtils.loadAnimation(ctx, R.anim.from_left);
        toRight = AnimationUtils.loadAnimation(ctx, R.anim.to_right);
        toLeft = AnimationUtils.loadAnimation(ctx, R.anim.to_left);

        ImageSwitcher switcher = view.findViewById(R.id.docu_view);
        switcher.setFactory(() -> {
            ImageView imageView = new ImageView(ctx);
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setLayoutParams(new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
            ));
            return imageView;
        });
        switcher.setOnTouchListener(new OnSwipeListener(ctx) {
            @Override
            public void onSwipeLeft() {
                nextPage();
            }

            @Override
            public void onSwipeRight() {
                previousPage();
            }
        });

        updateDetectorBanner(view);
        updateDocumentVisibility(view);
        if (!Uri.EMPTY.equals(current)) {
            renderPDF();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) {
            if (hideBannerRunnable != null) {
                mainHandler.removeCallbacks(hideBannerRunnable);
                hideBannerRunnable = null;
            }
        } else {
            View root = getView();
            if (root != null) {
                updateDetectorBanner(root);
            }
        }
    }

    private void updateDocumentVisibility(@NonNull View view) {
        boolean hasDoc = !Uri.EMPTY.equals(current);
        view.findViewById(R.id.blank_image).setVisibility(hasDoc ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.blank_info).setVisibility(hasDoc ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.docu_view).setVisibility(hasDoc ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.page_num).setVisibility(hasDoc ? View.VISIBLE : View.GONE);
    }

    private void updateDetectorBanner(@NonNull View view) {
        if (hideBannerRunnable != null) {
            mainHandler.removeCallbacks(hideBannerRunnable);
            hideBannerRunnable = null;
        }

        TextView detectorText = view.findViewById(R.id.detector_state);
        TextView pageNum = view.findViewById(R.id.page_num);
        ConstraintLayout topSection = view.findViewById(R.id.view_top);

        // Restore default page_num alignment before applying banner state
        ConstraintSet resetSet = new ConstraintSet();
        resetSet.clone(topSection);
        resetSet.clear(pageNum.getId(), ConstraintSet.END);
        resetSet.applyTo(topSection);
        int marginLeftPx = (int) (20 * getResources().getDisplayMetrics().density);
        ConstraintLayout.LayoutParams resetParams = (ConstraintLayout.LayoutParams) pageNum.getLayoutParams();
        resetParams.setMargins(marginLeftPx, 0, 0, 0);
        pageNum.setLayoutParams(resetParams);

        if (Uri.EMPTY.equals(current)) {
            detectorText.setVisibility(View.GONE);
            view.setKeepScreenOn(false);
        } else if (activity != null && activity.detectionEnable) {
            detectorText.setVisibility(View.VISIBLE);
            detectorText.setTextColor(Color.parseColor("#0A9A0A"));
            if (activity.blinkEnable) detectorText.setText(R.string.blink_flip_on);
            if (activity.nodEnable) detectorText.setText(R.string.nod_flip_on);
            view.setKeepScreenOn(true);
        } else {
            detectorText.setVisibility(View.VISIBLE);
            detectorText.setTextColor(Color.parseColor("#C01010"));
            detectorText.setText(R.string.auto_flip_off);
            view.setKeepScreenOn(true);
            hideBannerRunnable = () -> {
                View rootView = getView();
                if (!isAdded() || rootView == null) return;
                detectorText.setVisibility(View.GONE);
                TextView pNum = rootView.findViewById(R.id.page_num);
                ConstraintLayout.LayoutParams params = (ConstraintLayout.LayoutParams) pNum.getLayoutParams();
                params.setMargins(0, 0, 0, 0);
                pNum.setLayoutParams(params);

                ConstraintLayout top = rootView.findViewById(R.id.view_top);
                ConstraintSet constraintSet = new ConstraintSet();
                constraintSet.clone(top);
                constraintSet.connect(pNum.getId(), ConstraintSet.END, top.getId(), ConstraintSet.END, 0);
                constraintSet.applyTo(top);
            };
            mainHandler.postDelayed(hideBannerRunnable, 3000);
        }
    }

    @Override
    public void onDestroyView() {
        if (hideBannerRunnable != null) {
            mainHandler.removeCallbacks(hideBannerRunnable);
            hideBannerRunnable = null;
        }
        mainHandler.removeCallbacksAndMessages(null);
        closePdfResources();
        if (flipSound != null) {
            flipSound.release();
            flipSound = null;
        }
        super.onDestroyView();
    }

    private void closePdfResources() {
        if (currentPage != null) {
            try {
                currentPage.close();
            } catch (Exception ignored) {
            }
            currentPage = null;
        }
        if (renderer != null) {
            try {
                renderer.close();
            } catch (Exception ignored) {
            }
            renderer = null;
        }
        if (pdfDescriptor != null) {
            try {
                pdfDescriptor.close();
            } catch (IOException ignored) {
            }
            pdfDescriptor = null;
        }
    }

    public void openPDF(Uri uri) {
        p = 0;
        current = uri != null ? uri : Uri.EMPTY;
        View root = getView();
        if (isAdded() && root != null) {
            updateDocumentVisibility(root);
            updateDetectorBanner(root);
            renderPDF();
        }
    }

    private void renderPDF() {
        View root = getView();
        if (!isAdded() || root == null || activity == null || Uri.EMPTY.equals(current)) {
            return;
        }
        closePdfResources();
        try {
            pdfDescriptor = activity.getContentResolver().openFileDescriptor(current, "r");
            if (pdfDescriptor == null) {
                return;
            }
            renderer = new PdfRenderer(pdfDescriptor);
            if (renderer.getPageCount() <= 0) {
                return;
            }
            if (p >= renderer.getPageCount()) {
                p = 0;
            }
            currentPage = renderer.openPage(p);
            Bitmap page = Bitmap.createBitmap(
                    Math.max(1, currentPage.getWidth()),
                    Math.max(1, currentPage.getHeight()),
                    Bitmap.Config.ARGB_8888);
            page.eraseColor(Color.WHITE);
            currentPage.render(page, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);

            root.setKeepScreenOn(true);
            ImageSwitcher v = root.findViewById(R.id.docu_view);
            v.setInAnimation(null);
            v.setOutAnimation(null);
            v.setImageDrawable(new BitmapDrawable(getResources(), page));
            TextView t = root.findViewById(R.id.page_num);
            t.setText(String.format(Locale.getDefault(), "%d / %d", p + 1, renderer.getPageCount()));
        } catch (IOException | SecurityException e) {
            Log.e(TAG, "Failed to render PDF", e);
            closePdfResources();
        }
    }

    private void playFlipSound() {
        if (activity != null && activity.soundEffectEnable && flipSound != null) {
            if (flipSound.isPlaying()) {
                flipSound.seekTo(0);
            }
            flipSound.start();
        }
    }

    public void nextPage() {
        mainHandler.post(() -> {
            View root = getView();
            if (!isAdded() || root == null || renderer == null || p + 1 >= renderer.getPageCount()) {
                return;
            }
            p += 1;
            if (currentPage != null) {
                currentPage.close();
            }
            currentPage = renderer.openPage(p);
            Bitmap page = Bitmap.createBitmap(
                    Math.max(1, currentPage.getWidth()),
                    Math.max(1, currentPage.getHeight()),
                    Bitmap.Config.ARGB_8888);
            page.eraseColor(Color.WHITE);
            currentPage.render(page, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            playFlipSound();

            ImageSwitcher v = root.findViewById(R.id.docu_view);
            v.setInAnimation(fromRight);
            v.setOutAnimation(toLeft);
            v.setImageDrawable(new BitmapDrawable(getResources(), page));
            TextView t = root.findViewById(R.id.page_num);
            t.setText(String.format(Locale.getDefault(), "%d / %d", p + 1, renderer.getPageCount()));
        });
    }

    public void previousPage() {
        mainHandler.post(() -> {
            View root = getView();
            if (!isAdded() || root == null || renderer == null || p <= 0) {
                return;
            }
            p -= 1;
            if (currentPage != null) {
                currentPage.close();
            }
            currentPage = renderer.openPage(p);
            Bitmap page = Bitmap.createBitmap(
                    Math.max(1, currentPage.getWidth()),
                    Math.max(1, currentPage.getHeight()),
                    Bitmap.Config.ARGB_8888);
            page.eraseColor(Color.WHITE);
            currentPage.render(page, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            playFlipSound();

            ImageSwitcher v = root.findViewById(R.id.docu_view);
            v.setInAnimation(fromLeft);
            v.setOutAnimation(toRight);
            v.setImageDrawable(new BitmapDrawable(getResources(), page));
            TextView t = root.findViewById(R.id.page_num);
            t.setText(String.format(Locale.getDefault(), "%d / %d", p + 1, renderer.getPageCount()));
        });
    }
}
