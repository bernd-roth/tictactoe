package at.co.netconsulting.tictactoe;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.List;

public class HelloApplication extends Application {

    private TextArea textArea;
    private Label statsLabel;
    private Label playingLabel;
    private final Label[][] boardLabels = new Label[3][3];
    private Button generateButton;
    private Button playButton;
    private Button pauseButton;
    private Button stopButton;
    private Spinner<Integer> gameSpinner;
    private Slider speedSlider;
    private Label speedValueLabel;
    private ProgressBar progressBar;

    private final List<int[]> allGameMoves = new ArrayList<>();
    private final List<String> allGameStrings = new ArrayList<>();

    private volatile boolean playing = false;
    private volatile boolean paused = false;
    private volatile boolean stopRequested = false;
    private volatile int playSpeedMs = 500;
    private int currentGameIndex = 0;
    private int currentMoveIndex = 0;
    private Thread playbackThread;
    private final Object pauseLock = new Object();

    @Override
    public void start(Stage stage) {
        generateButton = new Button("Generate All Games");
        generateButton.setOnAction(e -> generateGames());

        progressBar = new ProgressBar(0);
        progressBar.setPrefWidth(200);
        progressBar.setVisible(false);

        statsLabel = new Label("Click 'Generate All Games' to start");

        HBox topBar = new HBox(10, generateButton, progressBar, statsLabel);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(10));

        // Playback controls
        playButton = new Button("\u25B6 Play");
        pauseButton = new Button("\u23F8 Pause");
        stopButton = new Button("\u23F9 Stop");
        playButton.setOnAction(e -> startPlayback());
        pauseButton.setOnAction(e -> togglePause());
        stopButton.setOnAction(e -> stopPlayback());
        playButton.setDisable(true);
        pauseButton.setDisable(true);
        stopButton.setDisable(true);

