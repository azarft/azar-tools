module kg.azar.gallerytotelegramzip {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.web;

    requires java.desktop;

    requires org.controlsfx.controls;
    requires com.dlsc.formsfx;
    requires net.synedra.validatorfx;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.bootstrapfx.core;
    requires eu.hansolo.tilesfx;
    requires com.almasb.fxgl.all;


    requires org.slf4j;
    requires metadata.extractor;

    opens kg.azar.gallerytotelegramzip to javafx.fxml;
    opens kg.azar.gallerytotelegramzip.ui to javafx.fxml;

    exports kg.azar.gallerytotelegramzip;
    exports kg.azar.gallerytotelegramzip.ui;
    exports kg.azar.gallerytotelegramzip.service;
}