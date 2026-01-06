package kg.azar.gallerytotelegramzip;

import javafx.application.Application;
import javafx.stage.Stage;

public class HelloApplication extends Application {
    @Override
    public void start(Stage stage) {
        kg.azar.gallerytotelegramzip.ui.SceneNavigator.getInstance().init(stage);
        stage.setMinWidth(820);
        stage.setMinHeight(560);
        kg.azar.gallerytotelegramzip.ui.SceneNavigator.getInstance().goToHome();
        stage.show();
    }

    public static void main(String[] args) {
        launch();
    }
}