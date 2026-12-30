package com.innovarhealthcare.launcher;

import com.innovarhealthcare.launcher.interfaces.Progress;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import javafx.stage.FileChooser;
import javafx.util.StringConverter;
import javafx.application.Application;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.TreeView;
import javafx.scene.control.TreeItem;
import javafx.scene.control.SelectionModel;
import javafx.scene.control.TextField;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.CheckBox;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TreeCell;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Alert;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextArea;
import javafx.scene.control.cell.TextFieldTreeCell;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Priority;
import javafx.stage.Stage;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.text.Text;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.UUID;

public class BridgeLinkLauncher extends Application implements Progress {
    private static final boolean DEVELOP = false;
    private static final String VERSION = DEVELOP ? "Development 1.3.1.6" : "1.3.1.6";
    private static final String LOG_FILE = "BridgeLinkLauncher-debug.log";
    private static final boolean DEBUG = false;
    private Image LAUNCHER_ICON;
    private Image BRIDGELINK_ICON;

    private final ObservableList<Connection> connectionsList = FXCollections.observableArrayList();

    private TreeView<Connection> connectionsTreeView;
    private SelectionModel<TreeItem<Connection>> treeSelectionModel;

    private TextField filterField;
    private TextField groupTextField;
    private TextField addressTextField;
    private TextField usernameTextField;
    private PasswordField passwordField;
    private Button launchButton;
    private ComboBox<BundledJava> bundledJavaCombo;
    private ComboBox<HeapMemory> heapSizeCombo;
    private TextField jvmOptionsTextField;
    private RadioButton bundledJavaRadio;
    private RadioButton customJavaRadio;
    private TextField customJavaTextField;
    private CheckBox showConsoleCheckBox;
    private CheckBox clearCacheCheckBox;
    private Button iconButton;
    private Text progressText;
    private ProgressBar progressBar;
    private ProgressIndicator progressIndicator;
    private Button cancelButton;
    private CheckBox closeWindowCheckBox;
    private Button newButton;
    private Button saveButton;
    private Button duplicateButton;
    private Button deleteButton;
    private Button importButton;
    private Button exportButton;
    private Thread launchThread;
    private volatile DownloadJNLP currentDownload;
    private volatile boolean isLaunching = false;
    private Stage primaryStage;
    private String appDir;     // Application directory
    private File dataFolder;   // "data" folder within appDir
    private File cacheFolder;  // New "cache" folder within appDir
    private String tempSelectedIcon;  // Temporarily selected icon (before save)

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        LAUNCHER_ICON = new Image("/images/logo.png");
        BRIDGELINK_ICON = new Image("/images/BridgeLink.png");
        stage.setTitle("BridgeLink Administrator Launcher (" + VERSION + ")");

        try {
            stage.getIcons().add(LAUNCHER_ICON);
        } catch (Exception e) {
            // Handle icon loading failure
        }

        initializeDirectories();

        VBox root = new VBox(15);
        root.setPadding(new Insets(15));

        // Connections Section with Buttons
        VBox connectionsSection = new VBox(20);
        connectionsSection.setPadding(new Insets(10));
        connectionsSection.setAlignment(Pos.TOP_CENTER);

        // Table buttons
        HBox tableButtons = new HBox(10);

        filterField = new TextField();
        filterField.setPromptText("Filter connections...");
        filterField.setPrefWidth(200);
        filterField.setMinWidth(200);
        filterField.setMaxWidth(200);
        filterField.textProperty().addListener((obs, oldVal, newVal) -> updateTreeViewWithFilter(newVal));

        newButton = new Button("New");
        newButton.setOnAction(e -> createNewConnection());
        saveButton = new Button("Save");
        saveButton.setOnAction(e -> saveCurrentConnection());
        duplicateButton = new Button("Duplicate");
        duplicateButton.setOnAction(e -> duplicateConnection());
        deleteButton = new Button("Delete");
        deleteButton.setDisable(true);
        deleteButton.setOnAction(e -> deleteCurrentConnection());
        tableButtons.getChildren().addAll(filterField, newButton, saveButton, duplicateButton, deleteButton);
        tableButtons.setAlignment(Pos.CENTER_LEFT);

        // TreeView setup
        connectionsTreeView = new TreeView<>();
        connectionsTreeView.setEditable(true);
        VBox.setVgrow(connectionsTreeView, Priority.ALWAYS);

