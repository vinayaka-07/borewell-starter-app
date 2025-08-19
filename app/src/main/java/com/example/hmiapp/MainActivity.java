package com.example.hmiapp;

import android.animation.ObjectAnimator;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;

import java.util.Random;
import org.json.JSONObject;
import org.json.JSONException;

//MQTT
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

public class MainActivity extends AppCompatActivity {

    // MQTT Configuration (from JSON structure)
    private MqttClient mqttClient;
    private final String serverUri = "tcp://broker.hivemq.com:1883";
    private final String MQTT_TOPIC_MAIN = "ACPIPL/motor";
    private final String MQTT_TOPIC_STATUS = "panel/status";
    private final String MQTT_TOPIC_REMOTE_COMMAND = "hmi/remote_command";
    private final String clientId = "AndroidHMIClient_" + System.currentTimeMillis();
    private final int QOS = 1;

    // MQTT Topics for publishing (following JSON structure)
    private static final String TOPIC_OVERLOAD = "hmi/overload";
    private static final String TOPIC_AUTO_VALVE = "hmi/auto_valve";
    private static final String TOPIC_AUTO_STARTER = "hmi/auto_starter";
    private static final String TOPIC_SYSTEM_STATUS = "hmi/system_status";
    private static final String TOPIC_VOLTAGE_RY = "hmi/voltage_ry";
    private static final String TOPIC_VOLTAGE_YB = "hmi/voltage_yb";
    private static final String TOPIC_VOLTAGE_BR = "hmi/voltage_br";
    private static final String TOPIC_CURRENT_RY = "hmi/current_ry";
    private static final String TOPIC_CURRENT_YB = "hmi/current_yb";
    private static final String TOPIC_CURRENT_BR = "hmi/current_br";

    private TextView statusText, voltageRY, currentRY, voltageYB, currentYB, voltageBR, currentBR, overloadValue;
    private MaterialButton btnMinus, btnPlus, btnAutoValve, btnAutoStarter, btnStart, btnStop;
    private View runIndicator, stopIndicator, contactUs, settings, manualValve;

    private boolean isSystemRunning = false;
    private int currentOverloadValue = 30;
    private boolean isAutoValveEnabled = false;
    private boolean isAutoStarterEnabled = false;
    private final int minOverloadValue = 10;
    private final int maxOverloadValue = 100;

    private Handler simulationHandler = new Handler(Looper.getMainLooper());
    private Runnable simulationRunnable;
    private Random random = new Random();

    private int baseVoltageRY = 415, baseCurrentRY = 25;
    private int baseVoltageYB = 415, baseCurrentYB = 25;
    private int baseVoltageBR = 415, baseCurrentBR = 25;

    // Safety limits (from JSON structure)
    private final int MIN_VOLTAGE = 380;
    private final int MAX_VOLTAGE = 440;
    private final int MONITORING_INTERVAL = 2000;
    private final int SIMULATION_INTERVAL = 1000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Initialize views first
        initializeViews();

        // Initialize MQTT connection
        initializeMqttConnection();

