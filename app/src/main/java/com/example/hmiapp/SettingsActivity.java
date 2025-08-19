package com.example.hmiapp;

import androidx.appcompat.app.AppCompatActivity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends AppCompatActivity {

    // UI Components
    private ImageButton btnBack;
    private Button btnPumpOffsetMinus, btnPumpOffsetPlus;
    private Button btnPumpTimePlus, btnPumpTimePlusRight;
    private Button btnPumpTimeMinus, btnPumpTimeMinusRight;
    private TextView tvPumpOffsetValue, tvPumpTimeValue;

    // Settings Values
    private int pumpOffsetValue = 0;
    private int pumpTimeValue = 0;

    // SharedPreferences for storing settings
    private SharedPreferences sharedPreferences;
    private static final String PREFS_NAME = "AutomationSettings";
    private static final String PUMP_OFFSET_KEY = "pump_offset";
    private static final String PUMP_TIME_KEY = "pump_time";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        initializeViews();
        loadSettings();
        setupEventListeners();
        updateDisplayValues();
    }

    private void initializeViews() {
        // Header button
        btnBack = findViewById(R.id.btn_back);

        // Pump offset controls
        btnPumpOffsetMinus = findViewById(R.id.btn_pump_offset_minus);
        btnPumpOffsetPlus = findViewById(R.id.btn_pump_offset_plus);
        tvPumpOffsetValue = findViewById(R.id.tv_pump_offset_value);

        // Pump time controls
        btnPumpTimePlus = findViewById(R.id.btn_pump_time_plus);
        btnPumpTimePlusRight = findViewById(R.id.btn_pump_time_plus_right);
        btnPumpTimeMinus = findViewById(R.id.btn_pump_time_minus);
        btnPumpTimeMinusRight = findViewById(R.id.btn_pump_time_minus_right);
        tvPumpTimeValue = findViewById(R.id.tv_pump_time_value);

        // Initialize SharedPreferences
        sharedPreferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    }

    private void loadSettings() {
        // Load saved values from SharedPreferences
        pumpOffsetValue = sharedPreferences.getInt(PUMP_OFFSET_KEY, 0);
        pumpTimeValue = sharedPreferences.getInt(PUMP_TIME_KEY, 0);
    }

    private void setupEventListeners() {
        // Back button
        btnBack.setOnClickListener(v -> {
            saveSettings();
            finish();
        });

        // Pump Offset Controls
        btnPumpOffsetMinus.setOnClickListener(v -> {
            if (pumpOffsetValue > -50) {
                pumpOffsetValue -= 1;
                updateDisplayValues();
                saveSettings();
                showToast("Pump Offset: " + pumpOffsetValue);
            } else {
                showToast("Minimum pump offset reached");
            }
        });

        btnPumpOffsetPlus.setOnClickListener(v -> {
            if (pumpOffsetValue < 50) {
                pumpOffsetValue += 1;
                updateDisplayValues();
                saveSettings();
                showToast("Pump Offset: " + pumpOffsetValue);
            } else {
                showToast("Maximum pump offset reached");
            }
        });

        // Pump Time Controls
        btnPumpTimePlus.setOnClickListener(v -> {
            if (pumpTimeValue < 999) {
                pumpTimeValue += 10;
                updateDisplayValues();
                saveSettings();
                showToast("Pump Time: " + pumpTimeValue + "s");
            } else {
                showToast("Maximum pump time reached");
            }
        });

        btnPumpTimePlusRight.setOnClickListener(v -> {
            if (pumpTimeValue < 999) {
                pumpTimeValue += 1;
                updateDisplayValues();
                saveSettings();
                showToast("Pump Time: " + pumpTimeValue + "s");
            } else {
                showToast("Maximum pump time reached");
            }
        });

        btnPumpTimeMinus.setOnClickListener(v -> {
            if (pumpTimeValue > 0) {
                pumpTimeValue -= 10;
                if (pumpTimeValue < 0) pumpTimeValue = 0;
                updateDisplayValues();
                saveSettings();
                showToast("Pump Time: " + pumpTimeValue + "s");
            } else {
                showToast("Minimum pump time reached");
            }
        });

        btnPumpTimeMinusRight.setOnClickListener(v -> {
            if (pumpTimeValue > 0) {
                pumpTimeValue -= 1;
                updateDisplayValues();
                saveSettings();
                showToast("Pump Time: " + pumpTimeValue + "s");
            } else {
                showToast("Minimum pump time reached");
            }
        });
    }

    private void updateDisplayValues() {
        tvPumpOffsetValue.setText(String.valueOf(pumpOffsetValue));
        tvPumpTimeValue.setText(String.valueOf(pumpTimeValue));
    }

    private void saveSettings() {
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putInt(PUMP_OFFSET_KEY, pumpOffsetValue);
        editor.putInt(PUMP_TIME_KEY, pumpTimeValue);
        editor.apply();
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onBackPressed() {
        saveSettings();
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveSettings(); // Save settings when activity is paused
    }

    // Static getter methods (optional)
    public static int getPumpOffsetValue(SharedPreferences prefs) {
        return prefs.getInt(PUMP_OFFSET_KEY, 0);
    }

    public static int getPumpTimeValue(SharedPreferences prefs) {
        return prefs.getInt(PUMP_TIME_KEY, 0);
    }
}
