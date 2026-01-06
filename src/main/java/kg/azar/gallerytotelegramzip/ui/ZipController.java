package kg.azar.gallerytotelegramzip.ui;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import kg.azar.gallerytotelegramzip.service.ZipEachSubfolderService;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public class ZipController {

    @FXML private TextField rootField;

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
        logArea.setText("");

        if (loader != null) {
            loader.setVisible(false);
            loader.setManaged(false);
        }
    }

    @FXML
    private void onBrowseRoot() {
        Window window = rootField.getScene() != null ? rootField.getScene().getWindow() : null;
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Выберите папку");
        File selected = chooser.showDialog(window);
        if (selected != null) {
            rootField.setText(selected.getAbsolutePath());
        }
    }

    @FXML
    private void onStart() {
        if (runningTask != null) return;

        String rootText = Objects.toString(rootField.getText(), "").trim();
        if (rootText.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Выберите папку.");
            return;
        }

        Path root = Path.of(rootText);
        if (!Files.isDirectory(root)) {
            showAlert(Alert.AlertType.ERROR, "Папка не найдена: " + root);
            return;
        }

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                Platform.runLater(() -> logArea.setText(""));

                ZipEachSubfolderService.zipEachDirectChildFolder(root,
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
        Thread t = new Thread(task, "azar-tool-zip");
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
