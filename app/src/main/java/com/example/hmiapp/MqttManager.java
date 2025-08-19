package com.example.hmiapp;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

public class MqttManager {
    private static final String TAG = "MqttManager";
    private static MqttManager instance;
    private MqttClient mqttClient;
    private static final String BROKER_URL = "tcp://broker.hivemq.com:1883";
    private static final String CLIENT_ID = "HMIApp_" + System.currentTimeMillis(); // Fixed client ID
    private Context applicationContext;
    private boolean isConnecting = false;
    private boolean showToasts = true; // Flag to control toast messages

    private MqttManager() {
        // Private constructor to enforce singleton
    }

    public static synchronized MqttManager getInstance() {
        if (instance == null) {
            instance = new MqttManager();
        }
        return instance;
    }

    // Initialize with application context (should be done once)
    public void initialize(Context context) {
        if (this.applicationContext == null) {
            this.applicationContext = context.getApplicationContext();
            Log.d(TAG, "MqttManager initialized with context");
        }
    }

    // Set whether to show toast messages
    public void setShowToasts(boolean showToasts) {
        this.showToasts = showToasts;
    }

    // Connect to the MQTT broker
    public void connectMqtt() {
        if (isConnecting) {
            Log.d(TAG, "Already connecting to MQTT...");
            return;
        }

        if (mqttClient != null && mqttClient.isConnected()) {
            Log.d(TAG, "MQTT already connected");
            return;
        }

        isConnecting = true;
        Log.d(TAG, "Starting MQTT connection...");

        new Thread(() -> {
            try {
                if (applicationContext == null) {
                    throw new IllegalStateException("MqttManager not initialized. Call initialize(context) first.");
                }

                // Clean up existing client if any
                if (mqttClient != null) {
                    try {
                        if (mqttClient.isConnected()) {
                            mqttClient.disconnect();
                        }
                        mqttClient.close();
                    } catch (Exception e) {
                        Log.w(TAG, "Error cleaning up old client: " + e.getMessage());
                    }
                }

                MemoryPersistence persistence = new MemoryPersistence();
                mqttClient = new MqttClient(BROKER_URL, CLIENT_ID, persistence);

                MqttConnectOptions connectOptions = new MqttConnectOptions();
                connectOptions.setCleanSession(true);
                connectOptions.setConnectionTimeout(30);
                connectOptions.setKeepAliveInterval(60);
                connectOptions.setAutomaticReconnect(true);
                connectOptions.setMaxInflight(1000);

                Log.d(TAG, "Connecting to MQTT broker: " + BROKER_URL);
                mqttClient.connect(connectOptions);
                Log.d(TAG, "MQTT connected successfully");

                // Notify user on main thread
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (applicationContext != null && showToasts) {
                        Toast.makeText(applicationContext, "MQTT Connected Successfully", Toast.LENGTH_SHORT).show();
                    }
                });

            } catch (MqttException e) {
                Log.e(TAG, "MQTT connection failed", e);
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (applicationContext != null && showToasts) {
                        Toast.makeText(applicationContext, "MQTT Connect failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } finally {
                isConnecting = false;
            }
        }).start();
    }

