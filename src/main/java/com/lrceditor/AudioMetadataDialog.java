package com.lrceditor;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** 查看和编辑当前音频文件的常用元数据。 */
public final class AudioMetadataDialog {
    public enum SaveMode { REPLACE, COPY }

    public static final class Result {
        public final SaveMode mode;
        public final File target;
        public final Map<String, String> values;

        Result(SaveMode mode, File target, Map<String, String> values) {
            this.mode = mode;
            this.target = target;
            this.values = values;
        }
    }

    private AudioMetadataDialog() {
    }

    public static Result show(Stage owner, File audio,
                              Map<String, String> metadata, boolean dark) {
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("歌曲元数据");

        String textColor = dark ? "#e2e8f0" : "#1f2937";
        String mutedColor = dark ? "#94a3b8" : "#64748b";
        String fieldColor = dark ? "#0f172a" : "#ffffff";
        String borderColor = dark ? "#334155" : "#cbd5e1";
        String fieldStyle = "-fx-control-inner-background:" + fieldColor + ";"
                + "-fx-background-color:" + fieldColor + ";"
                + "-fx-text-fill:" + textColor + ";"
                + "-fx-prompt-text-fill:" + mutedColor + ";"
                + "-fx-border-color:" + borderColor + ";"
                + "-fx-border-radius:5;-fx-background-radius:5;"
                + "-fx-font-size:14px;";

        Label fileLabel = new Label(audio.getName());
        fileLabel.setTextFill(Color.web(textColor));
        fileLabel.setStyle("-fx-font-size:17px;-fx-font-weight:700;");
        Label note = new Label(
                "元数据通过音频流复制写入，不会重新编码音频。"
                        + "“保存并替换原文件”只更新容器标签；如需保守操作可选择“另存副本”。");
        note.setTextFill(Color.web(mutedColor));
        note.setWrapText(true);
        note.setStyle("-fx-font-size:12px;");

        Map<String, TextField> fields = new LinkedHashMap<>();
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        int row = 0;
        for (String[] field : AudioMetadata.EDITABLE_FIELDS) {
            String key = field[0];
            Label label = new Label(field[1]);
            label.setTextFill(Color.web(textColor));
            label.setStyle("-fx-font-size:13px;");
            label.setMinWidth(100);
            TextField input = new TextField(metadata.getOrDefault(key, ""));
            input.setStyle(fieldStyle);
            GridPane.setHgrow(input, Priority.ALWAYS);
            grid.add(label, 0, row);
            grid.add(input, 1, row);
            fields.put(key, input);
            row++;
        }

        Button cancel = new Button("取消");
        Button copy = new Button("另存副本…");
        Button replace = new Button("保存并替换原文件");
        replace.setDefaultButton(false);
        HBox actions = new HBox(8, cancel, copy, replace);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(12, 0, 0, 0));

        VBox root = new VBox(12, fileLabel, note, grid, actions);
        root.setPadding(new Insets(18));
        root.getStyleClass().addAll("video-export-root", "metadata-editor-root");
        if (dark) root.getStyleClass().add("theme-dark");
        root.setStyle(dark ? "-fx-background-color:#0b1120;"
                : "-fx-background-color:#f3f5f7;");
        VBox.setVgrow(grid, Priority.ALWAYS);

        Result[] result = {null};
        cancel.setOnAction(event -> stage.close());
        copy.setOnAction(event -> {
            File target = chooseCopyTarget(stage, audio);
            if (target == null) return;
            result[0] = new Result(SaveMode.COPY, target, readValues(fields));
            stage.close();
        });
        replace.setOnAction(event -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "将更新原始音频文件的元数据。\n"
                            + "音频流会直接复制，不会重新编码。\n\n"
                            + audio.getAbsolutePath(),
                    ButtonType.OK, ButtonType.CANCEL);
            confirm.initOwner(stage);
            if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
            result[0] = new Result(SaveMode.REPLACE, audio, readValues(fields));
            stage.close();
        });

        Scene scene = new Scene(root, 680, 600);
        java.net.URL css = AudioMetadataDialog.class.getResource("/styles/app.css");
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
        if (dark) {
            java.net.URL darkCss = AudioMetadataDialog.class.getResource(
                    "/styles/dark-theme.css");
            if (darkCss != null) scene.getStylesheets().add(darkCss.toExternalForm());
        }
        stage.setScene(scene);
        stage.setMinWidth(560);
        stage.setMinHeight(500);
        stage.showAndWait();
        return result[0];
    }

    private static Map<String, String> readValues(Map<String, TextField> fields) {
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, TextField> entry : fields.entrySet()) {
            values.put(entry.getKey(), entry.getValue().getText().trim());
        }
        return values;
    }

    private static File chooseCopyTarget(Stage owner, File audio) {
        String ext = AudioMetadata.extension(audio);
        String base = audio.getName();
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        FileChooser chooser = new FileChooser();
        chooser.setTitle("另存带新元数据的音频副本");
        File parent = audio.getAbsoluteFile().getParentFile();
        if (parent != null && parent.isDirectory()) chooser.setInitialDirectory(parent);
        String suffix = ext.isEmpty() ? "" : "." + ext;
        chooser.setInitialFileName(base + " (元数据)" + suffix);
        if (!ext.isEmpty()) {
            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter("音频副本", "*." + ext));
        }
        File selected = chooser.showSaveDialog(owner);
        if (selected == null) return null;
        String chosen = selected.getName().toLowerCase(Locale.ROOT);
        if (!ext.isEmpty() && !chosen.endsWith("." + ext)) {
            selected = new File(selected.getAbsolutePath() + "." + ext);
        }
        return selected;
    }
}