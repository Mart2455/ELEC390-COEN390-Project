# SIM-2 Humidity simulation

The simulation evaluates how the prototype handles synthetic humidity readings and whether humidity is suitable as an input to freshness indicators. Each scenario starts at 0 seconds and is sampled every 5 seconds. The usual observation period is 180 seconds, extended to 270 seconds for the missing-reading scenario.

| Scenario | Synthetic inputs (% RH) | Expected behaviour | Observed alert logic |
| --- | --- | --- | --- |
| Steady | 65 throughout | Remain normal | Normal |
| Gradual | Rise from 65 by 1 percentage point per sample, then hold at 85 | Remain normal at and below 85 | Normal |
| Short spike | 90 from 30 to 40 s, returning to 65 at 45 s | Start waiting and reset without alerting | Waiting at 30 s, normal at 45 s |
| Sustained | 90 from 30 to 150 s, 83 at 155 and 160 s, then 80 | Alert after 120 seconds above 85. Keep the alert at 83 and clear at 80. | Started at 150 s, remained active at 155 s, cleared at 165 s |
| Missing | 65 until 30 s, then 90 except for a missing reading at 140 s | Ignore the missing sample, restart the wait at 145 s, and alert at 265 s | Ignored at 140 s, waiting at 145 s, started at 265 s |

The simulator asserts the expected result at every sample using the app's production alert classes. The Android instrumentation test replays the same profiles into the app's monitoring state and asserts the moisture value and connection status after each sample. It injects parsed readings and does not exercise Wi-Fi transport or notification delivery.

## Reproduce

From the repository root, use a JDK to run the alert-logic simulation:

```sh
classes=$(mktemp -d)
package=com/example/coen390/fridgefriends
javac -d "$classes" \
  "src/app/src/androidTest/java/$package/HumidityScenarios.java" \
  "src/app/src/main/java/$package/alert/Sensor.java" \
  "src/app/src/main/java/$package/alert/AlertConfig.java" \
  "src/app/src/main/java/$package/alert/AlertChecker.java"
java -cp "$classes" com.example.coen390.fridgefriends.HumidityScenarios
```

With an Android emulator or test device attached, run:

```sh
cd src
bash gradlew :app:connectedDebugAndroidTest \
  '-Pandroid.testInstrumentationRunnerArguments.class=com.example.coen390.fridgefriends.MonitoringUiTest#humidityScenariosUpdateMoistureTracker'
```

## Verification

The JVM simulation passed all 203 samples against the production alert logic. The debug and instrumentation APKs built successfully, and the focused Android instrumentation test passed on the API 37 emulator. It verified the displayed moisture value and reading availability at each sample.

## Freshness feasibility

The app currently treats humidity as a moisture-tracking signal. Its freshness alert configuration uses TVOC and gas resistance. The synthetic results show that the moisture alert can distinguish a short spike from sustained high humidity and handle a missing sample. As a candidate freshness input, sustained high humidity could flag a storage condition worth checking when moisture tracking is enabled.

The 85% RH activation and 80% RH clearing limits are existing prototype values. The simulation establishes behaviour at those boundaries. The relationship to food freshness requires measured trials with different foods, storage temperatures, sensor placements, and door-opening patterns. Compare humidity against independent observations of food quality before choosing any food-specific rule.
