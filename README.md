# ETA Aquilo PRO — Nothing OS Companion App & Widget

Native Android companion app, resizable Jetpack Glance home-screen widget, and Quick Settings Tile for the **ETA Aquilo PRO 7243 90000** (3irobotix AIoT cloud) styled in a Nothing OS × Tesla industrial monochrome theme.

## Features

### Interactive Floor Map & Live Control
- **Live Persistent MQTTS Session** while the app is open for instant command execution, real-time robot position + heading, live cleaning path (`cur_path`), area/duration, and base station countdowns.
- **Interactive LiDAR Floor Map** (decoded directly from encrypted 3irobotix Protobuf `RobotMap` with pinch-to-zoom & pan):
  - Tap rooms directly on the floorplan to select them in sequence
  - **Zone / Area Clean** (drag rectangle directly on the map)
  - **Spot / Point Clean** (tap any point on the map)
  - **Normal / Customize** mode toggle + **Base Station (`S`)** quick control sheet
- **Adjust Cleaning Sheet (Normal & Customize)**:
  - *Normal*: Vacuum / Vacuum & Mop / Mop, ×1 / ×2 passes, 4 Suction levels, 3 Water levels, Mop back-to-wash interval (`6 / 8 / 10 / 12 m²`)
  - *Customize*: Per-room settings editor (mode, suction, water, ×1/×2 passes, carpet avoidance) + drag/arrow **Room Cleaning Sequence Reordering**
- **One-Tap Routines / Presets**: Built-in & custom user-saved 1-tap routines (e.g., Quick Vac, Deep Vac+Mop, Quiet Night, custom room routines)

### Complete Settings & Tools Suite (Full Official App Parity + Power Tools)
- **Cleaning Management**: Cleaning Records & Lifetime Analytics, On-Robot Recurring Schedules + Quick Delay Timer (`+15m / +30m / +1h / +2h / HH:MM`), Do Not Disturb (DND), Carpet Cleaning Mode (Boost, Avoidance, Map Display)
- **Map Management**: Multi-floor Map List (switch / rename / delete / create / reset), Edit Areas (Rename, Merge 2 rooms, Split room along drawn cut-line), Interactive Virtual Wall / No-Go / No-Mop Zone Editor
- **Base Station Management**: Instant Empty Dustbin, Wash Mop Pads, Air-Dry Mops, Stop Base Action, Fresh/Dirty Water Tank status, Auto-Empty frequency & Air-Dry duration
- **Device Tools**: Voice & Broadcast Volume slider (0–10 + Mute + Cloud Voice Packs), Consumables Statistics & Wear Reset (Main Brush, Side Brush, HEPA Filter, Mop Pad), Locate Chime, Device Leveling Calibration, **Hold-to-Drive Remote Control D-Pad**
- **General & Power Tools**: Robot Rename, Firmware OTA Check & Auto-Update, Privacy & AI Obstacle Recognition, Child Lock, Breakpoint Resume, Y-Mop Route, Timezone Sync, Multi-Robot Device Switcher, **Live MQTT Protocol Inspector**, GitHub OTA Self-Updater, and Factory Reset

### Home-Screen Widget & Quick Settings Tile
- **3 Adaptive Glance Widget Sizes**:
  - **4×1 Compact Bar**: Status, Battery gauge, Refresh, Adaptive Clean/Pause & Dock
  - **4×2 Dashboard**: Hardware pod with live Area/Duration, active config/timer/fault badge, Battery LED gauge, Clean/Pause & Dock
  - **4×3 / 4×4 Command Center**: Adds Mode Cycle, Empty Dust, Wash Mop, Locate buttons, **One-Tap Room Cleaning Chips**, and Consumable/Fault alerts
- **Android Quick Settings Tile**: Start/Pause ETA Aquilo PRO straight from your notification shade.

## Build & Test

```bash
./gradlew testDebugUnitTest assembleDebug
```