        // Cell factory for editing names
        connectionsTreeView.setCellFactory(treeView -> {
            TreeCell<Connection> cell = new TextFieldTreeCell<Connection>(new StringConverter<Connection>() {
                @Override
                public String toString(Connection conn) {
                    if (conn == null) return "";
                    if (conn.getAddress() != null) { // Connection node
                        return conn.getName() != null ? conn.getName() : "";
                    } else { // Group node
                        return conn.getGroup() != null ? conn.getGroup() : "Ungrouped";
                    }
                }

                @Override
                public Connection fromString(String string) {
                    TreeItem<Connection> item = connectionsTreeView.getSelectionModel().getSelectedItem();
                    if (item != null && item.getValue() != null && item.getValue().getAddress() != null) {
                        Connection conn = item.getValue();
                        conn.setName(string);
                        return conn;
                    }
                    return null;
                }
            }) {
                @Override
                public void updateItem(Connection item, boolean empty) {
                    super.updateItem(item, empty);
                    if (item != null && !empty && item.getIcon() != null && !item.getIcon().trim().isEmpty()) {
                        String iconName = item.getIcon();
                        Image iconImage = null;
                        
                        // Check if it's BridgeLink.png, load from /images/ resource
                        if (iconName.equals("BridgeLink.png")) {
                            try {
                                iconImage = new Image(getClass().getResourceAsStream("/images/BridgeLink.png"));
                            } catch (Exception e) {
                                // Fallback to default icon if resource fails
                            }
                        } else {
                            // Load from data/icons folder for other icons
                            File icon = new File(new File(dataFolder, "icons"), iconName);
                            if (icon.exists()) {
                                try {
                                    iconImage = new Image(icon.toURI().toString());
                                } catch (Exception e) {
                                    // Failed to load file icon
                                }
                            }
                        }
                        
                        if (iconImage != null) {
                            ImageView value = new ImageView(iconImage);
                            value.setPreserveRatio(true);
                            value.setFitHeight(15);
                            setGraphic(value);
                        } else {
                            setGraphic(null);
                        }
                    } else {
                        setGraphic(null);
                    }
                }
            };

            cell.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !cell.isEmpty()) {
                    Connection conn = cell.getItem();
                    if (conn != null && conn.getAddress() != null) { // Only edit connections, not groups
                        cell.startEdit();
                    }
                }
            });
            return cell;
        });

        // Handle edit commit
        connectionsTreeView.setOnEditCommit(event -> {
            Connection conn = event.getNewValue();
            if (conn != null && conn.getAddress() != null) {
                String newName = StringUtils.trim(conn.getName());
                boolean exists = connectionsList.stream().anyMatch(c ->
                        !StringUtils.equals(c.getId(), conn.getId()) &&
                                StringUtils.equalsIgnoreCase(c.getName(), newName));
                if (!exists) {
                    conn.setName(newName);
                    saveConnections();
                }
                updateTreeView();
            }
        });

        connectionsList.addAll(loadConnections());

        // Build tree structure
        TreeItem<Connection> rootTree = new TreeItem<>(null);
        rootTree.setExpanded(true);
        connectionsTreeView.setRoot(rootTree);
        connectionsTreeView.setShowRoot(false);

        updateTreeView();

        // Selection model
        treeSelectionModel = connectionsTreeView.getSelectionModel(); // Corrected type usage
        treeSelectionModel.selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            Connection selectedConn = newVal != null ? newVal.getValue() : null;
            boolean isConnection = selectedConn != null && selectedConn.getAddress() != null;

            // Only clear temporary icon when switching to a different connection
            Connection oldConn = oldVal != null ? oldVal.getValue() : null;
            boolean connectionChanged = selectedConn != oldConn;
            if (connectionChanged) {
                tempSelectedIcon = null;
            }

            if (isConnection) {
                updateUIFromConnection(selectedConn);
            } else {
                groupTextField.setText("");
                addressTextField.setText("");
                usernameTextField.setText("");
                passwordField.setText("");
                showConsoleCheckBox.setSelected(false);
                bundledJavaCombo.getSelectionModel().select(0);
                heapSizeCombo.getSelectionModel().select(1);
                jvmOptionsTextField.setText("");
                clearCacheCheckBox.setSelected(false);
                // Reset radio buttons to bundled and update control states
                bundledJavaRadio.setSelected(true);
                customJavaTextField.setText("");
                updateJavaControlStates();
            }

            saveButton.setDisable(true);
            duplicateButton.setDisable(!isConnection);
            deleteButton.setDisable(!isConnection);
            launchButton.setDisable(!isConnection);
            groupTextField.setDisable(!isConnection);
            addressTextField.setDisable(!isConnection);
            usernameTextField.setDisable(!isConnection);
            passwordField.setDisable(!isConnection);
            jvmOptionsTextField.setDisable(!isConnection);
            showConsoleCheckBox.setDisable(!isConnection);

            // Don't directly control bundledJavaCombo and customJavaTextField here
            // Let updateJavaControlStates() handle them based on radio button selection
            // But disable radio buttons if no connection is selected
            bundledJavaRadio.setDisable(!isConnection);
            customJavaRadio.setDisable(!isConnection);
            
            // Only if no connection is selected, disable both Java controls
            if (!isConnection) {
                bundledJavaCombo.setDisable(true);
                heapSizeCombo.setDisable(true);
                customJavaTextField.setDisable(true);
            } else {
                heapSizeCombo.setDisable(false);
                // Let updateJavaControlStates() handle bundledJavaCombo and customJavaTextField
            }

            exportButton.setDisable(connectionsList.isEmpty());
        });

        // Right buttons
        VBox rightButtons = new VBox(10);
        importButton = new Button("Import");
        importButton.setOnAction(e -> importConnections());
        exportButton = new Button("Export");
        exportButton.setOnAction(e -> exportConnections());
        exportButton.setDisable(true);
        rightButtons.getChildren().addAll(importButton, exportButton);
        rightButtons.setAlignment(Pos.TOP_CENTER);

        HBox tableArea = new HBox(10);
        tableArea.getChildren().addAll(connectionsTreeView, rightButtons);
        HBox.setHgrow(connectionsTreeView, Priority.ALWAYS);

        connectionsSection.getChildren().addAll(tableButtons, tableArea);

        // Configuration Section (Modified: Java Home and Max Heap Size on same line)
        VBox configBox = new VBox(10);

        // Group row
        HBox groupRow = new HBox(10);
        Label groupLabel = new Label("Group:");
        groupTextField = new TextField();
        groupTextField.textProperty().addListener((obs, oldVal, newVal) -> updateSaveButtonState());
        groupRow.getChildren().addAll(groupLabel, groupTextField);
        HBox.setHgrow(groupTextField, Priority.ALWAYS);

        // Address row
        HBox addressRow = new HBox(10);
        Label addressLabel = new Label("Address:");
        addressTextField = new TextField("https://localhost:8443");
        addressTextField.textProperty().addListener((obs, oldVal, newVal) -> updateSaveButtonState());
        addressRow.getChildren().addAll(addressLabel, addressTextField);
        HBox.setHgrow(addressTextField, Priority.ALWAYS);

        // Credential row
        HBox credentialsRow = new HBox(10);
        Label usernameLabel = new Label("Username:");
        usernameTextField = new TextField();
        usernameTextField.textProperty().addListener((obs, oldVal, newVal) -> updateSaveButtonState());
        Label passwordLabel = new Label("Password:");
        passwordField = new PasswordField();
        passwordField.textProperty().addListener((obs, oldVal, newVal) -> updateSaveButtonState());
        credentialsRow.getChildren().addAll(usernameLabel, usernameTextField, passwordLabel, passwordField);
        HBox.setHgrow(usernameTextField, Priority.ALWAYS);
        HBox.setHgrow(passwordField, Priority.ALWAYS);

        // Java Config rows
        // Java Home row with radio buttons, combo box, and text field
        HBox javaHomeRow = new HBox(10);
        Label javaHomeLabel = new Label("Java Home:");
        ToggleGroup javaTypeGroup = new ToggleGroup();
        bundledJavaRadio = new RadioButton("Bundled");
        bundledJavaRadio.setToggleGroup(javaTypeGroup);
        bundledJavaRadio.setSelected(true);
        customJavaRadio = new RadioButton("Custom");
        customJavaRadio.setToggleGroup(javaTypeGroup);
        
        bundledJavaCombo = new ComboBox<>(FXCollections.observableArrayList(
                new BundledJava("", "Java 17"),
                new BundledJava("", "Java 8")
        ));
        bundledJavaCombo.getSelectionModel().select(0);
        bundledJavaCombo.setOnAction(e -> updateSaveButtonState());

        // Custom Java text field
        customJavaTextField = new TextField();
        customJavaTextField.setPromptText("Enter custom Java home path (e.g., /usr/lib/jvm/java-11)");
        customJavaTextField.setDisable(true); // Start disabled
        customJavaTextField.textProperty().addListener((obs, oldVal, newVal) -> updateSaveButtonState());

        javaHomeRow.getChildren().addAll(javaHomeLabel, bundledJavaRadio, customJavaRadio, bundledJavaCombo, customJavaTextField);
        HBox.setHgrow(bundledJavaCombo, Priority.ALWAYS);
        HBox.setHgrow(customJavaTextField, Priority.ALWAYS);

        // Heap Size row
        HBox heapSizeRow = new HBox(10);
        Label heapSizeLabel = new Label("Max Heap Size:");
        heapSizeCombo = new ComboBox<>(FXCollections.observableArrayList(
                new HeapMemory("256m", "256 MB"),
                new HeapMemory("512m", "512 MB"),
                new HeapMemory("1g", "1 GB"),
                new HeapMemory("2g", "2 GB"),
                new HeapMemory("4g", "4 GB")
        ));
        heapSizeCombo.getSelectionModel().select(1);
        heapSizeCombo.setOnAction(e -> updateSaveButtonState());
        heapSizeRow.getChildren().addAll(heapSizeLabel, heapSizeCombo);
        HBox.setHgrow(heapSizeCombo, Priority.ALWAYS);

        // Radio button event handlers to enable/disable appropriate fields
        bundledJavaRadio.setOnAction(e -> {
            updateJavaControlStates();
            updateSaveButtonState();
        });

        customJavaRadio.setOnAction(e -> {
            updateJavaControlStates();
            updateSaveButtonState();
        });

        // JVM options row
        HBox jvmOptionsRow = new HBox(10);
        Label jvmOptionsLabel = new Label("JVM Options:");
        jvmOptionsTextField = new TextField("");
        jvmOptionsTextField.textProperty().addListener((obs, oldVal, newVal) -> updateSaveButtonState());
        jvmOptionsRow.getChildren().addAll(jvmOptionsLabel, jvmOptionsTextField);
        HBox.setHgrow(jvmOptionsTextField, Priority.ALWAYS);

        HBox consoleRow = new HBox(10);
        Label consoleLabel = new Label("Show Java Console:");
        showConsoleCheckBox = new CheckBox();
        showConsoleCheckBox.setSelected(false);
        showConsoleCheckBox.setOnAction(e -> updateSaveButtonState());
        Label clearCacheLabel = new Label("Clear Java Cache:");
        clearCacheCheckBox = new CheckBox();
        clearCacheCheckBox.setSelected(false);
        clearCacheCheckBox.setOnAction(e -> updateSaveButtonState());
        consoleRow.getChildren().addAll(consoleLabel, showConsoleCheckBox, clearCacheLabel, clearCacheCheckBox);

        // Icon selection row
        HBox iconRow = new HBox(10);
        Label iconSelectionLabel = new Label("Icon:");

        // Create icon button with default icon image
        iconButton = new Button();
        iconButton.setPrefSize(32, 32);
        iconButton.setMinSize(32, 32);
        iconButton.setMaxSize(32, 32);
        iconButton.setStyle("-fx-background-color: transparent; -fx-border-color: #cccccc; -fx-border-radius: 4;");

        // Set default icon
        ImageView defaultIconView = new ImageView(LAUNCHER_ICON);
        defaultIconView.setFitWidth(24);
        defaultIconView.setFitHeight(24);
        defaultIconView.setPreserveRatio(true);
        iconButton.setGraphic(defaultIconView);
        iconButton.setOnAction(e -> {
            IconSelectionDialog iconDialog = new IconSelectionDialog(
                primaryStage,
                dataFolder,
                BRIDGELINK_ICON,
                this::updateIconSelection
            );
            iconDialog.show();
        });

        iconRow.getChildren().addAll(iconSelectionLabel, iconButton);
        iconRow.setAlignment(Pos.CENTER_LEFT);

        configBox.getChildren().addAll(groupRow, addressRow, credentialsRow, javaHomeRow, heapSizeRow, jvmOptionsRow, consoleRow, iconRow);

        // Progress Section (unchanged)
        Separator separator = new Separator();
        progressBar = new ProgressBar(0.0);
        progressBar.setMaxWidth(Double.MAX_VALUE);
        launchButton = new Button("Launch");
        launchButton.setOnAction(e -> launch());
        cancelButton = new Button("Cancel");
        cancelButton.setOnAction(e -> cancelLaunch());
        cancelButton.setVisible(false);
        StackPane buttonStack = new StackPane(launchButton, cancelButton);
        buttonStack.setAlignment(Pos.CENTER);
        HBox progressBarBox = new HBox(10, progressBar, buttonStack);
        HBox.setHgrow(progressBar, Priority.ALWAYS);
        progressIndicator = new ProgressIndicator(-1.0);
        progressIndicator.setPrefHeight(20.0);
        progressText = new Text("Requesting main JNLP...");
        VBox progressBox = new VBox(10, separator, progressBarBox, progressIndicator, progressText);
        setProgressControlsVisible(false);

        // Bottom Section (unchanged)
        HBox bottomBox = new HBox(10);
        closeWindowCheckBox = new CheckBox("Close after launch");
        bottomBox.getChildren().add(closeWindowCheckBox);
        bottomBox.setAlignment(Pos.CENTER_LEFT);

        // Assemble layout
        root.getChildren().addAll(connectionsSection, configBox, progressBox, bottomBox);

        // Select first connection
        if (!connectionsList.isEmpty()) {
            TreeItem<Connection> firstGroup = connectionsTreeView.getRoot().getChildren().get(0);
            if (firstGroup != null && !firstGroup.getChildren().isEmpty()) {
                treeSelectionModel.select(firstGroup.getChildren().get(0));
            }
        }

        Scene scene = new Scene(root, 800, 600);
        stage.setScene(scene);

        // Remember window geometry across runs (like browsers do)
        java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userNodeForPackage(BridgeLinkLauncher.class);
        double w = prefs.getDouble("window.width", 800);
        double h = prefs.getDouble("window.height", 600);
        double x = prefs.getDouble("window.x", Double.NaN);
        double y = prefs.getDouble("window.y", Double.NaN);
        if (w > 0 && h > 0) {
            stage.setWidth(w);
            stage.setHeight(h);
        }
        if (!Double.isNaN(x) && !Double.isNaN(y)) {
            stage.setX(x);
            stage.setY(y);
        }
        stage.setOnHiding(e -> {
            prefs.putDouble("window.width", stage.getWidth());
            prefs.putDouble("window.height", stage.getHeight());
            prefs.putDouble("window.x", stage.getX());
            prefs.putDouble("window.y", stage.getY());
            try { prefs.flush(); } catch (Exception ignored) {}
        });

        stage.show();

        newButton.requestFocus();

        // Check write permissions to "data" and "cache" folders after showing the application
        checkWritePermissions(stage);
    }

    private void initializeDirectories() {
        // Get the application directory (where the JAR or class file resides)
        try {
            String jarPath = BridgeLinkLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI().getPath();
            appDir = new File(jarPath).getParent(); // Parent directory of the JAR/class file
            appDir = URLDecoder.decode(appDir, StandardCharsets.UTF_8.name()); // Decode path
        } catch (Exception e) {
            appDir = System.getProperty("user.dir"); // Fallback to user.dir if detection fails
            System.err.println("Failed to determine application directory: " + e.getMessage());
        }

        if (!getParameters().getRaw().isEmpty()) {
            appDir = getParameters().getRaw().get(0); // Override with first parameter if provided
        }

        // Set up data and cache folders
        // Per-user data/cache in %APPDATA%\BridgeLink-Launcher: writable without admin
        // rights and keeps the Program Files install dir clean/read-only
        String userDataRoot = System.getenv("APPDATA");
        if (userDataRoot == null || userDataRoot.isEmpty()) {
            userDataRoot = System.getProperty("user.home");
        }
        File appDataDir = new File(userDataRoot, "BridgeLink-Launcher");
        dataFolder = new File(appDataDir, "data");
        cacheFolder = new File(appDataDir, "cache");

        // Copy resource icons to data/icons folder
        copyResourceIconsToDataFolder();
    }

    private void checkWritePermissions(Stage stage) {
        // Check "data" folder
        StringBuilder errorMessage = new StringBuilder();

        if (!dataFolder.exists()) {
            try {
                dataFolder.mkdirs(); // Create the "data" folder if it doesn't exist
            } catch (SecurityException e) {
                errorMessage.append("Cannot create 'data' folder in: ").append(appDir)
                        .append("\nError: ").append(e.getMessage()).append("\n");
            }
        }

        if (dataFolder.exists() && !dataFolder.isDirectory()) {
            errorMessage.append("'data' path exists but is not a directory: ")
                    .append(dataFolder.getAbsolutePath()).append("\n");
        } else if (dataFolder.exists()) {
            try {
                File tempFile = File.createTempFile("test", ".tmp", dataFolder);
                tempFile.delete(); // Clean up
            } catch (IOException e) {
                errorMessage.append("No write permission in 'data' folder: ")
                        .append(dataFolder.getAbsolutePath())
                        .append("\nError: ").append(e.getMessage()).append("\n");
            }
        }

        // Check "cache" folder
        if (!cacheFolder.exists()) {
            try {
                cacheFolder.mkdirs(); // Create the "cache" folder if it doesn't exist
            } catch (SecurityException e) {
                errorMessage.append("Cannot create 'cache' folder in: ").append(appDir)
                        .append("\nError: ").append(e.getMessage()).append("\n");
            }
        }

        if (cacheFolder.exists() && !cacheFolder.isDirectory()) {
            errorMessage.append("'cache' path exists but is not a directory: ")
                    .append(cacheFolder.getAbsolutePath()).append("\n");
        } else if (cacheFolder.exists()) {
            try {
                File tempFile = File.createTempFile("test", ".tmp", cacheFolder);
                tempFile.delete(); // Clean up
            } catch (IOException e) {
                errorMessage.append("No write permission in 'cache' folder: ")
                        .append(cacheFolder.getAbsolutePath())
                        .append("\nError: ").append(e.getMessage()).append("\n");
            }
        }

        // Show alert if there are any errors
        if (errorMessage.length() > 0) {
            showWritePermissionAlert(stage, errorMessage.toString());
        }
    }

    private void showWritePermissionAlert(Stage stage, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.initOwner(stage);
        alert.setTitle("Write Permission Error");
        alert.setHeaderText("Cannot write to required folders");
        alert.setContentText(message + "\nSome features (e.g., saving connections or caching) may not work. " +
                "Please ensure the 'data' and 'cache' folders are writable.");
        alert.showAndWait();
    }

    private void updateTreeView() {
        updateTreeViewWithFilter(filterField != null ? filterField.getText() : "");
    }

    private void updateTreeViewWithFilter(String filter) {
        TreeItem<Connection> root = connectionsTreeView.getRoot();
        if (root == null) {
            root = new TreeItem<>(null);
            root.setExpanded(true);
            connectionsTreeView.setRoot(root);
            connectionsTreeView.setShowRoot(false);
        }
        root.getChildren().clear();

        Map<String, TreeItem<Connection>> groupItems = new HashMap<>();
        String filterLower = filter.toLowerCase().trim();

        for (Connection conn : connectionsList) {
            String groupName = StringUtils.isBlank(conn.getGroup()) ? "Ungrouped" : conn.getGroup();
            String name = conn.getName() != null ? conn.getName() : "";

            if (filterLower.isEmpty() || name.toLowerCase().contains(filterLower) || groupName.toLowerCase().contains(filterLower)) {
                TreeItem<Connection> groupItem = groupItems.computeIfAbsent(groupName,
                        k -> {
                            Connection groupConn = new Connection(null, "", null, null, null, null, null,
                                    null, false, false, null, false, null, false, null, null, groupName, null, false, false, null, false);
                            TreeItem<Connection> item = new TreeItem<>(groupConn);
                            // Remember expanded/collapsed state of each group across runs
                            java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userNodeForPackage(BridgeLinkLauncher.class);
                            String key = "tree.expanded." + k;
                            item.setExpanded(prefs.getBoolean(key, true));
                            item.expandedProperty().addListener((obs, oldV, newV) -> {
                                    prefs.putBoolean(key, newV.booleanValue());
                                    try { prefs.flush(); } catch (Exception ignored) {}
                            });
                            return item;
                        });

                TreeItem<Connection> connItem = new TreeItem<>(conn);
                groupItem.getChildren().add(connItem);

                if (!root.getChildren().contains(groupItem)) {
                    root.getChildren().add(groupItem);
                }
            }
        }
    }

    private void createNewConnection() {
        if (!isLaunching) {
            String newName = "New Connection";
            int counter = 1;
            while (nameExists(newName)) {
                newName = "New Connection " + counter++;
            }

            TextInputDialog dialog = new TextInputDialog(newName);
            dialog.setTitle("New Connection");
            dialog.setHeaderText("Enter connection name:");
            Stage dialogStage = (Stage) dialog.getDialogPane().getScene().getWindow();
            dialogStage.getIcons().add(LAUNCHER_ICON);

            dialog.showAndWait().ifPresent(name -> {
                addConnectionWithName(name);
                updateTreeView();
                Connection newConn = connectionsList.stream()
                        .filter(conn -> conn.getName().equals(name))
                        .findFirst()
                        .orElse(null);
                if (newConn != null) {
                    TreeItem<Connection> newItem = findTreeItem(newConn);
                    if (newItem != null) {
                        treeSelectionModel.select(newItem);
                    }
                }
            });
        }
    }

    private void addConnectionWithName(String name) {
        if (StringUtils.isNotBlank(name)) {
            String finalName = name;
            int cnt = 1;
            while (nameExists(finalName)) {
                finalName = name + " Copy " + cnt++;
            }
            addConnection(finalName, "", "BUNDLED", "Java 17", "", "512m", "", false, "", false, "", false, "", "", "", "", false, "", false);
        }
    }

    private void updateJavaControlStates() {
        if (customJavaRadio.isSelected()) {
            bundledJavaCombo.setDisable(true);
            customJavaTextField.setDisable(false);
        } else {
            bundledJavaCombo.setDisable(false);
            customJavaTextField.setDisable(true);
        }
    }

    private void saveCurrentConnection() {
        if (!isLaunching) {
            TreeItem<Connection> selectedItem = connectionsTreeView.getSelectionModel().getSelectedItem();
            if (selectedItem != null && selectedItem.getValue().getAddress() != null) {
                Connection currentConnection = selectedItem.getValue();

                updateConnectionFromUI(currentConnection);
                updateTreeView();
                connectionsTreeView.refresh();
                saveButton.setDisable(true);
                saveConnections();

                TreeItem<Connection> newSelectedItem = findTreeItem(currentConnection);
                if (newSelectedItem != null) {
                    treeSelectionModel.select(newSelectedItem);
                }
                
                // Ensure the Java control states remain correct after saving
                updateJavaControlStates();
            }
        }
    }

    private void duplicateConnection() {
        if (!isLaunching) {
            TextInputDialog dialog = new TextInputDialog("New Connection");
            dialog.setTitle("Duplicate Connection");
            dialog.setHeaderText("Enter new connection name:");
            Stage dialogStage = (Stage) dialog.getDialogPane().getScene().getWindow();
            dialogStage.getIcons().add(LAUNCHER_ICON);

            dialog.showAndWait().ifPresent(name -> {
                if (StringUtils.isNotBlank(name)) {
                    String finalName = name;
                    int cnt = 1;
                    while (nameExists(finalName)) {
                        finalName = name + " Copy " + cnt++;
                    }
                    Connection newConn = new Connection(UUID.randomUUID().toString(), finalName,
                            addressTextField.getText(), getJavaHome(), bundledJavaCombo.getValue().toString(),
                            "", heapSizeCombo.getValue().toString(), "", showConsoleCheckBox.isSelected(),
                            false, "", false, "", false, usernameTextField.getText(), passwordField.getText(), groupTextField.getText(), jvmOptionsTextField.getText(), closeWindowCheckBox.isSelected(), clearCacheCheckBox.isSelected(), customJavaTextField.getText(), customJavaRadio.isSelected());
                    connectionsList.add(newConn);
                    updateTreeView();
                    saveConnections();
                    treeSelectionModel.select(findTreeItem(newConn));
                }
            });
        }
    }

    private void deleteCurrentConnection() {
        if (!isLaunching) {
            TreeItem<Connection> selectedItem = connectionsTreeView.getSelectionModel().getSelectedItem();
            if (selectedItem != null && selectedItem.getValue().getAddress() != null) {
                Connection selected = selectedItem.getValue();
                String originalGroup = StringUtils.isBlank(selected.getGroup()) ? "Ungrouped" : selected.getGroup();

                Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
                alert.setTitle("Delete Connection");
                alert.setHeaderText("Confirm deletion?");
                Stage dialogStage = (Stage) alert.getDialogPane().getScene().getWindow();
                dialogStage.getIcons().add(LAUNCHER_ICON);

                alert.showAndWait().ifPresent(response -> {
                    if (response == ButtonType.OK) {
                        connectionsList.remove(selected);
                        updateTreeView();
                        saveConnections();

                        if (!connectionsList.isEmpty()) {
                            TreeItem<Connection> newGroupItem = null;
                            for (TreeItem<Connection> groupItem : connectionsTreeView.getRoot().getChildren()) {
                                if (StringUtils.equals(groupItem.getValue().getGroup(), originalGroup)) {
                                    newGroupItem = groupItem;
                                    break;
                                }
                            }

                            if (newGroupItem != null && !newGroupItem.getChildren().isEmpty()) {
                                treeSelectionModel.select(newGroupItem.getChildren().get(0));
                            } else if (!connectionsTreeView.getRoot().getChildren().isEmpty()) {
                                TreeItem<Connection> firstGroup = connectionsTreeView.getRoot().getChildren().get(0);
                                if (!firstGroup.getChildren().isEmpty()) {
                                    treeSelectionModel.select(firstGroup.getChildren().get(0));
                                } else {
                                    treeSelectionModel.clearSelection();
                                }
                            } else {
                                treeSelectionModel.clearSelection();
                            }
                        } else {
                            treeSelectionModel.clearSelection();
                        }
                    }
                });
            }
        }
    }

    private TreeItem<Connection> findTreeItem(Connection conn) {
        for (TreeItem<Connection> groupItem : connectionsTreeView.getRoot().getChildren()) {
            for (TreeItem<Connection> item : groupItem.getChildren()) {
                if (item.getValue() == conn) return item;
            }
        }
        return null;
    }

    private void launch() {
        if (isLaunching || addressTextField.getText().isEmpty()) return;

        isLaunching = true;
        setUIEnabled(false);
        setProgressControlsVisible(true);
        progressText.setText("Launching " + addressTextField.getText());
        progressBar.setProgress(0.0);
        progressIndicator.setProgress(-1.0);
        cancelButton.setDisable(false);

        launchThread = new Thread(() -> {
            try {
                String host = addressTextField.getText();
                updateProgressText("Downloading JNLP from " + host);

                DownloadJNLP download = new DownloadJNLP(host, cacheFolder, clearCacheCheckBox.isSelected());
                currentDownload = download;

                String customJavaHome = customJavaRadio.isSelected() ? customJavaTextField.getText() : null;
                JavaConfig javaConfig = new JavaConfig(heapSizeCombo.getValue().toString(), this.bundledJavaCombo.getValue().toString(), this.jvmOptionsTextField.getText(), customJavaHome);
                Credential credential = new Credential(StringUtils.trim(usernameTextField.getText()), StringUtils.trim(passwordField.getText()));
                CodeBase codeBase = download.handle(this);
                currentDownload = null;

                ProcessLauncher process = new ProcessLauncher();
                updateProgressText("Starting application...");

                // Get icon path and connection name for the selected connection
                TreeItem<Connection> selectedItem = connectionsTreeView.getSelectionModel().getSelectedItem();
                String iconPath = null;
                String connectionName = null;
                if (selectedItem != null && selectedItem.getValue() != null && selectedItem.getValue().getAddress() != null) {
                    Connection selectedConnection = selectedItem.getValue();
                    connectionName = selectedConnection.getName();

                    if (selectedConnection.getIcon() != null && !selectedConnection.getIcon().trim().isEmpty()) {
                        String iconFileName = selectedConnection.getIcon();
                        if (iconFileName.startsWith("resource:")) {
                            // Remove the "resource:" prefix and use the filename directly from data/icons
                            iconFileName = iconFileName.substring("resource:".length());
                        }

                        // All icons (resource and user-uploaded) are now in data/icons folder
                        File iconFile = new File(new File(dataFolder, "icons"), iconFileName);
                        if (iconFile.exists()) {
                            iconPath = iconFile.getAbsolutePath();
                        }
                    }
                }

                process.launch(javaConfig, credential, codeBase, showConsoleCheckBox.isSelected(), iconPath, connectionName);

                updateProgressText("Application launched successfully");

                Thread.sleep(1000);
                Platform.runLater(() -> {
                    if (closeWindowCheckBox.isSelected()) {
                        primaryStage.close();
                    } else {
                        resetUI();
                    }
                });

            } catch (InterruptedException e) {
                Platform.runLater(() -> {
                    progressText.setText("Launch cancelled");
                    resetUI();
                });
            } catch (Exception e ) {
                Platform.runLater(() -> {
                    showErrorDialog(e, "Launch Failed");
                    resetUI();
                });
            } finally {
                currentDownload = null;
            }
        }, "Launch Thread");
        launchThread.start();
    }

    private void cancelLaunch() {
        if (launchThread != null && launchThread.isAlive()) {
            Platform.runLater(() -> progressText.setText("Cancelling..."));
            launchThread.interrupt();
            if (currentDownload != null) {
                currentDownload.cancel();
            }

            // Give a moment for cancellation to propagate
            try {
                launchThread.join(1000); // Wait up to 1 second for thread to exit
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // Restore interrupted status
            }
        }
    }

    private void importConnections() {
        if (isLaunching) return;

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Import Connections");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("JSON Files", "*.json")
        );
        File file = fileChooser.showOpenDialog(primaryStage);

        if (file != null) {
            try {
                String content = new String(Files.readAllBytes(file.toPath()));
                ObjectMapper objectMapper = new ObjectMapper();
                List<Connection> importedConnections = objectMapper.readValue(content,
                        new TypeReference<List<Connection>>() {});

                // Handle duplicate names
                for (Connection conn : importedConnections) {
                    String baseName = conn.getName();
                    String newName = baseName;
                    int counter = 1;
                    while (nameExists(newName)) {
                        newName = baseName + " (Imported " + counter++ + ")";
                    }
                    conn.setName(newName);
                    // Import icons
                    if (conn.getIcon() != null && !conn.getIcon().trim().isEmpty()) {
                        File sourceIcon = new File(new File(file.getParentFile(), "icons"), conn.getIcon());
                        if (sourceIcon.exists()) {
                            File iconFolder = new File(dataFolder, "icons");
                            iconFolder.mkdirs();
                            File targetIcon = new File(iconFolder, conn.getIcon());
                            Files.copy(sourceIcon.toPath(), targetIcon.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        } else {
                            conn.setIcon("");
                        }
                    }
                    conn.setId(UUID.randomUUID().toString()); // Generate new unique ID
                    connectionsList.add(conn);
                }

                updateTreeView();
                saveConnections();
            } catch (IOException e) {
                showAlert("Failed to import connections: " + e.getMessage());
            }
        }
    }

    private void exportConnections() {
        if (isLaunching || connectionsList.isEmpty()) return;

        ExportOptionsDialog exportDialog = new ExportOptionsDialog(primaryStage, LAUNCHER_ICON);
        if (!exportDialog.showAndWait()) return;

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Export Connections");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("JSON Files", "*.json")
        );
        fileChooser.setInitialFileName("all_connections.json");
        File file = fileChooser.showSaveDialog(primaryStage);

        if (file != null) {
            writeConnectionsToFile(file, exportDialog.isExportWithCredential());
        }
    }

    private void writeConnectionsToFile(File file, boolean withCredential) {
        try {
            ObjectMapper objectMapper = new ObjectMapper();
            if (!withCredential) {
                List<Connection> sanitized = new ArrayList<>();
                for (Connection conn : connectionsList) {
                    Connection copy = new Connection(
                            conn.getId(), conn.getName(), conn.getAddress(),
                            conn.getJavaHome(), conn.getJavaHomeBundledValue(), conn.getJavaFxHome(),
                            conn.getHeapSize(), conn.getIcon(), conn.isShowJavaConsole(),
                            conn.isSslProtocolsCustom(), conn.getSslProtocols(),
                            conn.isSslCipherSuitesCustom(), conn.getSslCipherSuites(),
                            conn.isUseLegacyDHSettings(), "", "",
                            conn.getGroup(), conn.getJvmOptions(), conn.isCloseWindow(),
                            conn.isClearCacheJars(), conn.getCustomJavaHome(), conn.isUseCustomJavaHome());
                    sanitized.add(copy);
                }
                objectMapper.writeValue(file, sanitized);
            } else {
                objectMapper.writeValue(file, connectionsList);
            }
        } catch (IOException e) {
            showAlert("Failed to export connections: " + e.getMessage());
        }
    }

    private void updateIconSelection(String iconFileName) {
        TreeItem<Connection> selectedItem = connectionsTreeView.getSelectionModel().getSelectedItem();
        if (selectedItem != null && selectedItem.getValue() != null && selectedItem.getValue().getAddress() != null) {
            // Store the temporarily selected icon (don't update connection yet)
            tempSelectedIcon = iconFileName != null ? iconFileName : "";

            // Update icon button to show the new selection
            updateIconButton(iconFileName);

            // Enable save button since icon changed
            updateSaveButtonState();
        }
    }

    private void updateIconButton(String iconFileName) {
        ImageView iconView;

        if (iconFileName != null && !iconFileName.trim().isEmpty()) {
            try {
                // Check if it's BridgeLink.png, load from /images/ resource
                if (iconFileName.equals("BridgeLink.png")) {
                    iconView = new ImageView(BRIDGELINK_ICON);
                } else {
                    // Load from data/icons folder for other icons
                    File iconFile = new File(new File(dataFolder, "icons"), iconFileName);
                    if (iconFile.exists()) {
                        Image customIcon = new Image(iconFile.toURI().toString());
                        iconView = new ImageView(customIcon);
                    } else {
                        iconView = new ImageView(BRIDGELINK_ICON);
                    }
                }
            } catch (Exception e) {
                iconView = new ImageView(BRIDGELINK_ICON);
            }
        } else {
            iconView = new ImageView(BRIDGELINK_ICON);
        }

        iconView.setFitWidth(24);
        iconView.setFitHeight(24);
        iconView.setPreserveRatio(true);
        iconButton.setGraphic(iconView);
    }

    private void setUIEnabled(boolean enabled) {
        TreeItem<Connection> selectedItem = connectionsTreeView.getSelectionModel().getSelectedItem();
        boolean isConnectionSelected = selectedItem != null && selectedItem.getValue() != null &&
                selectedItem.getValue().getAddress() != null;
        boolean finalEnabled = enabled && isConnectionSelected;

        // Disable input fields and specific buttons based on selection
        groupTextField.setDisable(!finalEnabled);
        addressTextField.setDisable(!finalEnabled);
        usernameTextField.setDisable(!finalEnabled);
        passwordField.setDisable(!finalEnabled);
        heapSizeCombo.setDisable(!finalEnabled);
        jvmOptionsTextField.setDisable(!finalEnabled);
        showConsoleCheckBox.setDisable(!finalEnabled);
        clearCacheCheckBox.setDisable(!finalEnabled);
        iconButton.setDisable(!finalEnabled);
        saveButton.setDisable(!finalEnabled);
        duplicateButton.setDisable(!finalEnabled);
        deleteButton.setDisable(!finalEnabled);
        launchButton.setDisable(!finalEnabled);

        // Handle Java controls specially - disable radio buttons if no connection selected
        bundledJavaRadio.setDisable(!finalEnabled);
        customJavaRadio.setDisable(!finalEnabled);
        
        if (!finalEnabled) {
            // If no connection selected or launching, disable both Java controls
            bundledJavaCombo.setDisable(true);
            customJavaTextField.setDisable(true);
        } else {
            // If connection is selected and not launching, let updateJavaControlStates() handle the enables/disables
            updateJavaControlStates();
        }

        // Other UI elements only disabled during launch
        boolean launchEnabled = enabled;
        closeWindowCheckBox.setDisable(!launchEnabled);
        newButton.setDisable(!launchEnabled);
        importButton.setDisable(!launchEnabled);
        exportButton.setDisable(!launchEnabled || connectionsList.isEmpty());
        connectionsTreeView.setDisable(!launchEnabled);
    }

    private void resetUI() {
        progressBar.setProgress(0.0);
        progressIndicator.setProgress(-1.0);
        progressText.setText("");
        setUIEnabled(true);
        setProgressControlsVisible(false);
        isLaunching = false;

        // need update Save button after reset UI
        // Apply after launcher
        updateSaveButtonState();
    }

    private void setProgressControlsVisible(boolean visible) {
        progressBar.setVisible(visible);
        progressIndicator.setVisible(visible);
        progressText.setVisible(visible);
        launchButton.setVisible(!visible);
        cancelButton.setVisible(visible);
    }

    private boolean nameExists(String name) {
        return this.connectionsList.stream().anyMatch(conn -> StringUtils.equalsIgnoreCase(name, conn.getName()));
    }

    private String getJavaHome() {
        if (customJavaRadio != null && customJavaRadio.isSelected()) {
            return "CUSTOM";
        } else {
            return "BUNDLED";
        }
    }

    private List<Connection> loadConnections() {
        List<Connection> connections = new ArrayList<>();
        File connectionsFile = new File(dataFolder, "connections.json"); // Use dataFolder directly
        if (connectionsFile.exists()) {
            try {
                ObjectMapper objectMapper = new ObjectMapper();
                connections = objectMapper.readValue(connectionsFile, new TypeReference<List<Connection>>() {});

                // Handle existing connections that don't have clearCacheJars field (set to false)
                for (Connection conn : connections) {
                    // Jackson will set clearCacheJars to false for missing fields, so no additional handling needed
                }
            } catch (IOException e) {
                showAlert("Unable to load connections from file: " + connectionsFile.getAbsolutePath() +
                        ". Error: " + e.getMessage());
            }
        }
        return connections;
    }

    private void saveConnections() {
        // Ensure the "data" folder exists
        if (!dataFolder.exists()) {
            dataFolder.mkdirs(); // Create the "data" folder if it doesn't exist
        }

        File connectionsFile = new File(dataFolder, "connections.json");
        try {
            ObjectMapper objectMapper = new ObjectMapper();
            objectMapper.writeValue(connectionsFile, this.connectionsList);
        } catch (IOException e) {
            showAlert(e.getMessage());
        }
    }

    private void addConnection(String name, String address, String javaHome, String javaHomeBundledValue,
                               String javaFxHome, String heapSize, String icon, boolean showJavaConsole,
                               String sslProtocols, boolean sslProtocolsCustom, String sslCipherSuites,
                               boolean useLegacyDHSettings, String username, String password, String group, String jvmOptions, boolean closeWindow, String customJavaHome, boolean useCustomJavaHome) {
        Connection conn = new Connection(UUID.randomUUID().toString(), name, address, javaHome,
                javaHomeBundledValue, javaFxHome, heapSize, icon, showJavaConsole,
                sslProtocolsCustom, sslProtocols, false, sslCipherSuites, useLegacyDHSettings,
                username, password, group, jvmOptions, closeWindow, false, customJavaHome, useCustomJavaHome);
        this.connectionsList.add(conn);
        updateTreeView(); // Update tree after adding
        saveConnections();
        this.treeSelectionModel.select(findTreeItem(conn));
        this.saveButton.setDisable(true);
    }

    private void updateUIFromConnection(Connection conn) {
        groupTextField.setText(conn.getGroup() != null ? conn.getGroup() : "");
        addressTextField.setText(conn.getAddress());
        usernameTextField.setText(conn.getUsername());
        passwordField.setText(conn.getPassword());
        showConsoleCheckBox.setSelected(conn.isShowJavaConsole());

        String javaHomeBundledValue = conn.getJavaHomeBundledValue();
        for (BundledJava e : this.bundledJavaCombo.getItems()) {
            if (StringUtils.equalsIgnoreCase(e.getVersion(), javaHomeBundledValue)) {
                this.bundledJavaCombo.getSelectionModel().select(e);
                break;
            }
        }

        String heapSize = conn.getHeapSize();
        for (HeapMemory e : this.heapSizeCombo.getItems()) {
            if (StringUtils.equalsIgnoreCase(e.getValue(), heapSize)) {
                this.heapSizeCombo.getSelectionModel().select(e);
                break;
            }
        }
        jvmOptionsTextField.setText(conn.getJvmOptions());
        closeWindowCheckBox.setSelected(conn.isCloseWindow());
        clearCacheCheckBox.setSelected(conn.isClearCacheJars());

        // Handle custom Java home setting
        String customJavaHome = conn.getCustomJavaHome();
        customJavaTextField.setText(customJavaHome != null ? customJavaHome : "");
        
        // Set radio button based on stored preference
        if (conn.isUseCustomJavaHome()) {
            customJavaRadio.setSelected(true);
        } else {
            bundledJavaRadio.setSelected(true);
        }

        // Ensure control states are properly set
        updateJavaControlStates();

        // Update icon UI - use tempSelectedIcon if set, otherwise use connection's icon
        String iconToDisplay = (tempSelectedIcon != null) ? tempSelectedIcon : conn.getIcon();
        updateIconButton(iconToDisplay);
    }

    private void updateConnectionFromUI(Connection conn) {
        conn.setGroup(this.groupTextField.getText());
        conn.setAddress(this.addressTextField.getText());
        conn.setUsername(this.usernameTextField.getText());
        conn.setPassword(this.passwordField.getText());
        conn.setJavaHome(getJavaHome());
        conn.setJavaHomeBundledValue(this.bundledJavaCombo.getValue().toString());
        conn.setJavaFxHome("");
        conn.setHeapSize(this.heapSizeCombo.getValue().toString());
        conn.setJvmOptions(this.jvmOptionsTextField.getText());

        // Apply temporary icon if it exists, otherwise keep existing icon
        if (tempSelectedIcon != null) {
            conn.setIcon(tempSelectedIcon);
            tempSelectedIcon = null; // Clear temporary icon after applying
        } else if (conn.getIcon() == null) {
            conn.setIcon("");
        }

        conn.setShowJavaConsole(showConsoleCheckBox.isSelected());
        conn.setSslProtocolsCustom(false);
        conn.setSslProtocols("");
        conn.setSslCipherSuitesCustom(false);
        conn.setSslCipherSuites("");
        conn.setUseLegacyDHSettings(false);
        conn.setCloseWindow(this.closeWindowCheckBox.isSelected());
        conn.setClearCacheJars(this.clearCacheCheckBox.isSelected());

        // Always save custom Java home value if it exists, regardless of radio selection
        String customJavaPath = customJavaTextField.getText().trim();
        if (!customJavaPath.isEmpty()) {
            conn.setCustomJavaHome(customJavaPath);
        } else {
            conn.setCustomJavaHome(null);
        }
        
        // Save the radio button selection state
        conn.setUseCustomJavaHome(customJavaRadio.isSelected());
    }

    private void updateSaveButtonState() {
        if (isLaunching) {
            this.saveButton.setDisable(true);
            return;
        }

        TreeItem<Connection> selectedItem = connectionsTreeView.getSelectionModel().getSelectedItem();
        if (selectedItem == null) {
            this.saveButton.setDisable(true);
            tempSelectedIcon = null; // Clear temp icon if no selection
            return;
        }

        Connection selected = selectedItem.getValue();
        if (selected == null) {
            this.saveButton.setDisable(true);
            tempSelectedIcon = null; // Clear temp icon if no connection
            return;
        }

        String currentIcon = getCurrentSelectedIcon();
        String originalIcon = selected.getIcon();
        log("Original Icon: " + originalIcon + ", Current Icon: " + currentIcon);


        boolean unchanged =
                StringUtils.equals(selected.getGroup(), groupTextField.getText()) &&
                StringUtils.equals(selected.getAddress(), this.addressTextField.getText()) &&
                StringUtils.equals(selected.getUsername(), this.usernameTextField.getText()) &&
                StringUtils.equals(selected.getPassword(), this.passwordField.getText()) &&
                StringUtils.equals(selected.getJavaHome(), getJavaHome()) &&
                StringUtils.equals(selected.getJavaHomeBundledValue(), this.bundledJavaCombo.getValue().toString()) &&
                StringUtils.equals(selected.getCustomJavaHome(), this.customJavaTextField.getText()) &&
                selected.isUseCustomJavaHome() == customJavaRadio.isSelected() &&
                StringUtils.equals(selected.getHeapSize(), this.heapSizeCombo.getValue().toString()) &&
                StringUtils.equals(selected.getJvmOptions(), this.jvmOptionsTextField.getText()) &&
                selected.isShowJavaConsole() == showConsoleCheckBox.isSelected() &&
                selected.isCloseWindow() == closeWindowCheckBox.isSelected() &&
                selected.isClearCacheJars() == clearCacheCheckBox.isSelected() &&
                StringUtils.equals(originalIcon, currentIcon);
        this.saveButton.setDisable(unchanged);
    }

    private String getCurrentSelectedIcon() {
        // Return temporary icon if it exists, otherwise return the saved icon
        if (tempSelectedIcon != null) {
            return tempSelectedIcon;
        }
        TreeItem<Connection> selectedItem = connectionsTreeView.getSelectionModel().getSelectedItem();
        if (selectedItem != null && selectedItem.getValue() != null && selectedItem.getValue().getAddress() != null) {
            return selectedItem.getValue().getIcon();
        }
        return "";
    }

    public void showAlert(String err){
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setHeaderText(err);
        alert.initOwner(primaryStage);
        alert.showAndWait();
    }

    private void showErrorDialog(Throwable t, String header) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setHeaderText(header);
        alert.setResizable(true);
        alert.setHeight(550.0);
        alert.setWidth(550.0);
        TextArea textArea = new TextArea(ExceptionUtils.getStackTrace(t));
        textArea.setEditable(false);
        alert.getDialogPane().setContent(textArea);
        alert.initOwner(this.primaryStage);
        alert.show();
    }

    @Override
    public void updateProgressBar(double progress){
        Platform.runLater(() -> this.progressBar.setProgress(progress));
    }
    @Override
    public void updateProgressText(String message){
        Platform.runLater(() -> this.progressText.setText(message));
    }

    /**
     * Copies all resource icons to the data/icons folder for easy access
     */
    private void copyResourceIconsToDataFolder() {
        try {
            // Create icons directory if it doesn't exist
            File iconsFolder = new File(dataFolder, "icons");
            if (!iconsFolder.exists()) {
                iconsFolder.mkdirs();
            }

            // List of default icon names from resources
            String[] defaultIconNames = {
                "deep-learning.png", "healthcare.png", "sharing.png",
                "sun.png", "support.png", "support2.png", "transfer.png"
            };

            // Copy icons from /icons/ folder
            for (String iconName : defaultIconNames) {
                try {
                    InputStream iconStream = getClass().getResourceAsStream("/icons/" + iconName);
                    if (iconStream != null) {
                        File targetFile = new File(iconsFolder, iconName);

                        // Only copy if file doesn't exist or if resource is newer
                        if (!targetFile.exists()) {
                            try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                                byte[] buffer = new byte[1024];
                                int bytesRead;
                                while ((bytesRead = iconStream.read(buffer)) != -1) {
                                    fos.write(buffer, 0, bytesRead);
                                }
                            }
                            log("Copied resource icon: " + iconName + " to " + targetFile.getAbsolutePath());
                        }
                        iconStream.close();
                    }
                } catch (IOException e) {
                    log("Failed to copy resource icon " + iconName + ": " + e.getMessage());
                }
            }
        } catch (Exception e) {
            log("Error setting up resource icons: " + e.getMessage());
        }
    }
    private void log(String message) {
        if(DEBUG){
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            String logMessage = "[" + timestamp + "] " + message;

            // Print to console
            System.out.println(logMessage);

            // Append to log file
            try (PrintWriter out = new PrintWriter(new FileWriter(LOG_FILE, true))) {
                out.println(logMessage);
            } catch (IOException e) {
                System.err.println("ERROR: Could not write to log file - " + e.getMessage());
            }
        }
    }
    public static void main(String[] args) {
        // SECURITY: Trust-On-First-Use instead of the old trust-all SSL bypass.
        TrustOnFirstUse.install();
        Application.launch(BridgeLinkLauncher.class, args);
    }
}
