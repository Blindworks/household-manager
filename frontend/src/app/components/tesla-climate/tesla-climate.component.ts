import { Component, DestroyRef, HostBinding, Input, OnInit, inject } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, interval, startWith, switchMap } from 'rxjs';
import { TeslaService } from '../../services/tesla.service';
import { TeslaPanelHeaderComponent } from '../tesla-panel-header/tesla-panel-header.component';
import { teslaUpdatedLabel } from '../../shared/tesla-view.util';
import {
  TeslaClimateCommand,
  TeslaCommand,
  TeslaClimateState,
  TeslaCopTemperature,
  TeslaKeeperMode,
  TeslaOverheatProtection,
  TeslaStatus
} from '../../models/tesla.model';
import {
  COP_TEMPERATURE_OPTIONS,
  KEEPER_OPTIONS,
  OVERHEAT_OPTIONS,
  TeslaClimateSeat,
  TeslaClimateSpot,
  climateTopSpot,
  frontSeatHeaters,
  hasClimateControls,
  nextSeatLevel,
  rearSeatHeaters,
  seatCoolers,
  seatLevelLabel,
  stepTemperature,
  temperatureLabel
} from '../../shared/tesla-climate.util';
import { TESLA_MODEL3_TOP_IMAGE, teslaHasTopView } from '../../shared/tesla-openings.util';

/**
 * Climate control of the Tesla view: target temperature, seat and steering wheel heaters,
 * climate keeper (keep / dog / camp), cabin overheat protection and bioweapon mode.
 * Every change is one signed command (billed by Tesla), so ± taps are collected for
 * {@link TEMPERATURE_DEBOUNCE_MS} and sent once. Reads the state every 60 s from our own
 * backend (no Tesla request); a failed read keeps the last state.
 *
 * Own styles, colours only via lumina tokens (lives inside the .lumina root).
 */
