package com.lrceditor.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.lrceditor.mobile.audio.AudioMetadataStore;

import java.util.LinkedHashMap;
import java.util.Map;

public final class AudioMetadataDialog {
    public enum SaveMode { REPLACE, COPY }

    public interface Callback {
        void onSave(SaveMode mode, Map<String, String> values);
    }

    private AudioMetadataDialog() {
    }

    public static void show(Activity activity, AudioMetadataStore.Snapshot snapshot,
                            UiPalette palette, Callback callback) {
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 18), dp(activity, 8),
                dp(activity, 18), dp(activity, 4));
        content.setBackgroundColor(palette.background);

        TextView file = new TextView(activity);
        file.setText(snapshot.displayName);
        file.setTextColor(palette.text);
        file.setTextSize(17);
        file.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(file);

        TextView note = new TextView(activity);
        note.setText("修改标签不会重新编码音频。“保存并替换”需要原文件可写，失败时可使用“另存副本”。");
        note.setTextColor(palette.muted);
        note.setTextSize(12);
        note.setPadding(0, dp(activity, 6), 0, dp(activity, 10));
        content.addView(note);

        Map<String, EditText> fields = new LinkedHashMap<>();
        for (int i = 0; i < AudioMetadataStore.FIELD_KEYS.length; i++) {
            String key = AudioMetadataStore.FIELD_KEYS[i];
            TextView label = new TextView(activity);
            label.setText(AudioMetadataStore.FIELD_LABELS[i]);
            label.setTextColor(palette.text);
            label.setTextSize(13);
            label.setPadding(0, dp(activity, 6), 0, dp(activity, 3));
            content.addView(label);

            EditText input = new EditText(activity);
            input.setSingleLine(true);
            input.setInputType(InputType.TYPE_CLASS_TEXT);
            input.setText(snapshot.values.get(key));
            input.setTextColor(palette.text);
            input.setHintTextColor(palette.muted);
            input.setTextSize(14);
            input.setBackground(rounded(palette.list, palette.border));
            input.setPadding(dp(activity, 10), 0, dp(activity, 10), 0);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 44));
            input.setLayoutParams(params);
            fields.put(key, input);
            content.addView(input);
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(palette.background);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("歌曲元数据")
                .setView(scroll)
                .setNegativeButton("取消", null)
                .setNeutralButton("另存副本", null)
                .setPositiveButton("保存并替换", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(palette.text);
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(palette.accent);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(palette.accent);
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(rounded(
                        palette.surface, palette.border));
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                callback.onSave(SaveMode.COPY, values(fields));
                dialog.dismiss();
            });
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                callback.onSave(SaveMode.REPLACE, values(fields));
                dialog.dismiss();
            });
        });
        dialog.show();
    }

    private static Map<String, String> values(Map<String, EditText> fields) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, EditText> entry : fields.entrySet()) {
            result.put(entry.getKey(), entry.getValue().getText().toString().trim());
        }
        return result;
    }

    private static GradientDrawable rounded(int color, int border) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(6);
        drawable.setStroke(1, border);
        return drawable;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}