package com.household.manager.mcp;

import com.household.manager.nuki.dto.NukiLockResponse;

/** The one spoken description of the front door state. */
final class FrontDoorTexts {

    private FrontDoorTexts() {
    }

    static String describe(NukiLockResponse lock) {
        StringBuilder text = new StringBuilder("Haustür: ").append(lockText(lock.state()));
        String door = doorText(lock.doorState());
        if (door != null) {
            text.append(", Tür ").append(door);
        }
        if (lock.batteryCritical()) {
            text.append(". Der Schlossakku ist fast leer");
        } else if (lock.batteryCharge() != null) {
            text.append(". Akku ").append(lock.batteryCharge()).append(" %");
        }
        return text.append('.').toString();
    }

    private static String lockText(String state) {
        if (state == null || "unknown".equals(state)) {
            return "Zustand unbekannt";
        }
        return switch (state) {
            case "locked" -> "verriegelt";
            case "unlocked" -> "entriegelt";
            case "unlatched" -> "geöffnet";
            case "locking" -> "wird verriegelt";
            case "unlocking" -> "wird entriegelt";
            case "unlatching" -> "wird geöffnet";
            case "jammed" -> "blockiert";
            case "uncalibrated" -> "nicht kalibriert";
            default -> "Zustand " + state;
        };
    }

    private static String doorText(String doorState) {
        if (doorState == null) {
            return null;
        }
        return switch (doorState) {
            case "on" -> "offen";
            case "off" -> "geschlossen";
            default -> null;
        };
    }
}
