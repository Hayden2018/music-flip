package com.haydern.musicflip.examples.main;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Resources;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

import com.google.android.flexbox.FlexboxLayout;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.common.io.Files;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CollectionFragment extends Fragment {

    private static final String TAG = "CollectionFragment";

    private MainActivity activity;
    private ActivityResultLauncher<String> getContentLauncher;
    private ExecutorService thumbnailExecutor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int renderGeneration = 0;
    private String[] lastRenderedFiles;

    public CollectionFragment() {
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
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        thumbnailExecutor = Executors.newSingleThreadExecutor();
        getContentLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                (Uri uri) -> {
                    if (uri == null || activity == null) return;
                    File saved = saveFile(uri);
                    if (saved != null) {
                        activity.openAndView(Uri.fromFile(saved));
                    } else {
                        activity.openAndView(uri);
                    }
                }
        );
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_collection, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        FloatingActionButton addButton = view.findViewById(R.id.add_doc);
        addButton.setOnClickListener((View v) -> getContentLauncher.launch("application/pdf"));

        renderItems(true);
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) {
            renderItems(false);
        }
    }

    @Override
    public void onDestroyView() {
        renderGeneration++;
        lastRenderedFiles = null;
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        if (thumbnailExecutor != null) {
            thumbnailExecutor.shutdownNow();
            thumbnailExecutor = null;
        }
        super.onDestroy();
    }

    private void renderItems(boolean force) {
        View root = getView();
        if (activity == null || root == null) {
            return;
        }

        String[] files = activity.fileList();
        files = Arrays.stream(files)
                .filter(f -> Files.getFileExtension(f).equalsIgnoreCase("pdf"))
                .sorted(String::compareToIgnoreCase)
                .toArray(String[]::new);

        if (!force && Arrays.equals(files, lastRenderedFiles)) {
            return;
        }
        lastRenderedFiles = files;

        final int generation = ++renderGeneration;

        FlexboxLayout flexboxLayout = root.findViewById(R.id.collection);
        flexboxLayout.removeAllViews();

        Resources resource = activity.getResources();
        int screenWidth = resource.getConfiguration().screenWidthDp;
        int cardPerRow = Math.max(1, screenWidth / 195);
        int marginLeft = Math.max(0, (int) ((screenWidth - cardPerRow * 195f) / (float) (cardPerRow + 1)));
        int marginLeftPx = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, marginLeft, resource.getDisplayMetrics());

        final File filesDir = activity.getFilesDir();

        for (final String file : files) {
            CardView card = (CardView) getLayoutInflater().inflate(R.layout.card_container, flexboxLayout, false);
            FlexboxLayout.LayoutParams params = (FlexboxLayout.LayoutParams) card.getLayoutParams();
            params.setMargins(marginLeftPx, 0, 0, 0);

            TextView cardText = card.findViewById(R.id.card_txt);
            ImageView cardImg = card.findViewById(R.id.card_img);
            cardText.setText(Files.getNameWithoutExtension(file));
            cardImg.setTag(file);

            if (thumbnailExecutor != null && !thumbnailExecutor.isShutdown()) {
                thumbnailExecutor.execute(() -> {
                    Bitmap preview = getPDFPreview(filesDir, file);
                    if (preview != null) {
                        mainHandler.post(() -> {
                            if (isAdded() && generation == renderGeneration && file.equals(cardImg.getTag())) {
                                cardImg.setImageBitmap(preview);
                            } else {
                                preview.recycle();
                            }
                        });
                    }
                });
            }

            card.setOnClickListener(v -> {
                if (activity == null) return;
                File f = new File(activity.getFilesDir(), file);
                activity.openAndView(Uri.fromFile(f));
            });
            card.setOnLongClickListener(v -> {
                if (activity == null) return false;
                createActionMenu(file).show();
                return true;
            });

            flexboxLayout.addView(card);
        }
    }

    private AlertDialog createActionMenu(final String fileName) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setItems(R.array.file_menu, (dialog, choice) -> {
            if (choice == 0) createRenameDialog(fileName).show();
            if (choice == 1) createDeleteDialog(fileName).show();
        });
        return builder.create();
    }

    private AlertDialog createRenameDialog(final String fileName) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setMessage(R.string.please_rename)
                .setView(R.layout.dialog_rename)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, id) -> {
                    EditText edit = ((AlertDialog) dialog).findViewById(R.id.file_rename);
                    if (edit == null || activity == null) return;
                    String rawName = edit.getText().toString().trim();
                    if (rawName.isEmpty()) return;
                    String safeName = new File(rawName).getName();
                    if (!safeName.toLowerCase().endsWith(".pdf")) {
                        safeName = safeName + ".pdf";
                    }
                    File source = new File(activity.getFilesDir(), fileName);
                    File target = new File(activity.getFilesDir(), safeName);
                    if (source.renameTo(target)) {
                        renderItems(true);
                    }
                });
        return builder.create();
    }

    private AlertDialog createDeleteDialog(final String fileName) {
        View itemName = getLayoutInflater().inflate(R.layout.dialog_delete, null);
        ((TextView) itemName.findViewById(R.id.to_delete)).setText(fileName);

        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setMessage(R.string.confirm_delete)
                .setView(itemName)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.Remove, (dialog, id) -> {
                    if (activity == null) return;
                    File f = new File(activity.getFilesDir(), fileName);
                    if (f.delete()) {
                        renderItems(true);
                    }
                });
        return builder.create();
    }

    private Bitmap getPDFPreview(File filesDir, String fileName) {
        File f = new File(filesDir, fileName);
        if (!f.exists()) return null;
        try (ParcelFileDescriptor pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = new PdfRenderer(pfd)) {
            if (renderer.getPageCount() <= 0) {
                return null;
            }
            try (PdfRenderer.Page page = renderer.openPage(0)) {
                int w = Math.max(1, page.getWidth() / 2);
                int h = Math.max(1, page.getHeight() / 2);
                Bitmap preview = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                preview.eraseColor(Color.WHITE);
                page.render(preview, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return preview;
            }
        } catch (IOException | SecurityException e) {
            Log.e(TAG, "Failed to render PDF preview for " + fileName, e);
            return null;
        }
    }

    private String getFileName(Uri uri) {
        if (activity != null) {
            try (Cursor cursor = activity.getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (nameIndex >= 0) {
                        String displayName = cursor.getString(nameIndex);
                        if (displayName != null && !displayName.trim().isEmpty()) {
                            String safe = new File(displayName.trim()).getName();
                            return safe.toLowerCase().endsWith(".pdf") ? safe : safe + ".pdf";
                        }
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Unable to query display name for URI", e);
            }
        }
        return "score_" + System.currentTimeMillis() + ".pdf";
    }

    private File saveFile(Uri uri) {
        if (activity == null) return null;
        String fileName = getFileName(uri);
        try (InputStream source = activity.getContentResolver().openInputStream(uri);
             FileOutputStream destination = activity.openFileOutput(fileName, Context.MODE_PRIVATE)) {
            if (source == null) {
                return null;
            }
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = source.read(buffer)) != -1) {
                destination.write(buffer, 0, bytesRead);
            }
            return new File(activity.getFilesDir(), fileName);
        } catch (IOException e) {
            Log.e(TAG, "File Save failed", e);
            return null;
        }
    }
}