    // Connect to MQTT with callback
    public void connectMqtt(ConnectionCallback callback) {
        if (isConnecting) {
            Log.d(TAG, "Already connecting to MQTT...");
            if (callback != null) {
                new Handler(Looper.getMainLooper()).postDelayed(() ->
                        callback.onResult(mqttClient != null && mqttClient.isConnected()), 3000);
            }
            return;
        }

        if (mqttClient != null && mqttClient.isConnected()) {
            Log.d(TAG, "MQTT already connected");
            if (callback != null) {
                callback.onResult(true);
            }
            return;
        }

        isConnecting = true;
        Log.d(TAG, "Starting MQTT connection with callback...");

        new Thread(() -> {
            try {
                if (applicationContext == null) {
                    throw new IllegalStateException("MqttManager not initialized. Call initialize(context) first.");
                }

                // Clean up existing client
                if (mqttClient != null) {
                    try {
                        if (mqttClient.isConnected()) {
                            mqttClient.disconnect();
                        }
                        mqttClient.close();
                    } catch (Exception e) {
                        Log.w(TAG, "Error cleaning up old client: " + e.getMessage());
                    }
                }

                MemoryPersistence persistence = new MemoryPersistence();
                mqttClient = new MqttClient(BROKER_URL, CLIENT_ID, persistence);

                MqttConnectOptions connectOptions = new MqttConnectOptions();
                connectOptions.setCleanSession(true);
                connectOptions.setConnectionTimeout(30);
                connectOptions.setKeepAliveInterval(60);
                connectOptions.setAutomaticReconnect(true);
                connectOptions.setMaxInflight(1000);

                Log.d(TAG, "Connecting to MQTT broker with callback: " + BROKER_URL);
                mqttClient.connect(connectOptions);
                Log.d(TAG, "MQTT connected successfully");

                new Handler(Looper.getMainLooper()).post(() -> {
                    if (applicationContext != null && showToasts) {
                        Toast.makeText(applicationContext, "MQTT Connected Successfully", Toast.LENGTH_SHORT).show();
                    }
                    if (callback != null) {
                        callback.onResult(true);
                    }
                });

            } catch (MqttException e) {
                Log.e(TAG, "MQTT connection failed", e);
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (applicationContext != null && showToasts) {
                        Toast.makeText(applicationContext, "MQTT Connect failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                    if (callback != null) {
                        callback.onResult(false);
                    }
                });
            } finally {
                isConnecting = false;
            }
        }).start();
    }

    // Disconnect from MQTT
    public void disconnect() {
        try {
            if (mqttClient != null && mqttClient.isConnected()) {
                mqttClient.disconnect();
                mqttClient.close();
                Log.d(TAG, "MQTT disconnected");
            }
        } catch (MqttException e) {
            Log.e(TAG, "Error disconnecting MQTT", e);
        }
    }

    // Check if connected
    public boolean isConnected() {
        boolean connected = mqttClient != null && mqttClient.isConnected();
        Log.d(TAG, "MQTT connection status: " + connected);
        return connected;
    }

    // Check if currently connecting
    public boolean isConnecting() {
        return isConnecting;
    }

    // Publish a message with detailed logging
    public void publishMessage(String topic, String payload) {
        Log.d(TAG, "Attempting to publish - Topic: " + topic + ", Payload: " + payload);

        new Thread(() -> {
            try {
                if (mqttClient != null && mqttClient.isConnected()) {
                    MqttMessage message = new MqttMessage(payload.getBytes());
                    message.setQos(1); // QoS 1 = At least once
                    message.setRetained(false);

                    mqttClient.publish(topic, message);
                    Log.d(TAG, "Message published successfully - Topic: " + topic);

                    // Optional feedback to user
                    if (applicationContext != null && showToasts) {
                        new Handler(Looper.getMainLooper()).post(() ->
                                Toast.makeText(applicationContext, "Published: " + topic, Toast.LENGTH_SHORT).show()
                        );
                    }
                } else {
                    Log.w(TAG, "Cannot publish message - MQTT not connected");
                    if (applicationContext != null && showToasts) {
                        new Handler(Looper.getMainLooper()).post(() ->
                                Toast.makeText(applicationContext, "MQTT not connected - Message not sent", Toast.LENGTH_SHORT).show()
                        );
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to publish message - Topic: " + topic, e);
                if (applicationContext != null && showToasts) {
                    new Handler(Looper.getMainLooper()).post(() ->
                            Toast.makeText(applicationContext, "Publish failed: " + e.getMessage(), Toast.LENGTH_SHORT).show()
                    );
                }
            }
        }).start();
    }

    // Publish message silently (without toast notifications but with logging)
    public void publishMessageSilently(String topic, String payload) {
        Log.d(TAG, "Attempting to publish silently - Topic: " + topic + ", Payload: " + payload);

        new Thread(() -> {
            try {
                if (mqttClient != null && mqttClient.isConnected()) {
                    MqttMessage message = new MqttMessage(payload.getBytes());
                    message.setQos(1);
                    message.setRetained(false);
                    mqttClient.publish(topic, message);
                    Log.d(TAG, "Message published silently - Topic: " + topic);
                } else {
                    Log.w(TAG, "Cannot publish message silently - MQTT not connected");
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to publish message silently - Topic: " + topic, e);
            }
        }).start();
    }

    // Force reconnection
    public void forceReconnect() {
        Log.d(TAG, "Force reconnecting MQTT...");
        new Thread(() -> {
            try {
                if (mqttClient != null && mqttClient.isConnected()) {
                    mqttClient.disconnect();
                }
            } catch (Exception e) {
                Log.w(TAG, "Error during force disconnect: " + e.getMessage());
            }

            // Wait a moment then reconnect
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            connectMqtt();
        }).start();
    }

    // Get connection details for debugging
    public String getConnectionDetails() {
        if (mqttClient == null) {
            return "MQTT Client: null";
        }

        return "MQTT Client ID: " + CLIENT_ID +
                ", Connected: " + mqttClient.isConnected() +
                ", Broker: " + BROKER_URL;
    }

    // Getter for raw MqttClient (optional, for advanced use)
    public MqttClient getMqttClient() {
        return mqttClient;
    }

    // Connection callback interface
    public interface ConnectionCallback {
        void onResult(boolean isConnected);
    }
}