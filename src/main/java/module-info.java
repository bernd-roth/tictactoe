module at.co.netconsulting.tictactoe {
    requires javafx.controls;
    requires javafx.fxml;


    opens at.co.netconsulting.tictactoe to javafx.fxml;
    exports at.co.netconsulting.tictactoe;
}