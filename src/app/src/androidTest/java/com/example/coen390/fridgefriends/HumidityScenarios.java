package com.example.coen390.fridgefriends;

import com.example.coen390.fridgefriends.alert.AlertChecker;
import com.example.coen390.fridgefriends.alert.AlertChecker.Result;
import com.example.coen390.fridgefriends.alert.Sensor;

/** Synthetic samples at five-second intervals, starting at zero in each scenario. */
public final class HumidityScenarios {
    static final int INTERVAL_SECONDS = 5;

    private HumidityScenarios() {}

    enum Scenario {
        STEADY,
        GRADUAL,
        SHORT_SPIKE,
        SUSTAINED,
        MISSING;

        double humidityAt(int seconds) {
            switch (this) {
                case GRADUAL:
                    return Math.min(85, 65 + seconds / 5);
                case SHORT_SPIKE:
                    return seconds >= 30 && seconds < 45 ? 90 : 65;
                case SUSTAINED:
                    if (seconds < 30) return 65;
                    if (seconds < 155) return 90;
                    return seconds < 165 ? 83 : 80;
                case MISSING:
                    if (seconds < 30) return 65;
                    if (seconds == 140) return Double.NaN;
                    return 90;
                default:
                    return 65;
            }
        }

        int endSeconds() {
            return this == MISSING ? 270 : 180;
        }

        Result expectedAt(int seconds) {
            switch (this) {
                case SHORT_SPIKE:
                    return seconds >= 30 && seconds < 45 ? Result.WAITING : Result.NORMAL;
                case SUSTAINED:
                    if (seconds < 30 || seconds > 165) return Result.NORMAL;
                    if (seconds < 150) return Result.WAITING;
                    if (seconds == 150) return Result.ALERT_STARTED;
                    return seconds == 165 ? Result.ALERT_CLEARED : Result.ALERT_ACTIVE;
                case MISSING:
                    if (seconds < 30) return Result.NORMAL;
                    if (seconds == 140) return Result.IGNORED;
                    if (seconds < 265) return Result.WAITING;
                    return seconds == 265 ? Result.ALERT_STARTED : Result.ALERT_ACTIVE;
                default:
                    return Result.NORMAL;
            }
        }
    }

    public static void main(String[] args) {
        System.out.println("Synthetic scenario | elapsed seconds | humidity (% RH) | alert result");
        for (Scenario scenario : Scenario.values()) {
            AlertChecker checker = new AlertChecker();
            Result previous = null;
            for (int seconds = 0; seconds <= scenario.endSeconds(); seconds += INTERVAL_SECONDS) {
                double humidity = scenario.humidityAt(seconds);
                long time = seconds * 1000L;
                Result result = checker.check("Device 1", Sensor.HUMIDITY, humidity, time, time);
                if (result != scenario.expectedAt(seconds)) {
                    throw new AssertionError(scenario + " at " + seconds + "s: expected "
                            + scenario.expectedAt(seconds) + ", got " + result);
                }
                if (result != previous) {
                    System.out.printf("%s | %d | %s | %s%n", scenario, seconds, humidity, result);
                }
                previous = result;
            }
        }
    }
}