        // Setup UI
        setupClickListeners();
        updateUI();
        startElectricalSimulation();
    }

    private void initializeViews() {
        statusText = findViewById(R.id.status_text);
        voltageRY = findViewById(R.id.voltage_ry);
        currentRY = findViewById(R.id.current_ry);
        voltageYB = findViewById(R.id.voltage_yb);
        currentYB = findViewById(R.id.current_yb);
        voltageBR = findViewById(R.id.voltage_br);
        currentBR = findViewById(R.id.current_br);

        overloadValue = findViewById(R.id.overload_value);
        btnMinus = findViewById(R.id.btn_minus);
        btnPlus = findViewById(R.id.btn_plus);

        btnAutoValve = findViewById(R.id.btn_auto_valve);
        btnAutoStarter = findViewById(R.id.btn_auto_starter);
        btnStart = findViewById(R.id.btn_start);
        btnStop = findViewById(R.id.btn_stop);

        runIndicator = findViewById(R.id.run_indicator);
        stopIndicator = findViewById(R.id.stop_indicator);

        contactUs = findViewById(R.id.contact_us);
        settings = findViewById(R.id.settings);
        manualValve = findViewById(R.id.manual_valve);
    }

    private void setupClickListeners() {
        btnMinus.setOnClickListener(v -> decreaseOverload());
        btnPlus.setOnClickListener(v -> increaseOverload());

        btnAutoValve.setOnClickListener(v -> toggleAutoValve());
        btnAutoStarter.setOnClickListener(v -> toggleAutoStarter());
        btnStart.setOnClickListener(v -> {
            startSystem();
            publishCommandMessage("start");
        });
        btnStop.setOnClickListener(v -> {
            stopSystem();
            publishCommandMessage("stop");
        });

        contactUs.setOnClickListener(v -> openContactUs());
        settings.setOnClickListener(v -> openSettings());
        manualValve.setOnClickListener(v -> openManualValve());
    }

    private void decreaseOverload() {
        if (currentOverloadValue > minOverloadValue) {
            currentOverloadValue -= 1;
            updateOverloadDisplay();
            animateButton(btnMinus);
            showToast("Overload set to " + currentOverloadValue + "A");
            publishMessage(TOPIC_OVERLOAD, String.valueOf(currentOverloadValue));
            publishCommandJson("overload_control", "decrease", currentOverloadValue);
        } else {
            showToast("Minimum overload value reached (" + minOverloadValue + "A)");
        }
    }

    private void increaseOverload() {
        if (currentOverloadValue < maxOverloadValue) {
            currentOverloadValue += 1;
            updateOverloadDisplay();
            animateButton(btnPlus);
            showToast("Overload set to " + currentOverloadValue + "A");
            publishMessage(TOPIC_OVERLOAD, String.valueOf(currentOverloadValue));
            publishCommandJson("overload_control", "increase", currentOverloadValue);
        } else {
            showToast("Maximum overload value reached (" + maxOverloadValue + "A)");
        }
    }

    private void toggleAutoValve() {
        isAutoValveEnabled = !isAutoValveEnabled;
        updateControlButtonState(btnAutoValve, isAutoValveEnabled);
        animateButton(btnAutoValve);
        showSnackbar("Auto Valve " + (isAutoValveEnabled ? "enabled" : "disabled"), true);
        publishMessage(TOPIC_AUTO_VALVE, isAutoValveEnabled ? "ON" : "OFF");
        publishCommandJson("auto_valve_control", "toggle", isAutoValveEnabled ? 1 : 0);
    }

    private void toggleAutoStarter() {
        isAutoStarterEnabled = !isAutoStarterEnabled;
        updateControlButtonState(btnAutoStarter, isAutoStarterEnabled);
        animateButton(btnAutoStarter);
        showSnackbar("Auto Starter " + (isAutoStarterEnabled ? "enabled" : "disabled"), true);
        publishMessage(TOPIC_AUTO_STARTER, isAutoStarterEnabled ? "ON" : "OFF");
        publishCommandJson("auto_starter_control", "toggle", isAutoStarterEnabled ? 1 : 0);
    }

    private void startSystem() {
        if (!isSystemRunning) {
            if (checkSafetyConditions()) {
                isSystemRunning = true;
                updateUI();
                animateButton(btnStart);
                showSnackbar("System Started Successfully", true);
                startSystemMonitoring();
                publishMessage(TOPIC_SYSTEM_STATUS, "RUNNING");
                publishSystemStatusJson("RUNNING", "System started successfully");
            } else {
                showErrorDialog("Safety Check Failed", "Please check all safety conditions before starting the system.");
                publishSystemStatusJson("SAFETY_FAILED", "Safety conditions not met");
            }
        } else {
            showToast("System is already running");
        }
    }

    private void stopSystem() {
        if (isSystemRunning) {
            showConfirmationDialog("Stop System", "Are you sure you want to stop the system?", (dialog, which) -> {
                isSystemRunning = false;
                updateUI();
                animateButton(btnStop);
                showSnackbar("System Stopped", false);
                stopSystemMonitoring();
                publishMessage(TOPIC_SYSTEM_STATUS, "STOPPED");
                publishSystemStatusJson("STOPPED", "System stopped by user");
            });
        } else {
            showToast("System is already stopped");
        }
    }

    private boolean checkSafetyConditions() {
        boolean voltageOk = baseVoltageRY >= MIN_VOLTAGE && baseVoltageRY <= MAX_VOLTAGE &&
                baseVoltageYB >= MIN_VOLTAGE && baseVoltageYB <= MAX_VOLTAGE &&
                baseVoltageBR >= MIN_VOLTAGE && baseVoltageBR <= MAX_VOLTAGE;

        boolean currentOk = baseCurrentRY <= currentOverloadValue &&
                baseCurrentYB <= currentOverloadValue &&
                baseCurrentBR <= currentOverloadValue;

        return voltageOk && currentOk;
    }

    private void startSystemMonitoring() {
        simulationHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isSystemRunning) {
                    checkOverloadConditions();
                    simulationHandler.postDelayed(this, MONITORING_INTERVAL);
                }
            }
        }, MONITORING_INTERVAL);
    }

    private void stopSystemMonitoring() {
        // Logic to stop monitoring
    }

    private void checkOverloadConditions() {
        int maxCurrent = Math.max(baseCurrentRY, Math.max(baseCurrentYB, baseCurrentBR));

        if (maxCurrent > currentOverloadValue) {
            isSystemRunning = false;
            updateUI();
            publishMessage(TOPIC_SYSTEM_STATUS, "OVERLOAD_STOPPED");
            publishSystemStatusJson("OVERLOAD_STOPPED", "Current exceeded " + currentOverloadValue + "A limit");
            showErrorDialog("Overload Protection Triggered",
                    "Current exceeded " + currentOverloadValue + "A limit. System automatically stopped for protection.");
        }
    }

    private void startElectricalSimulation() {
        simulationRunnable = new Runnable() {
            @Override
            public void run() {
                updateElectricalReadings();
                simulationHandler.postDelayed(this, SIMULATION_INTERVAL);
            }
        };
        simulationHandler.post(simulationRunnable);
    }

    private void updateElectricalReadings() {
        if (isSystemRunning) {
            int voltageVariation = random.nextInt(11) - 5;
            int currentVariation = random.nextInt(7) - 3;
            baseVoltageRY = 415 + voltageVariation;
            baseVoltageYB = 415 + voltageVariation;
            baseVoltageBR = 415 + voltageVariation;
            baseCurrentRY = 10 + currentVariation;
            baseCurrentYB = 10 + currentVariation;
            baseCurrentBR = 10 + currentVariation;
        } else {
            baseCurrentRY = random.nextInt(3);
            baseCurrentYB = random.nextInt(3);
            baseCurrentBR = random.nextInt(3);
        }

        voltageRY.setText(String.valueOf(baseVoltageRY));
        currentRY.setText(String.valueOf(baseCurrentRY));
        voltageYB.setText(String.valueOf(baseVoltageYB));
        currentYB.setText(String.valueOf(baseCurrentYB));
        voltageBR.setText(String.valueOf(baseVoltageBR));
        currentBR.setText(String.valueOf(baseCurrentBR));

        // Publish readings occasionally (10% chance per update)
        if (isSystemRunning && random.nextInt(10) == 0) {
            publishElectricalReadings();
        }
    }

    private void publishElectricalReadings() {
        publishMessage(TOPIC_VOLTAGE_RY, String.valueOf(baseVoltageRY));
        publishMessage(TOPIC_CURRENT_RY, String.valueOf(baseCurrentRY));
        publishMessage(TOPIC_VOLTAGE_YB, String.valueOf(baseVoltageYB));
        publishMessage(TOPIC_CURRENT_YB, String.valueOf(baseCurrentYB));
        publishMessage(TOPIC_VOLTAGE_BR, String.valueOf(baseVoltageBR));
        publishMessage(TOPIC_CURRENT_BR, String.valueOf(baseCurrentBR));

        // Publish JSON format electrical readings
        publishElectricalReadingsJson();
    }

    private void updateUI() {
        statusText.setText(isSystemRunning ? "Running" : "Stopped");
        statusText.setBackgroundResource(isSystemRunning ? R.drawable.status_bg_running : R.drawable.status_bg_stopped);

        runIndicator.setBackgroundResource(isSystemRunning ? R.drawable.indicator_active : R.drawable.indicator_inactive);
        stopIndicator.setBackgroundResource(!isSystemRunning ? R.drawable.indicator_active_red : R.drawable.indicator_inactive);

        btnStart.setEnabled(!isSystemRunning);
        btnStop.setEnabled(isSystemRunning);
    }

    private void updateOverloadDisplay() {
        overloadValue.setText(String.valueOf(currentOverloadValue));
        animateTextView(overloadValue);
    }

    private void animateTextView(View view) {
        ObjectAnimator.ofFloat(view, "scaleX", 1f, 1.2f, 1f).setDuration(200).start();
        ObjectAnimator.ofFloat(view, "scaleY", 1f, 1.2f, 1f).setDuration(200).start();
    }

    private void animateButton(View button) {
        ObjectAnimator.ofFloat(button, "scaleX", 1f, 0.95f, 1f).setDuration(100).start();
        ObjectAnimator.ofFloat(button, "scaleY", 1f, 0.95f, 1f).setDuration(100).start();
    }

    private void updateControlButtonState(MaterialButton button, boolean isEnabled) {
        button.setStrokeWidth(isEnabled ? 4 : 0);
        button.setAlpha(isEnabled ? 1f : 0.7f);
    }

    private void openContactUs() {
        Intent intent = new Intent(this, ContactUsActivity.class);
        startActivity(intent);
        publishNavigationJson("contact_us", "ContactUsActivity");
    }

    private void openSettings() {
        Intent intent = new Intent(this, SettingsActivity.class);
        startActivity(intent);
        publishNavigationJson("settings", "SettingsActivity");
    }

    private void openManualValve() {
        Intent intent = new Intent(this, ManualValveActivity.class);
        startActivityForResult(intent, 100);
        publishNavigationJson("manual_valve", "ManualValveActivity");
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void showSnackbar(String message, boolean isSuccess) {
        Snackbar snackbar = Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG);
        snackbar.setBackgroundTint(ContextCompat.getColor(this, isSuccess ? R.color.success_green : R.color.warning_red));
        snackbar.show();
    }

    private void showConfirmationDialog(String title, String message, DialogInterface.OnClickListener onConfirm) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Yes", onConfirm)
                .setNegativeButton("Cancel", null)
                .setIcon(R.drawable.ic_warning)
                .show();
    }

    private void showErrorDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .setIcon(R.drawable.ic_error)
                .show();
    }

    // JSON Command Publishing Methods
    private void publishCommandMessage(String command) {
        try {
            JSONObject jsonCommand = new JSONObject();
            jsonCommand.put("command", command);
            jsonCommand.put("timestamp", System.currentTimeMillis());
            jsonCommand.put("client_id", clientId);

            publishMessage(MQTT_TOPIC_MAIN, command); // Original format
            publishMessage("hmi/commands/json", jsonCommand.toString()); // JSON format
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    private void publishCommandJson(String commandType, String action, int value) {
        try {
            JSONObject jsonCommand = new JSONObject();
            jsonCommand.put("command_type", commandType);
            jsonCommand.put("action", action);
            jsonCommand.put("value", value);
            jsonCommand.put("timestamp", System.currentTimeMillis());
            jsonCommand.put("client_id", clientId);

            publishMessage("hmi/commands/json", jsonCommand.toString());
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    private void publishSystemStatusJson(String status, String message) {
        try {
            JSONObject statusJson = new JSONObject();
            statusJson.put("system_status", status);
            statusJson.put("message", message);
            statusJson.put("timestamp", System.currentTimeMillis());
            statusJson.put("client_id", clientId);
            statusJson.put("overload_value", currentOverloadValue);
            statusJson.put("auto_valve_enabled", isAutoValveEnabled);
            statusJson.put("auto_starter_enabled", isAutoStarterEnabled);

            publishMessage("hmi/status/json", statusJson.toString());
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    private void publishElectricalReadingsJson() {
        try {
            JSONObject readingsJson = new JSONObject();
            JSONObject voltages = new JSONObject();
            JSONObject currents = new JSONObject();

            voltages.put("ry", baseVoltageRY);
            voltages.put("yb", baseVoltageYB);
            voltages.put("br", baseVoltageBR);

            currents.put("ry", baseCurrentRY);
            currents.put("yb", baseCurrentYB);
            currents.put("br", baseCurrentBR);

            readingsJson.put("voltages", voltages);
            readingsJson.put("currents", currents);
            readingsJson.put("timestamp", System.currentTimeMillis());
            readingsJson.put("system_running", isSystemRunning);
            readingsJson.put("client_id", clientId);

            publishMessage("hmi/readings/json", readingsJson.toString());
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    private void publishNavigationJson(String navigation, String target) {
        try {
            JSONObject navJson = new JSONObject();
            navJson.put("navigation", navigation);
            navJson.put("target", target);
            navJson.put("timestamp", System.currentTimeMillis());
            navJson.put("client_id", clientId);

            publishMessage("hmi/navigation/json", navJson.toString());
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        simulationHandler.removeCallbacks(simulationRunnable);

        // Disconnect MQTT
        if (mqttClient != null && mqttClient.isConnected()) {
            try {
                mqttClient.disconnect();
            } catch (MqttException e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        getSharedPreferences("electrical_panel", MODE_PRIVATE).edit()
                .putInt("overload_value", currentOverloadValue)
                .putBoolean("auto_valve", isAutoValveEnabled)
                .putBoolean("auto_starter", isAutoStarterEnabled)
                .putBoolean("system_running", isSystemRunning)
                .apply();
    }

    @Override
    protected void onResume() {
        super.onResume();
        currentOverloadValue = getSharedPreferences("electrical_panel", MODE_PRIVATE).getInt("overload_value", 30);
        isAutoValveEnabled = getSharedPreferences("electrical_panel", MODE_PRIVATE).getBoolean("auto_valve", false);
        isAutoStarterEnabled = getSharedPreferences("electrical_panel", MODE_PRIVATE).getBoolean("auto_starter", false);
        isSystemRunning = getSharedPreferences("electrical_panel", MODE_PRIVATE).getBoolean("system_running", false);

        updateUI();
        updateOverloadDisplay();
        updateControlButtonState(btnAutoValve, isAutoValveEnabled);
        updateControlButtonState(btnAutoStarter, isAutoStarterEnabled);
    }

    /**
     * Initialize MQTT connection
     */
    private void initializeMqttConnection() {
        new Thread(() -> {
            try {
                MemoryPersistence persistence = new MemoryPersistence();
                mqttClient = new MqttClient(serverUri, clientId, persistence);

                MqttConnectOptions connOpts = new MqttConnectOptions();
                connOpts.setCleanSession(true);
                connOpts.setKeepAliveInterval(60);
                connOpts.setConnectionTimeout(30);

                mqttClient.connect(connOpts);

                // Set callback for receiving messages
                mqttClient.setCallback(new MqttCallback() {
                    @Override
                    public void connectionLost(Throwable cause) {
                        runOnUiThread(() -> {
                            showToast("MQTT connection lost: " + (cause != null ? cause.getMessage() : "Unknown"));
                        });
                    }

                    @Override
                    public void messageArrived(String topic, MqttMessage message) {
                        String msg = new String(message.getPayload());
                        runOnUiThread(() -> {
                            handleIncomingMessage(topic, msg);
                        });
                    }

                    @Override
                    public void deliveryComplete(IMqttDeliveryToken token) {
                        // Message delivery completed
                    }
                });

                runOnUiThread(() -> {
                    showToast("MQTT Connected Successfully");
                    subscribeToTopics();
                });

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    showToast("MQTT Connection Failed: " + e.getMessage());
                });
            }
        }).start();
    }

    /**
     * Subscribe to MQTT topics for receiving commands
     */
    private void subscribeToTopics() {
        new Thread(() -> {
            try {
                if (mqttClient != null && mqttClient.isConnected()) {
                    // Subscribe to control topics
                    mqttClient.subscribe(MQTT_TOPIC_STATUS, QOS);
                    mqttClient.subscribe(MQTT_TOPIC_REMOTE_COMMAND, QOS);
                    mqttClient.subscribe("hmi/commands/json", QOS); // Subscribe to JSON commands

                    runOnUiThread(() -> {
                        showToast("Subscribed to MQTT topics");
                    });
                }
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    showToast("Failed to subscribe to MQTT topics: " + e.getMessage());
                });
            }
        }).start();
    }

    /**
     * Handle incoming MQTT messages (including JSON commands)
     */
    private void handleIncomingMessage(String topic, String message) {
        switch (topic) {
            case "panel/status":
                showToast("Status update: " + message);
                break;
            case "hmi/remote_command":
                if (message.equalsIgnoreCase("stop")) {
                    stopSystem();
                } else if (message.equalsIgnoreCase("start")) {
                    startSystem();
                }
                break;
            case "hmi/commands/json":
                handleJsonCommand(message);
                break;
        }
    }

    /**
     * Handle incoming JSON commands
     */
    private void handleJsonCommand(String jsonMessage) {
        try {
            JSONObject jsonCommand = new JSONObject(jsonMessage);
            String commandType = jsonCommand.optString("command_type", "");
            String action = jsonCommand.optString("action", "");

            switch (commandType) {
                case "system_control":
                    if ("start".equals(action)) {
                        startSystem();
                    } else if ("stop".equals(action)) {
                        stopSystem();
                    }
                    break;
                case "overload_control":
                    int newValue = jsonCommand.optInt("value", currentOverloadValue);
                    if (newValue >= minOverloadValue && newValue <= maxOverloadValue) {
                        currentOverloadValue = newValue;
                        updateOverloadDisplay();
                        publishMessage(TOPIC_OVERLOAD, String.valueOf(currentOverloadValue));
                    }
                    break;
                // Add more JSON command handlers as needed
            }
        } catch (JSONException e) {
            e.printStackTrace();
            showToast("Invalid JSON command received");
        }
    }

    /**
     * Publish MQTT message
     */
    private void publishMessage(String topic, String payload) {
        new Thread(() -> {
            try {
                if (mqttClient != null && mqttClient.isConnected()) {
                    MqttMessage message = new MqttMessage(payload.getBytes());
                    message.setQos(QOS);
                    mqttClient.publish(topic, message);
                }
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> {
                    showToast("Failed to publish message: " + e.getMessage());
                });
            }
        }).start();
    }
}