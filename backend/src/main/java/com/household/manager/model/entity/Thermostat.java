package com.household.manager.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Ein Heizkoerperthermostat (Tapo KE100) als Kindgeraet eines Tapo-Hubs (H100).
 */
@Entity
@Table(name = "thermostat")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Thermostat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Stabile Hardware-Id des Kindgeraets; Schluessel gegenueber dem Hub. */
    @Column(name = "child_device_id", nullable = false, unique = true, length = 100)
    private String childDeviceId;

    @Column(name = "hub_device_id", nullable = false, length = 100)
    private String hubDeviceId;

    /** Kommunikationsadresse des Hubs, von Hand gepflegt. */
    @Column(name = "hub_ip", length = 45)
    private String hubIp;

    /** Anzeigename (Raum). Aenderungen beruehren die Entity-Ids nicht, die haengen an der DB-Id. */
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /**
     * Optional zugeordneter Raumfuehler, als sensorId der Temperatur-API ("dirigera:3", "ble:5", ...).
     * Der Fuehler des Thermostats sitzt am Heizkoerper und misst dort zu warm - der Raumwert steht
     * deshalb daneben. {@code null} = kein Fuehler im Raum.
     */
    @Column(name = "room_sensor_id", length = 80)
    private String roomSensorId;

    /**
     * Gewuenschte Raumtemperatur fuer die Raumregelung ({@code ThermostatRoomRegulator}). Nur zusammen
     * mit {@link #roomSensorId} wirksam; {@code null} = keine Raumregelung, das Thermostat regelt auf
     * seinen eigenen Fuehler am Heizkoerper.
     */
    @Column(name = "room_target")
    private Double roomTarget;

    /**
     * Optional group (e.g. "Wohnzimmer"). Thermostats with the same group name share one tile in
     * the heating view and get the same target. {@code null} = no group.
     */
    @Column(name = "group_name", length = 60)
    private String groupName;

    @Builder.Default
    @Column(name = "active", nullable = false)
    private boolean active = true;
}
