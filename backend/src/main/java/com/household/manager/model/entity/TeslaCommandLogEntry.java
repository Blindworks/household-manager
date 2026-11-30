package com.household.manager.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** One command sent to the Tesla (successful or not), written by {@code TeslaCommandLogService}. */
@Entity
@Table(name = "tesla_command_log")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeslaCommandLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "executed_at", nullable = false)
    private LocalDateTime executedAt;

    @Column(name = "vin", length = 17)
    private String vin;

    /** {@code TESSIE} or {@code FLEET}. */
    @Column(name = "source", nullable = false, length = 10)
    private String source;

    /** Technical name, e.g. {@code set_charge_limit}, {@code seat_heater}, {@code navigate}. */
    @Column(name = "command", nullable = false, length = 40)
    private String command;

    /** German display name at the time of sending, e.g. "Ladelimit setzen". */
    @Column(name = "label", nullable = false, length = 80)
    private String label;

    @Column(name = "params", length = 300)
    private String params;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 20)
    private AuditActorType actorType;

    /** Same form as the audit log: user name, {@code FLOW:<id>}, {@code TELEGRAM:<chat>}, {@code system}. */
    @Column(name = "actor", nullable = false, length = 100)
    private String actor;

    @Column(name = "success", nullable = false)
    private boolean success;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "duration_ms")
    private Integer durationMs;
}
