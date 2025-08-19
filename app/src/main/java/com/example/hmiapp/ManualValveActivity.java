package com.example.hmiapp;

import android.os.Bundle;
import android.os.Handler;
import android.widget.ImageButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONException;
import org.json.JSONObject;

public class ManualValveActivity extends AppCompatActivity {

    // UI Components
    private TextView valve1Status, valve2Status, valve3Status;
    private Switch valve1Switch, valve2Switch, valve3Switch;

    // MQTT Topics
    private static final String MQTT_TOPIC_SINGLE = "ACPIPL/manual_valve";
    private static final String MQTT_TOPIC_VALVE1 = "ACPIPL/valve1";
    private static final String MQTT_TOPIC_VALVE2 = "ACPIPL/valve2";
    private static final String MQTT_TOPIC_VALVE3 = "ACPIPL/valve3";

    // Configuration
    private static final int RECONNECT_DELAY = 3000; // 3 seconds
    private static final int CONNECTION_TIMEOUT = 5000; // 5 seconds
    private static final boolean ENABLE_DETAILED_MESSAGES = true; // Set to false to disable monitoring messages

    // Client identification
    private final String clientId = "ManualValveClient_" + System.currentTimeMillis();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manual_valve);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initializeViews();
        initializeDefaultStates();
        initializeMqtt();
        setupEventListeners();

        // Publish activity started event
        sendDetailedMessage("navigation", createNavigationJson("activity_started", "ManualValveActivity"));
    }

    /**
     * Initialize UI components
     */
    private void initializeViews() {
        valve1Status = findViewById(R.id.valve1_status);
        valve2Status = findViewById(R.id.valve2_status);
        valve3Status = findViewById(R.id.valve3_status);
        valve1Switch = findViewById(R.id.valve1_switch);
        valve2Switch = findViewById(R.id.valve2_switch);
        valve3Switch = findViewById(R.id.valve3_switch);

        android.util.Log.d("ManualValve", "UI components initialized");
    }

    /**
     * Set default valve states: Valve 1 ON, others OFF
     */
    private void initializeDefaultStates() {
        valve1Switch.setChecked(true);
        valve2Switch.setChecked(false);
        valve3Switch.setChecked(false);

        updateValveStatusDisplay(valve1Status, true);
        updateValveStatusDisplay(valve2Status, false);
        updateValveStatusDisplay(valve3Status, false);

        android.util.Log.d("ManualValve", "Default states set: V1=ON, V2=OFF, V3=OFF");
    }

    /**
     * Initialize MQTT connection
     */
    private void initializeMqtt() {
        // Always initialize MQTT Manager to ensure context is set
        MqttManager.getInstance().initialize(this);
        android.util.Log.d("ManualValve", "MQTT Manager initialized");
        android.util.Log.d("ManualValve", MqttManager.getInstance().getConnectionDetails());

        // Ensure MQTT connection
        ensureMqttConnection();
    }

    /**
     * Setup event listeners for UI components
     */
    private void setupEventListeners() {
        ImageButton backButton = findViewById(R.id.btn_back);

        // Back button functionality
        backButton.setOnClickListener(v -> {
            sendDetailedMessage("navigation", createNavigationJson("back", "MainActivity"));
            onBackPressed();
        });

        // Set switch listeners with improved handling
        valve1Switch.setOnCheckedChangeListener((buttonView, isChecked) ->
                handleSwitchToggle("valve1", valve1Switch, valve1Status, isChecked));

        valve2Switch.setOnCheckedChangeListener((buttonView, isChecked) ->
                handleSwitchToggle("valve2", valve2Switch, valve2Status, isChecked));

        valve3Switch.setOnCheckedChangeListener((buttonView, isChecked) ->
                handleSwitchToggle("valve3", valve3Switch, valve3Status, isChecked));

        android.util.Log.d("ManualValve", "Event listeners configured");
    }

    // ========================================================================================
    // CORE VALVE CONTROL METHODS
    // ========================================================================================

    /**
     * PRIORITY METHOD: Send simple ON/OFF message to individual valve topic
     * This is the primary method for valve control
     */
    private void sendSimpleValveCommand(String valveName, boolean state) {
        String topic = getValveTopic(valveName);
        if (topic == null) return;

        String message = state ? "ON" : "OFF";

        android.util.Log.d("ManualValve", String.format("Sending: %s -> %s", topic, message));

        if (MqttManager.getInstance().isConnected()) {
            try {
                MqttManager.getInstance().publishMessageSilently(topic, message);
                android.util.Log.d("ManualValve", "✓ Message sent successfully");

                // Optional: Show confirmation toast
                showToast(String.format("%s: %s", valveName.toUpperCase(), message), Toast.LENGTH_SHORT);

            } catch (Exception e) {
                android.util.Log.e("ManualValve", "Failed to send message", e);
                showToast("Failed to send valve command", Toast.LENGTH_SHORT);
            }
        } else {
            android.util.Log.w("ManualValve", "MQTT not connected - queuing reconnect");
            attemptReconnectAndSend(topic, message);
        }
    }

    /**
     * Get MQTT topic for valve name
     */
    private String getValveTopic(String valveName) {
        switch (valveName.toLowerCase()) {
            case "valve1": return MQTT_TOPIC_VALVE1;
            case "valve2": return MQTT_TOPIC_VALVE2;
            case "valve3": return MQTT_TOPIC_VALVE3;
            default:
                android.util.Log.e("ManualValve", "Invalid valve name: " + valveName);
                return null;
        }
    }

    /**
     * IMPROVED: Handle switch toggle with better error handling
     */
    private void handleSwitchToggle(String valveName, Switch toggledSwitch,
                                    TextView statusView, boolean isChecked) {

        // Enforce "at least one valve ON" rule
        if (!isChecked && getActiveValveCount() == 1 && toggledSwitch.isChecked()) {
            toggledSwitch.setChecked(true); // Prevent turning off last valve
            showWarningDialog();
            sendDetailedMessage("valve_command",
                    createValveCommandJson(valveName, "toggle_rejected", false, "At least one valve must remain ON"));
            return;
        }

        // Update UI
        updateValveStatusDisplay(statusView, isChecked);

        // Send MQTT command (PRIORITY: Simple message first)
        sendSimpleValveCommand(valveName, isChecked);

        // Optional: Send detailed message to single topic for monitoring
        if (ENABLE_DETAILED_MESSAGES) {
            sendDetailedValveStatus(valveName, isChecked);
        }

        android.util.Log.i("ManualValve",
                String.format("Valve %s: %s", valveName, isChecked ? "ON" : "OFF"));
    }

    /**
     * IMPROVED: Batch send all valve states
     */
    private void sendAllValveStates() {
        if (!MqttManager.getInstance().isConnected()) {
            showToast("MQTT not connected", Toast.LENGTH_SHORT);
            return;
        }

        android.util.Log.d("ManualValve", "Sending all valve states...");

        // Send current state for each valve
        sendSimpleValveCommand("valve1", valve1Switch.isChecked());
        sendSimpleValveCommand("valve2", valve2Switch.isChecked());
        sendSimpleValveCommand("valve3", valve3Switch.isChecked());

        // Create summary
        String summary = String.format("Sent: V1=%s V2=%s V3=%s",
                valve1Switch.isChecked() ? "ON" : "OFF",
                valve2Switch.isChecked() ? "ON" : "OFF",
                valve3Switch.isChecked() ? "ON" : "OFF");

        showToast(summary, Toast.LENGTH_LONG);
        android.util.Log.i("ManualValve", summary);
    }

    // ========================================================================================
    // CONNECTION MANAGEMENT
    // ========================================================================================

    /**
     * IMPROVED: Connection handling with timeout
     */
    private void ensureMqttConnection() {
        android.util.Log.d("ManualValve", "Ensuring MQTT connection...");
        android.util.Log.d("ManualValve", "Current status: " + MqttManager.getInstance().isConnected());

        if (MqttManager.getInstance().isConnected()) {
            android.util.Log.d("ManualValve", "MQTT already connected");
            onConnectionReady();
            return;
        }

        if (MqttManager.getInstance().isConnecting()) {
            android.util.Log.d("ManualValve", "MQTT connecting, waiting...");
            showToast("Connecting to MQTT...", Toast.LENGTH_SHORT);

            // Wait for connection with timeout
            new Handler().postDelayed(() -> {
                if (MqttManager.getInstance().isConnected()) {
                    onConnectionReady();
                } else {
                    android.util.Log.w("ManualValve", "Connection timeout, trying force connect");
                    forceReconnect();
                }
            }, CONNECTION_TIMEOUT);
            return;
        }

        // Not connected, initiate connection
        android.util.Log.d("ManualValve", "Initiating MQTT connection...");
        showToast("Connecting to MQTT...", Toast.LENGTH_SHORT);

        MqttManager.getInstance().connectMqtt(isConnected -> {
            if (isConnected) {
                android.util.Log.i("ManualValve", "MQTT connected successfully");
                showToast("MQTT connected", Toast.LENGTH_SHORT);
                onConnectionReady();
            } else {
                android.util.Log.e("ManualValve", "MQTT connection failed");
                showToast("MQTT connection failed", Toast.LENGTH_LONG);

                // Retry once
                new Handler().postDelayed(this::forceReconnect, RECONNECT_DELAY);
            }
        });
    }

    /**
     * Called when MQTT connection is ready
     */
    private void onConnectionReady() {
        android.util.Log.d("ManualValve", "Connection ready - sending initial states");

        // Send initial valve states
        sendInitialValveStates();

        // Optional: Send system status to single topic
        if (ENABLE_DETAILED_MESSAGES) {
            sendSystemStatus("connected", "MQTT connection established");
        }
    }

    /**
     * Force reconnect with better error handling
     */
    private void forceReconnect() {
        android.util.Log.d("ManualValve", "Force reconnecting MQTT...");

        new Thread(() -> {
            try {
                MqttManager.getInstance().forceReconnect();
                Thread.sleep(RECONNECT_DELAY);

                runOnUiThread(() -> {
                    if (MqttManager.getInstance().isConnected()) {
                        android.util.Log.i("ManualValve", "Force reconnect successful");
                        showToast("MQTT reconnected", Toast.LENGTH_SHORT);
                        onConnectionReady();
                    } else {
                        android.util.Log.e("ManualValve", "Force reconnect failed");
                        showToast("Connection failed - check network", Toast.LENGTH_LONG);
                    }
                });

            } catch (Exception e) {
                android.util.Log.e("ManualValve", "Reconnect error", e);
                runOnUiThread(() ->
                        showToast("Reconnect error: " + e.getMessage(), Toast.LENGTH_LONG));
            }
        }).start();
    }

    /**
     * Attempt to reconnect and send queued message
     */
    private void attemptReconnectAndSend(String topic, String message) {
        android.util.Log.w("ManualValve", "Queuing message for reconnect: " + topic + " = " + message);
        showToast("MQTT not connected - trying to reconnect...", Toast.LENGTH_SHORT);

        // Try quick reconnect
        forceReconnect();

        // Queue the message to send after reconnect
        new Handler().postDelayed(() -> {
            if (MqttManager.getInstance().isConnected()) {
                android.util.Log.d("ManualValve", "Sending queued message after reconnect");
                MqttManager.getInstance().publishMessageSilently(topic, message);
                showToast("Command sent after reconnect", Toast.LENGTH_SHORT);
            } else {
                android.util.Log.e("ManualValve", "Still not connected - message lost");
                showToast("Command failed - MQTT not connected", Toast.LENGTH_LONG);
            }
        }, RECONNECT_DELAY + 1000);
    }

    // ========================================================================================
    // INITIALIZATION AND STATE MANAGEMENT
    // ========================================================================================

    /**
     * Send initial valve states on startup/connection
     */
    private void sendInitialValveStates() {
        android.util.Log.d("ManualValve", "Sending initial valve states...");

        if (!MqttManager.getInstance().isConnected()) {
            android.util.Log.w("ManualValve", "Cannot send initial states - MQTT not connected");
            showToast("Cannot send initial states - MQTT not connected", Toast.LENGTH_SHORT);
            return;
        }

        // Send MQTT messages for current switch states
        sendSimpleValveCommand("valve1", valve1Switch.isChecked());
        sendSimpleValveCommand("valve2", valve2Switch.isChecked());
        sendSimpleValveCommand("valve3", valve3Switch.isChecked());

        // Optional: Send detailed status
        if (ENABLE_DETAILED_MESSAGES) {
            sendDetailedMessage("valve_status", createValveStatusJson("initialization", "Initial valve states set"));
            sendDetailedMessage("system_status", createCompleteSystemJson());
        }

        String statesSummary = String.format("Initial states: V1=%s, V2=%s, V3=%s",
                valve1Switch.isChecked() ? "ON" : "OFF",
                valve2Switch.isChecked() ? "ON" : "OFF",
                valve3Switch.isChecked() ? "ON" : "OFF");

        showToast(statesSummary, Toast.LENGTH_LONG);
        android.util.Log.d("ManualValve", "Initial valve states sent: " + statesSummary);
    }

    // ========================================================================================
    // UI HELPER METHODS
    // ========================================================================================

    /**
     * Update valve status display
     */
    private void updateValveStatusDisplay(TextView statusView, boolean isOn) {
        statusView.setText(isOn ? "ON" : "OFF");
        statusView.setTextColor(getResources().getColor(
                isOn ? android.R.color.holo_green_dark : android.R.color.darker_gray));
    }

    /**
     * Show warning dialog when trying to turn all valves OFF
     */
    private void showWarningDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Warning")
                .setMessage("At least one valve must remain ON.")
                .setPositiveButton("OK", (dialog, which) -> {
                    dialog.dismiss();
                    if (ENABLE_DETAILED_MESSAGES) {
                        sendDetailedMessage("user_interaction",
                                createUserInteractionJson("warning_dialog", "dismissed", "User acknowledged valve warning"));
                    }
                })
                .setCancelable(false)
                .setIcon(R.drawable.warning2) // Make sure this drawable exists
                .show();

        if (ENABLE_DETAILED_MESSAGES) {
            sendDetailedMessage("user_interaction",
                    createUserInteractionJson("warning_dialog", "shown", "At least one valve must remain ON"));
        }
    }

    /**
     * Get count of active valves
     */
    private int getActiveValveCount() {
        int count = 0;
        if (valve1Switch.isChecked()) count++;
        if (valve2Switch.isChecked()) count++;
        if (valve3Switch.isChecked()) count++;
        return count;
    }

    /**
     * Show toast message
     */
    private void showToast(String message, int duration) {
        runOnUiThread(() -> Toast.makeText(this, message, duration).show());
    }

    // ========================================================================================
    // DETAILED MESSAGING (OPTIONAL - for monitoring)
    // ========================================================================================

    /**
     * Send detailed message to single topic (optional monitoring)
     */
    private void sendDetailedMessage(String messageType, JSONObject messageData) {
        if (!ENABLE_DETAILED_MESSAGES) return;

        try {
            JSONObject wrapper = new JSONObject();
            wrapper.put("message_type", messageType);
            wrapper.put("timestamp", System.currentTimeMillis());
            wrapper.put("client_id", clientId);
            wrapper.put("activity", "ManualValveActivity");
            wrapper.put("payload", messageData);

            android.util.Log.d("ManualValve", "Publishing to " + MQTT_TOPIC_SINGLE + ": " + wrapper.toString());

            if (MqttManager.getInstance().isConnected()) {
                MqttManager.getInstance().publishMessageSilently(MQTT_TOPIC_SINGLE, wrapper.toString());
            } else {
                android.util.Log.w("ManualValve", "Cannot publish detailed message - MQTT not connected");
            }
        } catch (JSONException e) {
            android.util.Log.e("ManualValve", "Error creating detailed message JSON", e);
        }
    }

    /**
     * Send detailed valve status
     */
    private void sendDetailedValveStatus(String valveName, boolean isChecked) {
        sendDetailedMessage("valve_command",
                createValveCommandJson(valveName, "toggle", isChecked, "Valve toggled successfully"));
        sendDetailedMessage("valve_status",
                createValveStatusJson("valve_toggled", valveName + " valve " + (isChecked ? "opened" : "closed")));
    }

    /**
     * Send detailed system status
     */
    private void sendSystemStatus(String event, String message) {
        if (!ENABLE_DETAILED_MESSAGES) return;

        try {
            JSONObject statusJson = new JSONObject();
            statusJson.put("event", event);
            statusJson.put("message", message);
            statusJson.put("timestamp", System.currentTimeMillis());
            statusJson.put("valve_states", createValveStatesJson());

            sendDetailedMessage("system_status", statusJson);
        } catch (JSONException e) {
            android.util.Log.e("ManualValve", "Error creating system status", e);
        }
    }

    // ========================================================================================
    // JSON CREATION METHODS (for detailed messaging)
    // ========================================================================================

    /**
     * Create valve command JSON
     */
    private JSONObject createValveCommandJson(String valveName, String action, boolean state, String message) {
        try {
            JSONObject commandJson = new JSONObject();
            commandJson.put("valve_name", valveName);
            commandJson.put("action", action);
            commandJson.put("state", state);
            commandJson.put("state_text", state ? "ON" : "OFF");
            commandJson.put("message", message);
            return commandJson;
        } catch (JSONException e) {
            android.util.Log.e("ManualValve", "Error creating valve command JSON", e);
            return new JSONObject();
        }
    }

    /**
     * Create valve status JSON
     */
    private JSONObject createValveStatusJson(String eventType, String message) {
        try {
            JSONObject statusJson = new JSONObject();
            statusJson.put("event_type", eventType);
            statusJson.put("message", message);
            statusJson.put("valve_states", createValveStatesJson());
            statusJson.put("active_valves_count", getActiveValveCount());
            return statusJson;
        } catch (JSONException e) {
            android.util.Log.e("ManualValve", "Error creating valve status JSON", e);
            return new JSONObject();
        }
    }

    /**
     * Create complete system JSON
     */
    private JSONObject createCompleteSystemJson() {
        try {
            JSONObject systemJson = new JSONObject();
            JSONObject valveDetails = new JSONObject();

            // Valve 1 details
            JSONObject valve1Info = new JSONObject();
            valve1Info.put("state", valve1Switch.isChecked());
            valve1Info.put("status_text", valve1Status.getText().toString());
            valve1Info.put("mqtt_topic", MQTT_TOPIC_VALVE1);

            // Valve 2 details
            JSONObject valve2Info = new JSONObject();
            valve2Info.put("state", valve2Switch.isChecked());
            valve2Info.put("status_text", valve2Status.getText().toString());
            valve2Info.put("mqtt_topic", MQTT_TOPIC_VALVE2);

            // Valve 3 details
            JSONObject valve3Info = new JSONObject();
            valve3Info.put("state", valve3Switch.isChecked());
            valve3Info.put("status_text", valve3Status.getText().toString());
            valve3Info.put("mqtt_topic", MQTT_TOPIC_VALVE3);

            valveDetails.put("valve1", valve1Info);
            valveDetails.put("valve2", valve2Info);
            valveDetails.put("valve3", valve3Info);

            systemJson.put("system_type", "manual_valve_control");
            systemJson.put("valve_details", valveDetails);
            systemJson.put("total_valves", 3);
            systemJson.put("active_valves", getActiveValveCount());
            systemJson.put("safety_rule", "at_least_one_valve_must_be_on");

            return systemJson;
        } catch (JSONException e) {
            android.util.Log.e("ManualValve", "Error creating system JSON", e);
            return new JSONObject();
        }
    }

    /**
     * Create valve states JSON object
     */
    private JSONObject createValveStatesJson() {
        try {
            JSONObject states = new JSONObject();
            states.put("valve1", valve1Switch.isChecked());
            states.put("valve2", valve2Switch.isChecked());
            states.put("valve3", valve3Switch.isChecked());
            states.put("active_count", getActiveValveCount());
            return states;
        } catch (JSONException e) {
            android.util.Log.e("ManualValve", "Error creating valve states JSON", e);
            return new JSONObject();
        }
    }

    /**
     * Create connection status JSON
     */
    private JSONObject createConnectionStatusJson(boolean isConnected, String message) {
        try {
            JSONObject connectionJson = new JSONObject();
            connectionJson.put("mqtt_connected", isConnected);
            connectionJson.put("message", message);
            connectionJson.put("connection_event", isConnected ? "connected" : "disconnected");
            return connectionJson;
        } catch (JSONException e) {
            android.util.Log.e("ManualValve", "Error creating connection status JSON", e);
            return new JSONObject();
        }
    }

    /**
     * Create navigation JSON
     */
    private JSONObject createNavigationJson(String action, String target) {
        try {
            JSONObject navJson = new JSONObject();
            navJson.put("navigation_action", action);
            navJson.put("source_activity", "ManualValveActivity");
            navJson.put("target_activity", target);
            return navJson;
        } catch (JSONException e) {
            android.util.Log.e("ManualValve", "Error creating navigation JSON", e);
            return new JSONObject();
        }
    }

    /**
     * Create user interaction JSON
     */
    private JSONObject createUserInteractionJson(String interactionType, String action, String details) {
        try {
            JSONObject interactionJson = new JSONObject();
            interactionJson.put("interaction_type", interactionType);
            interactionJson.put("action", action);
            interactionJson.put("details", details);
            return interactionJson;
        } catch (JSONException e) {
            android.util.Log.e("ManualValve", "Error creating user interaction JSON", e);
            return new JSONObject();
        }
    }

    // ========================================================================================
    // ACTIVITY LIFECYCLE METHODS
    // ========================================================================================

    @Override
    protected void onResume() {
        super.onResume();
        android.util.Log.d("ManualValve", "Activity resumed");

        // Check MQTT connection when activity resumes
        ensureMqttConnection();

        // Publish activity resumed event
        if (ENABLE_DETAILED_MESSAGES) {
            sendDetailedMessage("navigation", createNavigationJson("activity_resumed", "ManualValveActivity"));
        }

        // Send current valve system state if connected
        new Handler().postDelayed(() -> {
            if (MqttManager.getInstance().isConnected()) {
                sendAllValveStates();
                if (ENABLE_DETAILED_MESSAGES) {
                    sendDetailedMessage("system_status", createCompleteSystemJson());
                }
            }
        }, 1000); // Wait 1 second to ensure connection is stable
    }

    @Override
    protected void onPause() {
        super.onPause();
        android.util.Log.d("ManualValve", "Activity paused");

        // Publish activity paused event
        if (ENABLE_DETAILED_MESSAGES) {
            sendDetailedMessage("navigation", createNavigationJson("activity_paused", "ManualValveActivity"));

            // Publish final valve system state before pausing
            if (MqttManager.getInstance().isConnected()) {
                sendDetailedMessage("system_status", createCompleteSystemJson());
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        android.util.Log.d("ManualValve", "Activity destroyed");

        // Publish activity destroyed event
        if (ENABLE_DETAILED_MESSAGES) {
            sendDetailedMessage("navigation", createNavigationJson("activity_destroyed", "ManualValveActivity"));
        }
    }

    // ========================================================================================
    // TESTING AND DEBUG METHODS
    // ========================================================================================

    /**
     * TEST METHOD: Verify MQTT communication
     */
    public void testMqttCommunication() {
        android.util.Log.d("ManualValve", "=== TESTING MQTT COMMUNICATION ===");
        android.util.Log.d("ManualValve", "Simple Topics: " + MQTT_TOPIC_VALVE1 + ", " + MQTT_TOPIC_VALVE2 + ", " + MQTT_TOPIC_VALVE3);
        android.util.Log.d("ManualValve", "Detailed Topic: " + MQTT_TOPIC_SINGLE);
        android.util.Log.d("ManualValve", MqttManager.getInstance().getConnectionDetails());

        if (!MqttManager.getInstance().isConnected()) {
            showToast("MQTT not connected - cannot test", Toast.LENGTH_SHORT);
            return;
        }

        showToast("Running MQTT test...", Toast.LENGTH_SHORT);

        // Test sequence
        new Handler().post(() -> {
            android.util.Log.d("ManualValve", "Test 1: All valves ON");
            sendSimpleValveCommand("valve1", true);
            sendSimpleValveCommand("valve2", true);
            sendSimpleValveCommand("valve3", true);
        });

        new Handler().postDelayed(() -> {
            android.util.Log.d("ManualValve", "Test 2: Alternate pattern");
            sendSimpleValveCommand("valve1", true);
            sendSimpleValveCommand("valve2", false);
            sendSimpleValveCommand("valve3", true);
        }, 2000);

        new Handler().postDelayed(() -> {
            android.util.Log.d("ManualValve", "Test 3: Back to initial state");
            sendSimpleValveCommand("valve1", true);
            sendSimpleValveCommand("valve2", false);
            sendSimpleValveCommand("valve3", false);

            showToast("MQTT test completed - check broker logs", Toast.LENGTH_LONG);
            android.util.Log.d("ManualValve", "=== MQTT TEST COMPLETED ===");
        }, 4000);
    }

    /**
     * DEBUG: Force full MQTT test
     */
    public void debugFullMqttTest() {
        android.util.Log.d("ManualValve", "=== FORCE FULL MQTT TEST ===");

        // Force reconnect first
        forceReconnect();

        // Wait and then test
        new Handler().postDelayed(() -> {
            if (MqttManager.getInstance().isConnected()) {
                testMqttCommunication();

                // Also test detailed messaging if enabled
                if (ENABLE_DETAILED_MESSAGES) {
                    sendDetailedMessage("valve_command", createValveCommandJson("valve1", "debug_test", true, "Debug test command"));
                    sendDetailedMessage("system_status", createCompleteSystemJson());
                }

                android.util.Log.d("ManualValve", "Debug test completed");
                showToast("Debug test completed - check both simple and detailed topics", Toast.LENGTH_LONG);
            } else {
                showToast("Debug test failed - MQTT not connected", Toast.LENGTH_SHORT);
            }
        }, 5000); // Wait 5 seconds for reconnection
    }

    /**
     * Get current configuration summary
     */
    public void showConfigurationSummary() {
        String summary = String.format(
                "MQTT Configuration:\n" +
                        "Simple Topics: %s, %s, %s\n" +
                        "Detailed Topic: %s\n" +
                        "Detailed Messages: %s\n" +
                        "Connection: %s\n" +
                        "Current States: V1=%s, V2=%s, V3=%s",
                MQTT_TOPIC_VALVE1, MQTT_TOPIC_VALVE2, MQTT_TOPIC_VALVE3,
                MQTT_TOPIC_SINGLE,
                ENABLE_DETAILED_MESSAGES ? "Enabled" : "Disabled",
                MqttManager.getInstance().isConnected() ? "Connected" : "Disconnected",
                valve1Switch.isChecked() ? "ON" : "OFF",
                valve2Switch.isChecked() ? "ON" : "OFF",
                valve3Switch.isChecked() ? "ON" : "OFF"
        );

        android.util.Log.d("ManualValve", summary);

        new AlertDialog.Builder(this)
                .setTitle("Configuration Summary")
                .setMessage(summary)
                .setPositiveButton("OK", null)
                .setNeutralButton("Test MQTT", (dialog, which) -> testMqttCommunication())
                .show();
    }

    /**
     * Emergency method to send all valve states immediately
     */
    public void emergencySendAllStates() {
        android.util.Log.d("ManualValve", "=== EMERGENCY SEND ALL STATES ===");

        if (!MqttManager.getInstance().isConnected()) {
            forceReconnect();

            new Handler().postDelayed(() -> {
                if (MqttManager.getInstance().isConnected()) {
                    sendAllValveStates();
                    showToast("Emergency states sent after reconnect", Toast.LENGTH_LONG);
                } else {
                    showToast("Emergency send failed - no connection", Toast.LENGTH_LONG);
                }
            }, RECONNECT_DELAY);
        } else {
            sendAllValveStates();
            showToast("Emergency states sent", Toast.LENGTH_SHORT);
        }
    }

    /**
     * Manual valve state override (for testing/emergency)
     */
    public void setValveStateManually(String valveName, boolean state) {
        android.util.Log.d("ManualValve", "Manual override: " + valveName + " = " + state);

        switch (valveName.toLowerCase()) {
            case "valve1":
                valve1Switch.setChecked(state);
                updateValveStatusDisplay(valve1Status, state);
                break;
            case "valve2":
                valve2Switch.setChecked(state);
                updateValveStatusDisplay(valve2Status, state);
                break;
            case "valve3":
                valve3Switch.setChecked(state);
                updateValveStatusDisplay(valve3Status, state);
                break;
        }

        // Send the command
        sendSimpleValveCommand(valveName, state);

        // Ensure at least one valve remains on
        if (getActiveValveCount() == 0) {
            android.util.Log.w("ManualValve", "Manual override would turn all valves OFF - reverting valve1 to ON");
            valve1Switch.setChecked(true);
            updateValveStatusDisplay(valve1Status, true);
            sendSimpleValveCommand("valve1", true);
            showToast("Reverted valve1 to ON - safety rule", Toast.LENGTH_LONG);
        }
    }

    /**
     * Batch test all valve combinations
     */
    public void testAllValveCombinations() {
        if (!MqttManager.getInstance().isConnected()) {
            showToast("MQTT not connected - cannot run combination test", Toast.LENGTH_SHORT);
            return;
        }

        android.util.Log.d("ManualValve", "=== TESTING ALL VALVE COMBINATIONS ===");
        showToast("Running valve combination test...", Toast.LENGTH_SHORT);

        // Test patterns with delays
        Handler handler = new Handler();

        // Pattern 1: V1 only
        handler.postDelayed(() -> {
            android.util.Log.d("ManualValve", "Pattern 1: V1=ON, V2=OFF, V3=OFF");
            sendSimpleValveCommand("valve1", true);
            sendSimpleValveCommand("valve2", false);
            sendSimpleValveCommand("valve3", false);
        }, 1000);

        // Pattern 2: V2 only
        handler.postDelayed(() -> {
            android.util.Log.d("ManualValve", "Pattern 2: V1=OFF, V2=ON, V3=OFF");
            sendSimpleValveCommand("valve1", false);
            sendSimpleValveCommand("valve2", true);
            sendSimpleValveCommand("valve3", false);
        }, 3000);

        // Pattern 3: V3 only
        handler.postDelayed(() -> {
            android.util.Log.d("ManualValve", "Pattern 3: V1=OFF, V2=OFF, V3=ON");
            sendSimpleValveCommand("valve1", false);
            sendSimpleValveCommand("valve2", false);
            sendSimpleValveCommand("valve3", true);
        }, 5000);

        // Pattern 4: V1 + V2
        handler.postDelayed(() -> {
            android.util.Log.d("ManualValve", "Pattern 4: V1=ON, V2=ON, V3=OFF");
            sendSimpleValveCommand("valve1", true);
            sendSimpleValveCommand("valve2", true);
            sendSimpleValveCommand("valve3", false);
        }, 7000);

        // Pattern 5: V2 + V3
        handler.postDelayed(() -> {
            android.util.Log.d("ManualValve", "Pattern 5: V1=OFF, V2=ON, V3=ON");
            sendSimpleValveCommand("valve1", false);
            sendSimpleValveCommand("valve2", true);
            sendSimpleValveCommand("valve3", true);
        }, 9000);

        // Pattern 6: V1 + V3
        handler.postDelayed(() -> {
            android.util.Log.d("ManualValve", "Pattern 6: V1=ON, V2=OFF, V3=ON");
            sendSimpleValveCommand("valve1", true);
            sendSimpleValveCommand("valve2", false);
            sendSimpleValveCommand("valve3", true);
        }, 11000);

        // Pattern 7: All ON
        handler.postDelayed(() -> {
            android.util.Log.d("ManualValve", "Pattern 7: V1=ON, V2=ON, V3=ON");
            sendSimpleValveCommand("valve1", true);
            sendSimpleValveCommand("valve2", true);
            sendSimpleValveCommand("valve3", true);
        }, 13000);

        // Return to initial state
        handler.postDelayed(() -> {
            android.util.Log.d("ManualValve", "Returning to initial state: V1=ON, V2=OFF, V3=OFF");
            sendSimpleValveCommand("valve1", true);
            sendSimpleValveCommand("valve2", false);
            sendSimpleValveCommand("valve3", false);

            showToast("Valve combination test completed", Toast.LENGTH_LONG);
            android.util.Log.d("ManualValve", "=== VALVE COMBINATION TEST COMPLETED ===");
        }, 15000);
    }
}