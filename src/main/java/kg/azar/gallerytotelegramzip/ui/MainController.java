package kg.azar.gallerytotelegramzip.ui;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import kg.azar.gallerytotelegramzip.service.DcimSortJob;
import kg.azar.gallerytotelegramzip.service.SortOptions;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public class MainController {

    @FXML private TextField sourceField;

    @FXML private TextField targetField;

    @FXML private Button startButton;
    @FXML private Button cancelButton;

    @FXML private ProgressBar progressBar;
    @FXML private Label statusLabel;

    @FXML private TextArea logArea;

    @FXML private Slider sizeLimitSlider;
    @FXML private Label sizeLimitLabel;

    @FXML private javafx.scene.control.ProgressBar scanLoader;
    @FXML private javafx.scene.control.Label scanLabel;

    @FXML private javafx.scene.control.ProgressBar photoLoader;
    @FXML private javafx.scene.control.Label photoLabel;

    @FXML private javafx.scene.control.ProgressBar videoLoader;
    @FXML private javafx.scene.control.Label videoLabel;

    @FXML private javafx.scene.control.ProgressBar otherLoader;
    @FXML private javafx.scene.control.Label otherLabel;

    private volatile Task<Void> runningTask;
    private final StringProperty currentStatusText = new SimpleStringProperty("Готово");

    @FXML
    private void initialize() {
        progressBar.setProgress(0);
        statusLabel.textProperty().unbind();
        statusLabel.textProperty().bind(currentStatusText);
        logArea.setText("");

        cancelButton.setDisable(true);

        // hide all stage indicators by default
        hideNode(scanLoader);
        hideNode(scanLabel);
        hideNode(photoLoader);
        hideNode(photoLabel);
        hideNode(videoLoader);
        hideNode(videoLabel);
        hideNode(otherLoader);
        hideNode(otherLabel);

        if (sizeLimitSlider != null && sizeLimitLabel != null) {
            updateSizeLimitLabel(sizeLimitSlider.getValue());
            sizeLimitSlider.valueProperty().addListener((obs, ov, nv) -> updateSizeLimitLabel(nv.doubleValue()));
        }
    }

    private void updateSizeLimitLabel(double gb) {
        double rounded = Math.round(gb * 10.0) / 10.0;
        sizeLimitLabel.setText(String.format(java.util.Locale.ROOT, "%.1f GB", rounded));
    }

    @FXML
    private void onBrowseSource() {
        chooseDirectoryAndSet(sourceField, "Выберите папку-источник");
    }

    @FXML
    private void onBrowseTarget() {
        chooseDirectoryAndSet(targetField, "Выберите папку назначения");
    }

    @FXML
    private void onStart() {
        if (runningTask != null) {
            return;
        }

        String sourceText = Objects.toString(sourceField.getText(), "").trim();
        String targetText = Objects.toString(targetField.getText(), "").trim();

        if (sourceText.isEmpty() || targetText.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Нужно выбрать папку-источник и папку назначения.");
            return;
        }

        Path source = Path.of(sourceText);
        Path target = Path.of(targetText);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                Platform.runLater(() -> logArea.setText(""));

                if (!Files.isDirectory(source)) {
                    throw new IllegalArgumentException("Source не папка: " + source);
                }
                if (target.normalize().startsWith(source.normalize())) {
                    throw new IllegalArgumentException("Папка назначения не должна быть внутри папки-источника");
                }

                double gb = sizeLimitSlider != null ? sizeLimitSlider.getValue() : 2.0;
                long maxBytes = Math.max(1, (long) (gb * 1024d * 1024d * 1024d));
                SortOptions options = new SortOptions(maxBytes);

                DcimSortJob.run(source, target, options,
                        (p, msg) -> {
                            updateProgress(p, 1.0);
                            updateMessage(msg);
                        },
                        this::appendLog,
                        this::isCancelled);

                return null;
            }

            private void appendLog(String line) {
                Platform.runLater(() -> {
                    if (!logArea.getText().isEmpty()) {
                        logArea.appendText(System.lineSeparator());
                    }
                    logArea.appendText(line);
                });
            }
        };

        wireTaskToUi(task);
        runningTask = task;
        Thread t = new Thread(task, "azar-tool-worker");
        t.setDaemon(true);
        t.start();
    }

    @FXML
    private void onCancel() {
        Task<Void> task = runningTask;
        if (task != null) {
            task.cancel();
        }
    }

    @FXML
    private void onBack() {
        if (runningTask != null) {
            showAlert(Alert.AlertType.WARNING, "Сначала дождитесь завершения задачи или нажмите Отмена.");
            return;
        }
        SceneNavigator.getInstance().goToHome();
    }

    private void chooseDirectoryAndSet(TextField field, String title) {
        Window window = field.getScene() != null ? field.getScene().getWindow() : null;
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        File selected = chooser.showDialog(window);
        if (selected != null) {
            field.setText(selected.getAbsolutePath());
        }
    }

    private void wireTaskToUi(Task<Void> task) {
        progressBar.progressProperty().bind(task.progressProperty());

        // stage parsing: expect "STAGE|message"
        task.messageProperty().addListener((obs, ov, nv) -> {
            String msg = nv == null ? "" : nv;
            String stage = "";
            String text = msg;
            int idx = msg.indexOf('|');
            if (idx > 0) {
                stage = msg.substring(0, idx);
                text = msg.substring(idx + 1);
            }
            final String finalText = text;
            Platform.runLater(() -> currentStatusText.set(finalText));
            updateStage(stage, task);
        });

        startButton.setDisable(true);
        cancelButton.setDisable(false);

        // initial stage from current message
        updateStage("SCAN", task);

        task.setOnSucceeded(e -> cleanupAfterTask());
        task.setOnCancelled(e -> cleanupAfterTask());
        task.setOnFailed(e -> {
            Throwable ex = task.getException();
            cleanupAfterTask();
            showAlert(Alert.AlertType.ERROR, "Ошибка: " + (ex != null ? ex.getMessage() : "unknown"));
        });
    }

    private void updateStage(String stage, Task<Void> task) {
        // hide all
        hideNode(scanLoader);
        hideNode(scanLabel);
        hideNode(photoLoader);
        hideNode(photoLabel);
        hideNode(videoLoader);
        hideNode(videoLabel);
        hideNode(otherLoader);
        hideNode(otherLabel);

        // unbind progress of all loaders
        unbindLoader(scanLoader);
        unbindLoader(photoLoader);
        unbindLoader(videoLoader);
        unbindLoader(otherLoader);

        javafx.scene.control.ProgressBar active = null;
        javafx.scene.Node activeLabel = null;

        switch (stage) {
            case "PHOTO" -> { active = photoLoader; activeLabel = photoLabel; }
            case "VIDEO" -> { active = videoLoader; activeLabel = videoLabel; }
            case "OTHER" -> { active = otherLoader; activeLabel = otherLabel; }
            default -> { active = scanLoader; activeLabel = scanLabel; }
        }

        showNode(active);
        showNode(activeLabel);
        if (active != null) {
            active.progressProperty().bind(task.progressProperty());
        }
    }

    private void unbindLoader(javafx.scene.control.ProgressBar pb) {
        if (pb == null) return;
        try {
            pb.progressProperty().unbind();
        } catch (Exception ignored) {
        }
        pb.setProgress(-1);
    }

    private void cleanupAfterTask() {
        runningTask = null;

        progressBar.progressProperty().unbind();
        progressBar.setProgress(0);
        currentStatusText.set("Готово");

        startButton.setDisable(false);
        cancelButton.setDisable(true);

        // hide all stage loaders
        hideNode(scanLoader);
        hideNode(scanLabel);
        hideNode(photoLoader);
        hideNode(photoLabel);
        hideNode(videoLoader);
        hideNode(videoLabel);
        hideNode(otherLoader);
        hideNode(otherLabel);

        unbindLoader(scanLoader);
        unbindLoader(photoLoader);
        unbindLoader(videoLoader);
        unbindLoader(otherLoader);
    }

    private static void hideNode(javafx.scene.Node n) {
        if (n == null) return;
        n.setManaged(true);
        n.setVisible(true);
        n.setOpacity(0.0);
    }

    private static void showNode(javafx.scene.Node n) {
        if (n == null) return;
        n.setManaged(true);
        n.setVisible(true);
        n.setOpacity(1.0);
    }

    private void showAlert(Alert.AlertType type, String content) {
        Alert alert = new Alert(type);
        alert.setTitle("azar tool");
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }
}