@Component({
  selector: 'app-tesla-climate',
  standalone: true,
  imports: [NgTemplateOutlet, TeslaPanelHeaderComponent],
  templateUrl: './tesla-climate.component.html',
  styleUrls: ['./tesla-climate.component.scss']
})
export class TeslaClimateComponent implements OnInit {
  static readonly REFRESH_MS = 60_000;
  /** Inside the combined vehicle card: no own frame and header, the parent card shows them. */
  @Input() @HostBinding('class.tesla-embedded') embedded = false;
  static readonly TEMPERATURE_DEBOUNCE_MS = 1500;

  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);

  readonly keeperOptions = KEEPER_OPTIONS;
  readonly overheatOptions = OVERHEAT_OPTIONS;
  readonly copOptions = COP_TEMPERATURE_OPTIONS;
  readonly seatLevelLabel = seatLevelLabel;
  readonly temperatureLabel = temperatureLabel;
  readonly topImage = TESLA_MODEL3_TOP_IMAGE;
  readonly levelSteps = [1, 2, 3];

  status: TeslaStatus | null = null;
  /** Key of the control whose command is running; all controls are locked meanwhile. */
  busy: string | null = null;
  error: string | null = null;
  /** Temperature chosen with ± but not sent yet. */
  pendingTemp: number | null = null;
  /** Leaving dog mode waits for a confirmation (the dog may still be in the car). */
  confirmKeeper: TeslaKeeperMode | null = null;
  /** The bundled top view failed to load: fall back to the button grid. */
  topImageFailed = false;
  private tempTimer: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    this.destroyRef.onDestroy(() => this.clearTempTimer());
  }

  /** Last update of the car's state, shown in the card header. */
  get updatedLabel(): string | null {
    return teslaUpdatedLabel(this.status?.vehicle?.measuredAt, new Date());
  }

  get climate(): TeslaClimateState | undefined {
    const climate = this.status?.configured ? this.status.vehicle?.climate : undefined;
    return hasClimateControls(climate) ? climate : undefined;
  }

  get insideTemp(): number | undefined {
    return this.status?.vehicle?.insideTemp;
  }

  get outsideTemp(): number | undefined {
    return this.status?.vehicle?.outsideTemp;
  }

  /** Model 3 gets the top view with a heat icon on each seat and the wheel (like the Tesla app). */
  get showTopView(): boolean {
    return !this.topImageFailed && teslaHasTopView(this.status?.vehicle?.carType);
  }

  /** Heated seats placed on the top view (front and rear). */
  get seatSpots(): { seat: TeslaClimateSeat; spot: TeslaClimateSpot }[] {
    return [...this.frontSeats, ...this.rearSeats]
      .map(seat => ({ seat, spot: climateTopSpot(seat.seat) }))
      .filter((entry): entry is { seat: TeslaClimateSeat; spot: TeslaClimateSpot } => !!entry.spot);
  }

  get wheelSpot(): TeslaClimateSpot | undefined {
    return this.climate?.steeringWheelHeater !== undefined ? climateTopSpot('WHEEL') : undefined;
  }

  onTopImageError(): void {
    this.topImageFailed = true;
  }

  /** Whether the HVAC runs, unknown before a read. */
  get climateOn(): boolean | undefined {
    return this.status?.vehicle?.climateOn;
  }

  /** Defrost state of the car (max heat on windscreen and windows), unknown before a read. */
  get defrostOn(): boolean | undefined {
    return this.status?.vehicle?.defrostOn;
  }

  get shownTemp(): number | undefined {
    return this.pendingTemp ?? this.climate?.driverTemp;
  }

  get frontSeats(): TeslaClimateSeat[] {
    return this.climate ? frontSeatHeaters(this.climate) : [];
  }

  get rearSeats(): TeslaClimateSeat[] {
    return this.climate ? rearSeatHeaters(this.climate) : [];
  }

  get coolers(): TeslaClimateSeat[] {
    return this.climate ? seatCoolers(this.climate) : [];
  }

  ngOnInit(): void {
    interval(TeslaClimateComponent.REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.service.getStatus().pipe(catchError(() => EMPTY))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(status => (this.status = status));
  }

  stepTemp(direction: 1 | -1): void {
    const current = this.shownTemp;
    if (current === undefined || this.busy) {
      return;
    }
    this.pendingTemp = stepTemperature(current, direction, this.climate);
    this.clearTempTimer();
    this.tempTimer = setTimeout(() => this.sendTemp(), TeslaClimateComponent.TEMPERATURE_DEBOUNCE_MS);
  }

  tapSeatHeater(seat: TeslaClimateSeat): void {
    this.send(`heater-${seat.seat}`, { action: 'SEAT_HEATER', seat: seat.seat, level: nextSeatLevel(seat.level) });
  }

  tapSeatCooler(seat: TeslaClimateSeat): void {
    this.send(`cooler-${seat.seat}`, { action: 'SEAT_COOLER', seat: seat.seat, level: nextSeatLevel(seat.level) });
  }

  toggleSteeringWheel(): void {
    this.send('wheel', { action: 'STEERING_WHEEL_HEATER', on: !this.climate?.steeringWheelHeater });
  }

  /** Same command as the climate button of the vehicle card (Tessie and Fleet). */
  toggleClimate(): void {
    this.sendVehicleCommand('climate', this.climateOn ? 'STOP_CLIMATE' : 'START_CLIMATE');
  }

  /** Same command as the defrost button of the vehicle card (Tessie and Fleet). */
  toggleDefrost(): void {
    this.sendVehicleCommand('defrost', this.defrostOn ? 'STOP_DEFROST' : 'START_DEFROST');
  }

  private sendVehicleCommand(control: string, command: TeslaCommand): void {
    if (this.busy) {
      return;
    }
    this.error = null;
    this.busy = control;
    this.service.sendCommand(command).subscribe({
      next: status => {
        this.busy = null;
        this.status = status;
      },
      error: (error: Error) => this.fail(error)
    });
  }

  toggleBioweapon(): void {
    this.send('bioweapon', { action: 'BIOWEAPON_MODE', on: !this.climate?.bioweaponMode });
  }

  selectKeeper(mode: TeslaKeeperMode): void {
    const current = this.climate?.climateKeeperMode;
    if (mode === current || this.busy) {
      return;
    }
    if (current === 'DOG') {
      this.confirmKeeper = mode;
      return;
    }
    this.send('keeper', { action: 'CLIMATE_KEEPER', mode });
  }

  cancelKeeper(): void {
    this.confirmKeeper = null;
  }

  /** Re-reads the state first: if dog mode is already off, nothing is sent. */
  confirmLeaveDog(): void {
    const mode = this.confirmKeeper;
    this.confirmKeeper = null;
    if (!mode || this.busy) {
      return;
    }
    this.busy = 'keeper';
    this.service.getStatus().subscribe({
      next: status => {
        this.status = status;
        this.busy = null;
        if (this.climate?.climateKeeperMode === 'DOG') {
          this.send('keeper', { action: 'CLIMATE_KEEPER', mode });
        }
      },
      error: (error: Error) => this.fail(error)
    });
  }

  selectOverheat(mode: TeslaOverheatProtection): void {
    if (mode !== this.climate?.cabinOverheatProtection) {
      this.send('overheat', { action: 'CABIN_OVERHEAT_PROTECTION', mode });
    }
  }

  selectCopTemperature(mode: TeslaCopTemperature): void {
    if (mode !== this.climate?.copTemperature) {
      this.send('cop', { action: 'COP_TEMPERATURE', mode });
    }
  }

  private sendTemp(): void {
    this.tempTimer = null;
    const target = this.pendingTemp;
    if (target === null || target === this.climate?.driverTemp) {
      this.pendingTemp = null;
      return;
    }
    this.send('temp', { action: 'SET_TEMPERATURE', driverTemp: target, passengerTemp: target });
  }

  private send(key: string, command: TeslaClimateCommand): void {
    if (this.busy) {
      return;
    }
    this.error = null;
    this.busy = key;
    this.service.sendClimate(command).subscribe({
      next: status => {
        this.busy = null;
        this.pendingTemp = null;
        this.status = status;
      },
      error: (error: Error) => this.fail(error)
    });
  }

  private fail(error: Error): void {
    this.busy = null;
    this.pendingTemp = null;
    this.error = error.message;
  }

  private clearTempTimer(): void {
    if (this.tempTimer) {
      clearTimeout(this.tempTimer);
      this.tempTimer = null;
    }
  }
}
