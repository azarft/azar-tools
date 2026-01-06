package kg.azar.gallerytotelegramzip.ui;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;

public final class SceneNavigator {
    private static final SceneNavigator INSTANCE = new SceneNavigator();

    public static SceneNavigator getInstance() {
        return INSTANCE;
    }

    private Stage stage;

    private SceneNavigator() {}

    public void init(Stage stage) {
        this.stage = stage;
    }

    public void goToHome() {
        setRoot("home-view.fxml", "азар инструмент");
    }

    public void goToDcimSorter() {
        setRoot("main-view.fxml", "азар инструмент — Сортировка медиа для Telegram");
    }

    public void goToCompressor() {
        setRoot("compress-view.fxml", "азар инструмент — Компрессор фото");
    }

    public void goToZipEachSubfolder() {
        setRoot("zip-view.fxml", "азар инструмент — Архивировать каждую подпапку");
    }

    private void setRoot(String fxml, String title) {
        if (stage == null) {
            throw new IllegalStateException("SceneNavigator not initialized");
        }

        try {
            URL url = SceneNavigator.class.getResource("/kg/azar/gallerytotelegramzip/" + fxml);
            if (url == null) {
                throw new IllegalStateException("FXML not found: " + fxml);
            }
            Parent root = FXMLLoader.load(url);

            Scene scene;
            if (stage.getScene() == null) {
                scene = new Scene(root, 900, 620);
                stage.setScene(scene);
            } else {
                scene = stage.getScene();
                scene.setRoot(root);
            }

            if (scene.getStylesheets().isEmpty()) {
                var css = SceneNavigator.class.getResource("/kg/azar/gallerytotelegramzip/app.css");
                if (css != null) {
                    scene.getStylesheets().add(css.toExternalForm());
                }
            }

            stage.setTitle(title);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
