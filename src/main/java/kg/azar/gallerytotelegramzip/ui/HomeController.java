package kg.azar.gallerytotelegramzip.ui;

import javafx.fxml.FXML;

public class HomeController {

    @FXML
    private void openDcimSorter() {
        SceneNavigator.getInstance().goToDcimSorter();
    }

    @FXML
    private void openCompressor() {
        SceneNavigator.getInstance().goToCompressor();
    }

    @FXML
    private void openZipEachSubfolder() {
        SceneNavigator.getInstance().goToZipEachSubfolder();
    }
}
