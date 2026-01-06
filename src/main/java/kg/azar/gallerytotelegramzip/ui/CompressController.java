package kg.azar.gallerytotelegramzip.ui;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import kg.azar.gallerytotelegramzip.service.CompressOptions;
import kg.azar.gallerytotelegramzip.service.PhotoCompressService;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public class CompressController {

    @FXML private TextField sourceField;
    @FXML private TextField targetField;

    @FXML private Slider factorSlider;
    @FXML private Label factorLabel;

    @FXML private Button startButton;
    @FXML private Button cancelButton;

    @FXML private ProgressBar progressBar;
    @FXML private Label statusLabel;

    @FXML private TextArea logArea;

    @FXML private javafx.scene.control.ProgressIndicator loader;

    private volatile Task<Void> runningTask;

    @FXML
    private void initialize() {
        cancelButton.setDisable(true);
        progressBar.setProgress(0);
        statusLabel.setText("Готово");

        if (loader != null) {
            loader.setVisible(false);
            loader.setManaged(false);
        }

        factorLabel.setText(((int) factorSlider.getValue()) + "×");
        factorSlider.valueProperty().addListener((obs, ov, nv) -> factorLabel.setText(nv.intValue() + "×"));
    }

    @FXML
    private void onBrowseSource() {
        Window window = sourceField.getScene() != null ? sourceField.getScene().getWindow() : null;
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Выберите папку-источник");
        File selected = chooser.showDialog(window);
        if (selected == null) {
            return;
        }

        Path source = selected.toPath();
        sourceField.setText(source.toString());

        Path target = PhotoCompressService.defaultTargetFor(source);
        targetField.setText(target.toString());
    }

    @FXML
    private void onStart() {
        if (runningTask != null) return;

        String sourceText = Objects.toString(sourceField.getText(), "").trim();
        if (sourceText.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Выберите папку-источник.");
            return;
        }

        Path source = Path.of(sourceText);
        if (!Files.isDirectory(source)) {
            showAlert(Alert.AlertType.ERROR, "Source не папка: " + source);
            return;
        }

        int factor = (int) Math.round(factorSlider.getValue());
        CompressOptions options = new CompressOptions(factor);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                Platform.runLater(() -> logArea.setText(""));

                PhotoCompressService.compressFolder(source, options,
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
        Thread t = new Thread(task, "azar-tool-compress");
        t.setDaemon(true);
        t.start();
    }

    @FXML
    private void onCancel() {
        Task<Void> t = runningTask;
        if (t != null) t.cancel();
    }

    @FXML
    private void onBack() {
        if (runningTask != null) {
            showAlert(Alert.AlertType.WARNING, "Сначала дождитесь завершения или нажмите Отмена.");
            return;
        }
        SceneNavigator.getInstance().goToHome();
    }

    private void wireTaskToUi(Task<Void> task) {
        progressBar.progressProperty().bind(task.progressProperty());
        statusLabel.textProperty().bind(task.messageProperty());
        startButton.setDisable(true);
        cancelButton.setDisable(false);
        if (loader != null) {
            loader.setVisible(true);
            loader.setManaged(true);
        }

        task.setOnSucceeded(e -> cleanupAfterTask());
        task.setOnCancelled(e -> cleanupAfterTask());
        task.setOnFailed(e -> {
            Throwable ex = task.getException();
            cleanupAfterTask();
            showAlert(Alert.AlertType.ERROR, "Ошибка: " + (ex != null ? ex.getMessage() : "unknown"));
        });
    }

    private void cleanupAfterTask() {
        runningTask = null;
        progressBar.progressProperty().unbind();
        statusLabel.textProperty().unbind();
        progressBar.setProgress(0);
        statusLabel.setText("Готово");
        startButton.setDisable(false);
        cancelButton.setDisable(true);
        if (loader != null) {
            loader.setVisible(false);
            loader.setManaged(false);
        }
    }

    private void showAlert(Alert.AlertType type, String content) {
        Alert alert = new Alert(type);
        alert.setTitle("azar tool");
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }
}

