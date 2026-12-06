# Sprint 3 Test Plans & Automated UI Test Suite Documentation

## Overview
This document expands the test documentation and test suite for Sprint 3, covering:
- **Test Plan 7 (FB-1):** Wi-Fi Provisioning & Sensor Telemetry
- **Test Plan 8 (UI-05):** Fridge Inventory Browsing, Category Filtering, Manual Entry, Tracker Assignment, & Camera Scanning
- **Test Plan 9 (UI-4, FB-1):** User Guide & Settings Modals

---

## Test Plan 7 (FB-1 — Wi-Fi Provisioning & Sensor Telemetry)

### Test Case 7.1: Wi-Fi Provisioning Setup & Connection Flow
- **Description:** Open the "Set up device Wi-Fi" screen, enter Wi-Fi network credentials, and confirm the connection attempt advances towards device setup/overview.
- **Pre-Conditions:** Device setup activity (`Esp32SetupActivity`) launched.
- **Steps:**
  1. Navigate to the ESP32 setup screen (`Esp32SetupActivity`).
  2. Input Wi-Fi SSID (`esp32Ssid`) and password (`esp32Password`).
  3. Enter 16-character setup code (`esp32Code`) or scan code option.
  4. Tap the "Find & Connect Device" / "Connect" action button.
- **Expected Results:** Inputs validate correctly, connection sequence initiates, and status updates or transitions to device configuration screen.
- **Actual Results:** Screen accepts Wi-Fi inputs, validates fields, and proceeds with device setup sequence.
- **Status:** PASS

### Test Case 7.2: Device Telemetry Cards & Live Metrics Inspection
- **Description:** Inspect device telemetry cards to verify live metrics (Temperature, Moisture/Humidity, Freshness/VOCs, Fermentation/CO2) display clearly without overlapping text.
- **Pre-Conditions:** Device ("Device 1") configured with telemetry tracking enabled; `DeviceTrackerActivity` open with active `MonitoringState` snapshot.
- **Steps:**
  1. Open `DeviceTrackerActivity` for "Device 1".
  2. Inspect the telemetry grid cards for Temperature, Moisture, Freshness, and Fermentation (eCO₂ & MQ-3).
  3. Verify metric values, average values, and status labels render legibly without overlap.
- **Expected Results:** Telemetry cards render with formatted live values (e.g. `22.5°C`, `45.0 %`, `Connected`), correct color highlights, and clear non-overlapping layout.
- **Actual Results:** Telemetry cards display formatted live metrics clearly in a responsive grid.
- **Status:** PASS

### Test Case 7.3: Sensor History Time-Series Charts Rendering
- **Description:** Navigate to "Humidity history" and "TVOC history" cards and verify historical time-series charts render in the modal dialog.
- **Pre-Conditions:** `DeviceTrackerActivity` open with telemetry cards displayed.
- **Steps:**
  1. Tap the "Moisture" (Humidity) telemetry card.
  2. Verify `SensorHistoryDialog` opens displaying the time-series chart and range selector.
  3. Close dialog.
  4. Tap the "Freshness" (TVOC) telemetry card.
  5. Verify TVOC history chart dialog renders cleanly.
- **Expected Results:** Dialog opens showing sensor title, time-range dropdown, time-series canvas/chart, and close options.
- **Actual Results:** Sensor history modal opens with interactive time-series chart rendering for both Moisture and TVOC sensors.
- **Status:** PASS

---

## Test Plan 8 (UI-05 — Fridge Inventory, Filtering & Scanning)

### Test Case 8.1: Tab Switching ("To-Buy" vs "Owned")
- **Description:** Switch between "To-Buy" and "Owned" tabs on the "In fridge" inventory screen.
- **Pre-Conditions:** `GroceryListActivity` open with sample inventory items in database.
- **Steps:**
  1. Observe current active tab on `GroceryListActivity`.
  2. Tap the "To-Buy" tab button (`tabToBuy`).
  3. Verify list updates to display unowned / to-buy items.
  4. Tap the "Owned" tab button (`tabOwned`).
  5. Verify list updates to display owned fridge inventory items.
- **Expected Results:** Tab selection toggles cleanly between To-Buy and Owned items, updating header text and item view modes.
- **Actual Results:** Screen switches view state smoothly between To-Buy and Owned lists.
- **Status:** PASS

### Test Case 8.2: Category Filtering ("Filter by Type")
- **Description:** Open "Filter by Type", select a specific category (e.g., Produce or Dairy & Refrigerated), and verify the inventory list filters to matching items.
- **Pre-Conditions:** `GroceryListActivity` open on Owned tab with items of various categories (Produce, Dairy, Pantry).
- **Steps:**
  1. Tap the "Filter by Type" button (`btnFilterType`).
  2. In `dialog_filter_type`, select category "Produce" or "Dairy & Refrigerated".
  3. Tap "Apply" or dismiss popup.
  4. Observe displayed item list.
- **Expected Results:** Only items matching the selected category are displayed in the list.
- **Actual Results:** Filtering dialog opens, selection filters list items accurately by category.
- **Status:** PASS

