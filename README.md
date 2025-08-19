💧 Borewell Motor Controller App

A smart Android application designed to monitor and control borewell motors with ease. The app provides real-time monitoring, motor protection, and automation features, making it highly useful for farmers, households, and industries that rely on borewell pumps.

🌟 Features

📊 Real-time Monitoring

Displays voltage (RY, YB, BR) and current readings.

Updates automatically with data received from the MQTT broker.

⚡ Motor Control

Start and Stop motor remotely with a single tap.

Commands published as JSON via MQTT.

🛡️ Safety & Protection

Overload protection to avoid motor damage.

Alerts for unsafe operating conditions.

🔧 Flexible Control Modes

Auto Starter mode

Auto Valve mode

Manual Valve control

⚙️ Automation Settings

Configure Pump Offset (−50 to +50).

Configure Pump Run Time (0–999 seconds).

Values are stored persistently using SharedPreferences.

📱 Modern Android UI

Material Design + Edge-to-Edge layout

Easy navigation across Main Screen, Settings, Contact Us, Manual Valve

Feedback with toast notifications

🛠️ Technical Stack

Language: Java (Android SDK)

Frontend/UI: Material Design Components

Backend/Communication: MQTT (HiveMQ broker)

Data Format: JSON-based commands

Storage: SharedPreferences for persistent settings

📋 Prerequisites

Android Studio (latest version)

Android device or emulator (API level 26+)

MQTT broker (default: HiveMQ test broker)

🚀 Installation

Clone the repository:

git clone [repository-url]
cd borewell-motor-controller


Open the project in Android Studio

Sync Gradle dependencies

Build and run on a connected device or emulator

💻 Running the Application

Launch the app on your Android device

Navigate through the app:

Main Screen → Monitor motor, Start/Stop control

Settings → Configure pump offset & time

Manual Valve → Control valve manually

Contact Us → Developer/support info

The app communicates with the MQTT broker for all motor operations

📁 Project Structure
borewell-motor-controller/
├── MainActivity.java         # Core UI: motor monitoring & controls
├── MqttManager.java          # Singleton MQTT manager
├── SettingsActivity.java     # Automation settings (pump offset & time)
├── ContactUsActivity.java    # Contact info page
├── ManualValveActivity.java  # Manual valve control
└── README.md                 # Project documentation

🔧 How It Works
User Interface

Users interact via a simple, responsive Android interface

Start/Stop buttons, status indicators, and setting controls

Backend Processing

MQTT manager (MqttManager) handles connection, publishing, and subscription

JSON-based payloads exchanged with the broker

AI & Automation Logic

Real-time system status updates

Persistent pump offset & time configurations

Overload protection and feedback alerts

🔒 Security Considerations

MQTT credentials and settings stored securely

SharedPreferences used only for non-sensitive data

Use secure MQTT (SSL/TLS) for production deployments

🚀 Future Enhancements

Cloud integration for remote monitoring

Mobile notifications for overload/fault conditions

Historical data logging

Multi-language support

Role-based access (operator/admin)

🤝 Contributing

Contributions are welcome! Please submit a Pull Request or open an Issue.

📝 License

This project is licensed under the MIT License – see the LICENSE file for details.

👥 Authors

Your Name/Organization

🙏 Acknowledgments

MQTT protocol (HiveMQ broker)

Android SDK + Material Components

Eclipse Paho MQTT Client
