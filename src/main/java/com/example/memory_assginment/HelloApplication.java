package com.example.memory_assginment;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import java.io.IOException;

public class HelloApplication extends Application {
    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader(HelloApplication.class.getResource("hello-view.fxml"));
        Scene scene = new Scene(fxmlLoader.load(), 320, 240);
        stage.setTitle("Hello!");
        stage.setScene(scene);
        stage.show();
    }
}



/**
 * Memory Allocation Simulator — Segmentation
 * Supports First Fit and Best Fit allocation algorithms.
 * OS regions = dark gray | Holes = light gray | Processes = user-chosen color
 *
 * Compile:  javac MemorySimulator.java
 * Run:      java  MemorySimulator
 */