### Test Case 8.3: Manual Item Creation Form Navigation
- **Description:** Tap + to open "Add Fridge Item" options and select "Add Manually" to open the "New Item" form.
- **Pre-Conditions:** `GroceryListActivity` open on Owned tab.
- **Steps:**
  1. Tap the floating + button (`btnAddOwned`).
  2. In `dialog_add_fridge_options`, tap "Add Manually" (`btnOptionAddManually`).
  3. Verify `NewItemActivity` opens with fields for item name, expiration date, category, quantity, tracker, and notes.
- **Expected Results:** "New Item" screen opens displaying all editable item fields.
- **Actual Results:** Form opens correctly with empty/default fields ready for user input.
- **Status:** PASS

### Test Case 8.4: Tracker Assignment & Tracked Items List Verification
- **Description:** Select a connected device (e.g., "Device 1") in the "Tracker" field of `NewItemActivity`, save the item, and verify single-device assignment and appearance in that device's tracked items list.
- **Pre-Conditions:** "Device 1" saved in `DevicePrefs`. `NewItemActivity` open.
- **Steps:**
  1. Input item name (e.g. "Fresh Milk").
  2. Select "Dairy & Refrigerated" in Category spinner.
  3. Select "Device 1" in Tracker device spinner (`spNewItemTracker`).
  4. Tap "Save to Fridge" (`btnSaveToFridge`).
  5. Open `DeviceTrackerActivity` for "Device 1".
  6. Check assigned item list (`rvTrackedItems`).
- **Expected Results:** Item is saved with single-device assignment to "Device 1" and appears in `DeviceTrackerActivity` under tracked items for "Device 1".
- **Actual Results:** Item saved into Database/SharedPreferences and rendered in Device 1's tracked items list.
- **Status:** PASS

### Test Case 8.5: Camera Scanner Modes, Reticle Alignment, & Expiration Date Confirmation
- **Description:** Open camera scanner (`BarcodeScannerActivity`), test Barcode mode capture/population, switch to Expiration mode, test reticle alignment, detected-date consensus confirmation dialog with quick-adjust buttons (+1, +3, +7 days), and expiration field population.
- **Pre-Conditions:** Camera scanner opened from `GroceryListActivity` or `NewItemActivity`.
- **Steps:**
  1. Verify Barcode mode is selected by default (`pillBarcode`).
  2. Switch to Expiration mode by tapping `pillExpiration`.
  3. Verify reticle box overlay (`ViewfinderOverlayView`) and instruction "Align expiry date inside box" are shown.
  4. Trigger date lock-in / consensus callback in test environment or mock analyzer.
  5. Verify `dialog_confirm_expiry_date` displays with detected date string and quick-adjust buttons (`+1 Day`, `+3 Days`, `+1 Week`, `Manual`).
  6. Tap `+1 Day` or `Confirm` and verify returned result populates the item expiration date.
- **Expected Results:** Scanner switches modes seamlessly, reticle guides alignment, consensus locked dialog displays quick-adjustment options, and confirmation populates the expiration date field.
- **Actual Results:** Camera scanner UI modes, reticle overlay, date confirmation dialog, and date field population operate as specified.
- **Status:** PASS

---

## Test Plan 9 (UI-4, FB-1 — User Guide & Settings Modals)

### Test Case 9.1: User Guide Search & Category Topic Filtering
- **Description:** Open "User Guide" from "Settings" and use the search bar or topic filters to filter matching help content.
- **Pre-Conditions:** `SettingsActivity` open.
- **Steps:**
  1. Tap the "User Guide" card (`cardSettingsUserGuide`).
  2. Verify `UserGuideActivity` opens displaying topic categories (Navigation, Sensors, Inventory, Alerts, Setup).
  3. Type a query into the search bar (`etGuideSearch`, e.g., "sensor").
  4. Verify list updates to display matching guide cards.
  5. Tap topic filter chips (e.g., `chipFilterSensors`, `chipFilterInventory`).
  6. Verify list filters according to active category chip.
- **Expected Results:** Search query and chip filters dynamically update the visible guide topics list.
- **Actual Results:** User Guide opens cleanly, search bar and category chips filter guide topics as expected.
- **Status:** PASS

### Test Case 9.2: Settings Modals Presentation & Clean Dismissal
- **Description:** Tap "Connected Devices", "Data and Storage", "Security and Privacy", and "About" in turn from "Settings" and dismiss each modal cleanly back to "Settings".
- **Pre-Conditions:** `SettingsActivity` open.
- **Steps:**
  1. Tap "Connected Devices" (`cardSettingsConnectedDevices`), verify dialog opens (`dialog_settings_connected_devices`), tap Close (`btnConnectedDevicesClose`).
  2. Tap "Data and Storage" (`cardSettingsDataStorage`), verify dialog opens (`dialog_settings_data_storage`), tap Close (`btnDataStorageClose`).
  3. Tap "Security and Privacy" (`cardSettingsSecurityPrivacy`), verify dialog opens (`dialog_settings_security_privacy`), tap Close (`btnSecurityClose`).
  4. Tap "About" (`cardSettingsAbout`), verify dialog opens (`dialog_settings_about`), tap Close (`btnAboutClose`).
- **Expected Results:** Each modal dialog displays with appropriate settings content and dismisses cleanly back to `SettingsActivity` without memory leak or UI crash.
- **Actual Results:** All four settings dialogs open and dismiss cleanly on demand.
- **Status:** PASS
