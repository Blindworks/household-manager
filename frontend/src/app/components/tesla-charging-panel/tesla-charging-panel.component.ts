import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { TeslaService } from '../../services/tesla.service';
import { TeslaCommand, TeslaStatus, TeslaVehicle } from '../../models/tesla.model';
import {
  TESLA_PENDING_HOLD_MS,
  TeslaPendingValue,
  TeslaRange,
  canStartCharging,
  canStopCharging,
  chargeAddedLine,
  chargeLimitRange,
  chargingAmpsRange,
  chargingPowerLine,
  minutesToTime,
  scheduledChargingLabel,
  scheduledChargingMinutes,
  shownValue,
  timeToMinutes
} from '../../shared/tesla-charging.util';

/**
 * Charging controls of the Tesla view: start/stop, charge limit, charging amps and scheduled
 * charging, plus voltage/current/phases while charging. Takes the status the Tesla card loads
 * (shared through {@link TeslaService.statusUpdates$}) and never polls on its own, so it adds
 * no Fleet API cost. Sliders send on release; the sent value stays visible until the car
 * reports it (at most a minute), because the car reports changes with a delay.
 *
 * Own styles, colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-charging-panel',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-charging-panel.component.html',
  styleUrls: ['./tesla-charging-panel.component.scss']
})
export class TeslaChargingPanelComponent implements OnInit {
  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);

  status: TeslaStatus | null = null;
  busyCommand: TeslaCommand | null = null;
  commandError: string | null = null;
  pendingLimit: TeslaPendingValue | null = null;
  pendingAmps: TeslaPendingValue | null = null;
  /** Value of the time field; filled from the car until the user edits it. */
  scheduleTime = '';
  private scheduleTimeEdited = false;

  get vehicle(): TeslaVehicle | undefined {
    return this.status?.configured ? this.status.vehicle : undefined;
  }

  get limitRange(): TeslaRange {
    return this.vehicle ? chargeLimitRange(this.vehicle) : { min: 50, max: 100 };
  }

  get ampsRange(): TeslaRange {
    return this.vehicle ? chargingAmpsRange(this.vehicle) : { min: 1, max: 16 };
  }

  get limit(): number | undefined {
    return shownValue(this.vehicle?.chargeLimit, this.pendingLimit, Date.now());
  }

  get amps(): number | undefined {
    return shownValue(this.vehicle?.charge?.chargeCurrentRequest, this.pendingAmps, Date.now());
  }

  get canStart(): boolean {
    return !!this.vehicle && canStartCharging(this.vehicle);
  }

  get canStop(): boolean {
    return !!this.vehicle && canStopCharging(this.vehicle);
  }

  get notPluggedIn(): boolean {
    return this.vehicle?.pluggedIn === false;
  }

  get powerLine(): string {
    return this.vehicle ? chargingPowerLine(this.vehicle) : '';
  }

  get addedLine(): string {
    return this.vehicle ? chargeAddedLine(this.vehicle) : '';
  }

  get scheduleLabel(): string {
    return this.vehicle ? scheduledChargingLabel(this.vehicle) : '';
  }

  get scheduleActive(): boolean {
    return !!this.vehicle && scheduledChargingMinutes(this.vehicle) !== null;
  }

  ngOnInit(): void {
    this.service.statusUpdates$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(status => this.adopt(status));
  }

  startCharging(): void {
    if (this.canStart) {
      this.send('START_CHARGING');
    }
  }

  stopCharging(): void {
    if (this.canStop) {
      this.send('STOP_CHARGING');
    }
  }

  onLimitChange(event: Event): void {
    const value = Number((event.target as HTMLInputElement).value);
    if (!Number.isFinite(value) || value === this.limit) {
      return;
    }
    this.pendingLimit = { value, until: Date.now() + TESLA_PENDING_HOLD_MS };
    this.send('SET_CHARGE_LIMIT', value);
  }

  onAmpsChange(event: Event): void {
    const value = Number((event.target as HTMLInputElement).value);
    if (!Number.isFinite(value) || value === this.amps) {
      return;
    }
    this.pendingAmps = { value, until: Date.now() + TESLA_PENDING_HOLD_MS };
    this.send('SET_CHARGING_AMPS', value);
  }

  onScheduleTimeInput(value: string): void {
    this.scheduleTime = value;
    this.scheduleTimeEdited = true;
  }

  saveSchedule(): void {
    const minutes = timeToMinutes(this.scheduleTime);
    if (minutes === null) {
      this.commandError = 'Bitte eine Uhrzeit wählen.';
      return;
    }
    this.send('SET_SCHEDULED_CHARGING', minutes);
  }

  cancelSchedule(): void {
    this.send('CANCEL_SCHEDULED_CHARGING');
  }

  private send(command: TeslaCommand, value?: number): void {
    if (this.busyCommand || !this.vehicle) {
      return;
    }
    this.commandError = null;
    this.busyCommand = command;
    this.service.sendCommand(command, value).subscribe({
      next: status => {
        this.busyCommand = null;
        if (command === 'SET_SCHEDULED_CHARGING' || command === 'CANCEL_SCHEDULED_CHARGING') {
          this.scheduleTimeEdited = false;
        }
        this.adopt(status);
      },
      error: (error: Error) => {
        this.busyCommand = null;
        // A rejected value must not stay on screen as if the car had taken it
        if (command === 'SET_CHARGE_LIMIT') {
          this.pendingLimit = null;
        }
        if (command === 'SET_CHARGING_AMPS') {
          this.pendingAmps = null;
        }
        this.commandError = error.message;
      }
    });
  }

  private adopt(status: TeslaStatus): void {
    this.status = status;
    const vehicle = this.vehicle;
    if (!vehicle) {
      return;
    }
    if (this.pendingLimit && vehicle.chargeLimit === this.pendingLimit.value) {
      this.pendingLimit = null;
    }
    if (this.pendingAmps && vehicle.charge?.chargeCurrentRequest === this.pendingAmps.value) {
      this.pendingAmps = null;
    }
    const minutes = vehicle.charge?.scheduledChargingMinutes;
    if (!this.scheduleTimeEdited && minutes !== undefined) {
      this.scheduleTime = minutesToTime(minutes);
    }
  }
}
