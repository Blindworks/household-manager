package com.household.manager.mcp;

import com.household.manager.nuki.dto.NukiLockResponse;

/** The one spoken description of the front door state. */
final class FrontDoorTexts {

    private FrontDoorTexts() {
    }

    /**
     * Door leaf first, then the lock, so "is the door shut?" and "is it locked?" are never mixed
     * up (Grok once answered "yes, unlocked" to "is the door closed?").
     */
    static String describe(NukiLockResponse lock, Boolean doorOpen) {
        StringBuilder text = new StringBuilder("Haustür: ");
        if (doorOpen != null) {
            text.append(doorOpen ? "Tür offen" : "Tür geschlossen").append(", ");
        }
        text.append("Schloss ").append(lockText(lock.state()));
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
            case "unlocked" -> "entriegelt (nicht abgeschlossen)";
            case "unlatched" -> "geöffnet";
            case "locking" -> "wird verriegelt";
            case "unlocking" -> "wird entriegelt";
            case "unlatching" -> "wird geöffnet";
            case "jammed" -> "blockiert";
            case "uncalibrated" -> "nicht kalibriert";
            default -> "Zustand " + state;
        };
    }
}