        speedSlider = new Slider(10, 2000, 500);
        speedSlider.setPrefWidth(200);
        speedSlider.setShowTickLabels(true);
        speedSlider.setShowTickMarks(true);
        speedSlider.setMajorTickUnit(500);
        speedSlider.setMinorTickCount(4);
        speedValueLabel = new Label("500 ms");
        speedSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            playSpeedMs = newVal.intValue();
            speedValueLabel.setText(newVal.intValue() + " ms");
        });

        Label speedLabel = new Label("Speed:");
        HBox playbackBar = new HBox(10, playButton, pauseButton, stopButton,
                new Separator(), speedLabel, speedSlider, speedValueLabel);
        playbackBar.setAlignment(Pos.CENTER_LEFT);
        playbackBar.setPadding(new Insets(5, 10, 5, 10));

        playingLabel = new Label("");
        playingLabel.setFont(Font.font("SansSerif", 14));
        playingLabel.setPadding(new Insets(0, 10, 0, 10));

        // Board grid
        GridPane boardGrid = new GridPane();
        boardGrid.setHgap(5);
        boardGrid.setVgap(5);
        boardGrid.setAlignment(Pos.CENTER);

        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                Label cell = new Label("");
                cell.setFont(Font.font("Monospaced", 48));
                cell.setPrefSize(80, 80);
                cell.setAlignment(Pos.CENTER);
                cell.setStyle(cellStyle('.', false));
                boardLabels[r][c] = cell;
                boardGrid.add(cell, c, r);
            }
        }

        // Game navigation spinner
        gameSpinner = new Spinner<>(1, 1, 1);
        gameSpinner.setPrefWidth(150);
        gameSpinner.setEditable(true);
        gameSpinner.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && !playing) {
                showFinalBoard(newVal - 1);
            }
        });

        Label gameLabel = new Label("Jump to game #:");
        HBox navBar = new HBox(10, gameLabel, gameSpinner);
        navBar.setAlignment(Pos.CENTER);
        navBar.setPadding(new Insets(5));

        VBox boardSection = new VBox(10, boardGrid, navBar);
        boardSection.setAlignment(Pos.CENTER);
        boardSection.setPadding(new Insets(10));

        // TextArea
        textArea = new TextArea();
        textArea.setEditable(false);
        textArea.setFont(Font.font("Monospaced", 12));
        textArea.setWrapText(false);
        VBox.setVgrow(textArea, Priority.ALWAYS);

        VBox root = new VBox(5, topBar, playbackBar, playingLabel, boardSection, textArea);
        root.setPadding(new Insets(10));

        Scene scene = new Scene(root, 900, 800);
        stage.setTitle("TicTacToe - All Possible Games");
        stage.setScene(scene);
        stage.show();
    }

    // ── Generation ──────────────────────────────────────────────────

    private void generateGames() {
        generateButton.setDisable(true);
        playButton.setDisable(true);
        progressBar.setVisible(true);
        progressBar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
        statsLabel.setText("Generating all possible games...");
        textArea.clear();
        allGameMoves.clear();
        allGameStrings.clear();

        Thread thread = new Thread(() -> {
            List<int[]> movesList = new ArrayList<>();
            char[] board = new char[9];
            for (int i = 0; i < 9; i++) board[i] = '.';
            List<Integer> currentMoves = new ArrayList<>();

            generate(board, 'X', currentMoves, movesList);

            // Build display strings and stats
            int xWins = 0, oWins = 0, draws = 0;
            List<String> strings = new ArrayList<>(movesList.size());
            StringBuilder sb = new StringBuilder();

            for (int g = 0; g < movesList.size(); g++) {
                int[] moves = movesList.get(g);
                String boardStr = movesToBoardString(moves);
                strings.add(boardStr);

                char[] b = boardStr.toCharArray();
                if (checkWin(b, 'X')) xWins++;
                else if (checkWin(b, 'O')) oWins++;
                else draws++;

                sb.append("Game ").append(g + 1).append(": ").append(boardStr);
                if (g < movesList.size() - 1) sb.append('\n');
            }

            final int fx = xWins, fo = oWins, fd = draws;
            final String output = sb.toString();

            Platform.runLater(() -> {
                allGameMoves.addAll(movesList);
                allGameStrings.addAll(strings);
                textArea.setText(output);
                statsLabel.setText(String.format(
                        "Total: %,d  |  X wins: %,d  |  O wins: %,d  |  Draws: %,d",
                        movesList.size(), fx, fo, fd));
                progressBar.setVisible(false);
                generateButton.setDisable(false);
                playButton.setDisable(false);

                SpinnerValueFactory.IntegerSpinnerValueFactory svf =
                        new SpinnerValueFactory.IntegerSpinnerValueFactory(
                                1, Math.max(1, movesList.size()), 1);
                gameSpinner.setValueFactory(svf);
                showFinalBoard(0);
            });
        });
        thread.setDaemon(true);
        thread.start();
    }

    private void generate(char[] board, char player, List<Integer> moves, List<int[]> results) {
        for (int i = 0; i < 9; i++) {
            if (board[i] == '.') {
                board[i] = player;
                moves.add(i);

                if (checkWin(board, player)) {
                    results.add(moves.stream().mapToInt(Integer::intValue).toArray());
                } else if (isFull(board)) {
                    results.add(moves.stream().mapToInt(Integer::intValue).toArray());
                } else {
                    generate(board, player == 'X' ? 'O' : 'X', moves, results);
                }

                moves.remove(moves.size() - 1);
                board[i] = '.';
            }
        }
    }

    // ── Playback ────────────────────────────────────────────────────

    private void startPlayback() {
        if (allGameMoves.isEmpty()) return;

        if (paused) {
            togglePause();
            return;
        }

        if (playing) return;

        playing = true;
        paused = false;
        stopRequested = false;
        currentGameIndex = 0;
        currentMoveIndex = 0;

        playButton.setDisable(true);
        pauseButton.setDisable(false);
        stopButton.setDisable(false);
        generateButton.setDisable(true);
        gameSpinner.setDisable(true);

        playbackThread = new Thread(() -> {
            while (!stopRequested && currentGameIndex < allGameMoves.size()) {
                int[] moves = allGameMoves.get(currentGameIndex);
                final int gameIdx = currentGameIndex;

                // Clear board for the new game
                Platform.runLater(() -> {
                    clearBoard();
                    playingLabel.setText(String.format("Playing Game %,d of %,d  (Move 0/%d)",
                            gameIdx + 1, allGameMoves.size(), moves.length));
                });
                sleep(playSpeedMs);

                // Play each move
                currentMoveIndex = 0;
                while (currentMoveIndex < moves.length && !stopRequested) {
                    checkPause();
                    if (stopRequested) break;

                    final int moveIdx = currentMoveIndex;
                    final int cell = moves[moveIdx];
                    final char player = (moveIdx % 2 == 0) ? 'X' : 'O';
                    final boolean isLastMove = (moveIdx == moves.length - 1);

                    Platform.runLater(() -> {
                        int r = cell / 3, c = cell % 3;
                        boardLabels[r][c].setText(String.valueOf(player));
                        boardLabels[r][c].setStyle(cellStyle(player, true));

                        // Remove highlight from previous move
                        if (moveIdx > 0) {
                            int prevCell = moves[moveIdx - 1];
                            int pr = prevCell / 3, pc = prevCell % 3;
                            char prevPlayer = ((moveIdx - 1) % 2 == 0) ? 'X' : 'O';
                            boardLabels[pr][pc].setStyle(cellStyle(prevPlayer, false));
                        }

                        String outcome = "";
                        if (isLastMove) {
                            char[] b = new char[9];
                            java.util.Arrays.fill(b, '.');
                            for (int m = 0; m <= moveIdx; m++) {
                                b[moves[m]] = (m % 2 == 0) ? 'X' : 'O';
                            }
                            if (checkWin(b, 'X')) outcome = "  \u2192 X wins!";
                            else if (checkWin(b, 'O')) outcome = "  \u2192 O wins!";
                            else outcome = "  \u2192 Draw!";
                        }

                        playingLabel.setText(String.format(
                                "Playing Game %,d of %,d  (Move %d/%d)%s",
                                gameIdx + 1, allGameMoves.size(),
                                moveIdx + 1, moves.length, outcome));
                    });

                    currentMoveIndex++;
                    sleep(playSpeedMs);
                }

                if (stopRequested) break;

                // Pause between games — hold the final board a bit longer
                sleep(playSpeedMs * 2);

                currentGameIndex++;
            }

            Platform.runLater(() -> {
                playing = false;
                paused = false;
                playButton.setDisable(false);
                pauseButton.setDisable(true);
                stopButton.setDisable(true);
                generateButton.setDisable(false);
                gameSpinner.setDisable(false);
                if (!stopRequested) {
                    playingLabel.setText("Playback finished.");
                }
            });
        });
        playbackThread.setDaemon(true);
        playbackThread.start();
    }

    private void togglePause() {
        if (!playing) return;
        paused = !paused;
        if (paused) {
            pauseButton.setText("\u25B6 Resume");
            playButton.setDisable(true);
            playingLabel.setText(playingLabel.getText() + "  [PAUSED]");
        } else {
            pauseButton.setText("\u23F8 Pause");
            synchronized (pauseLock) {
                pauseLock.notifyAll();
            }
        }
    }

    private void stopPlayback() {
        stopRequested = true;
        paused = false;
        synchronized (pauseLock) {
            pauseLock.notifyAll();
        }
        playing = false;
        playButton.setDisable(false);
        pauseButton.setDisable(true);
        pauseButton.setText("\u23F8 Pause");
        stopButton.setDisable(true);
        generateButton.setDisable(false);
        gameSpinner.setDisable(false);
        playingLabel.setText("Playback stopped.");
    }

    private void checkPause() {
        synchronized (pauseLock) {
            while (paused && !stopRequested) {
                try {
                    pauseLock.wait();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private void sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ── Board display helpers ───────────────────────────────────────

    private void clearBoard() {
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                boardLabels[r][c].setText("");
                boardLabels[r][c].setStyle(cellStyle('.', false));
            }
        }
    }

    private void showFinalBoard(int index) {
        if (index < 0 || index >= allGameStrings.size()) return;
        String game = allGameStrings.get(index);
        for (int i = 0; i < 9; i++) {
            int r = i / 3, c = i % 3;
            char ch = game.charAt(i);
            boardLabels[r][c].setText(ch == '.' ? "" : String.valueOf(ch));
            boardLabels[r][c].setStyle(cellStyle(ch, false));
        }
        playingLabel.setText("");
    }

    private String cellStyle(char ch, boolean highlighted) {
        String color = switch (ch) {
            case 'X' -> "-fx-text-fill: #1565C0;";
            case 'O' -> "-fx-text-fill: #C62828;";
            default -> "-fx-text-fill: black;";
        };
        String bg = highlighted
                ? "-fx-background-color: #FFF9C4;"
                : "-fx-background-color: #F5F5F5;";
        return "-fx-border-color: #424242; -fx-border-width: 2; "
                + "-fx-font-weight: bold; " + color + " " + bg;
    }

    // ── Game logic ──────────────────────────────────────────────────

    private String movesToBoardString(int[] moves) {
        char[] board = new char[9];
        for (int i = 0; i < 9; i++) board[i] = '.';
        for (int m = 0; m < moves.length; m++) {
            board[moves[m]] = (m % 2 == 0) ? 'X' : 'O';
        }
        return new String(board);
    }

    private boolean checkWin(char[] b, char p) {
        return (b[0] == p && b[1] == p && b[2] == p)
            || (b[3] == p && b[4] == p && b[5] == p)
            || (b[6] == p && b[7] == p && b[8] == p)
            || (b[0] == p && b[3] == p && b[6] == p)
            || (b[1] == p && b[4] == p && b[7] == p)
            || (b[2] == p && b[5] == p && b[8] == p)
            || (b[0] == p && b[4] == p && b[8] == p)
            || (b[2] == p && b[4] == p && b[6] == p);
    }

    private boolean isFull(char[] board) {
        for (char c : board) {
            if (c == '.') return false;
        }
        return true;
    }
}
