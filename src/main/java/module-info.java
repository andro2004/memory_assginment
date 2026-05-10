module com.example.memory_assginment {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.desktop;


    opens com.example.memory_assginment to javafx.fxml;
    exports com.example.memory_assginment;
}