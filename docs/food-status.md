# UI-4 Food status rules

The tracker shows a text and colour status on each assigned food item. The single live ESP32 is associated with Device 1 for this feature. Items on other trackers display **Reading unavailable**.

| Label | Rule |
| --- | --- |
| Reading unavailable | The item is outside Device 1, the request failed, either required sensor value is missing or invalid, or the last successful reading is at least two minutes old. |
| Check Food | With valid current readings, the recorded expiry date is today or earlier, the temperature exceeds 4 °C, or TVOC exceeds 1000 ppb. |
| Normal | Current required readings are valid and none of the check conditions applies. A missing expiry date leaves the sensor checks in effect. |

The status re-evaluates when readings arrive or go stale. Temperature and TVOC use the existing prototype alert thresholds as immediate UI checks. The notification delay still applies to notifications. Storage estimates remain separate from recorded expiry dates. These labels describe prototype checks and cannot determine whether food is safe to eat.

The unit tests cover rule boundaries, expiry, invalid values, freshness and device isolation. The Android test covers visible transitions through normal, abnormal, missing, disconnected and recovered readings, and verifies that Device 2 food stays unavailable.
