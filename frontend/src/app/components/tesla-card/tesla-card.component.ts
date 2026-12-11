import { Component, DestroyRef, Input, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, interval, startWith, switchMap } from 'rxjs';
import { TeslaService } from '../../services/tesla.service';
import { TeslaCommand, TeslaStatus, TeslaVehicle } from '../../models/tesla.model';
import {
  TeslaButton,
  TeslaStatusItem,
  teslaBatteryTone,
  teslaButtons,
  teslaCommandStillApplies,
  teslaConfirmation,
  teslaPaint,
  teslaRangeLabel,
  teslaStaleLabel,
  teslaUpdatedLabel,
  teslaStatusItems
} from '../../shared/tesla-view.util';

/**
 * Tesla-Kachel im Dashboard (Tessie): Fahrzeugbild, Akku, Reichweite, Ladezustand und vier Knöpfe.
 * Das Bild kommt über das Backend (eigene Adresse oder Teslas Konfigurator); lädt es nicht,
 * steht die Zeichnung da.
 * Holt den Stand selbst im 60-s-Takt; ein fehlgeschlagener Abruf behält den letzten Stand.
 * Ohne eingerichteten Tessie-Zugang bleibt die Kachel unsichtbar.
 *
 * Eigene Styles, Farben nur über lumina-Tokens (steht im .lumina-Wurzelelement).
 */
@Component({
  selector: 'app-tesla-card',
  standalone: true,
  templateUrl: './tesla-card.component.html',
  styleUrls: ['./tesla-card.component.scss']
})
export class TeslaCardComponent implements OnInit {
  static readonly REFRESH_MS = 60_000;

  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);

  /** Show a hint instead of nothing when no Tesla is set up (own tablet view). */
  @Input() showSetupHint = false;

  status: TeslaStatus | null = null;
  /** Befehl, der gerade läuft (Tessie wartet, bis das Auto ihn ausgeführt hat). */
  busyCommand: TeslaCommand | null = null;
  /** Command waiting for confirmation (unlock, sentry mode off). */
  confirming: TeslaCommand | null = null;
  commandError: string | null = null;
  /** Wake-up request running (the backend waits until the car is awake, up to ~30 s). */
  waking = false;
  now = new Date();
  /** Bildversion, die nicht geladen werden konnte — dann bleibt es bei der Zeichnung. */
  failedImageVersion: string | null = null;

  get vehicle(): TeslaVehicle | undefined {
    return this.status?.configured ? this.status.vehicle : undefined;
  }

  get visible(): boolean {
    return !!this.status?.configured && (!!this.status.vehicle || !!this.status.error);
  }

  /** Status is known, but there is nothing to show (no token, or no vehicle yet). */
  get setupHintVisible(): boolean {
    return this.showSetupHint && this.status !== null && !this.visible;
  }

  get title(): string {
    return this.vehicle?.displayName || 'Tesla';
  }

  get batteryLevel(): number | undefined {
    return this.vehicle?.batteryLevel;
  }

  get batteryTone(): string {
    return teslaBatteryTone(this.batteryLevel);
  }

  get rangeLabel(): string {
    return teslaRangeLabel(this.vehicle?.rangeKm);
  }

  get statusItems(): TeslaStatusItem[] {
    return this.vehicle ? teslaStatusItems(this.vehicle) : [];
  }

  get buttons(): TeslaButton[] {
    return this.vehicle ? teslaButtons(this.vehicle) : [];
  }

  /** The car sleeps: offer waking it (also before the first state ever arrived). */
  get canWake(): boolean {
    if (!this.status?.configured) {
      return false;
    }
    const state = this.vehicle?.vehicleState;
    return !!this.status.asleep || state === 'asleep' || state === 'offline';
  }

  get confirmation(): { question: string; action: string } | null {
    return this.confirming ? teslaConfirmation(this.confirming) : null;
  }

  /** Time of the last data, always shown ("Stand 08:12"). */
  get updatedLabel(): string | null {
    return teslaUpdatedLabel(this.vehicle?.measuredAt, this.now);
  }

  /** Data older than 15 minutes is highlighted. */
  get isStale(): boolean {
    return teslaStaleLabel(this.vehicle?.measuredAt, this.now) !== null;
  }

  /** Echtes Fahrzeugbild, solange es eines gibt und es sich laden ließ. */
  get imageUrl(): string | null {
    const version = this.status?.imageVersion;
    if (!version || version === this.failedImageVersion) {
      return null;
    }
    return this.service.imageUrl(version);
  }

  onImageError(): void {
    this.failedImageVersion = this.status?.imageVersion ?? null;
  }

  get paint(): string {
    return teslaPaint(this.vehicle?.exteriorColor);
  }

  ngOnInit(): void {
    interval(TeslaCardComponent.REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.service.getStatus().pipe(catchError(() => EMPTY))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(status => this.adopt(status));
    // Answers to commands sent by other parts of the view (e.g. the charging panel)
    this.service.statusUpdates$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(status => this.adopt(status));
  }

  press(button: TeslaButton): void {
    if (this.busyCommand) {
      return;
    }
    this.commandError = null;
    if (button.confirm) {
      this.confirming = button.command;
      return;
    }
    this.send(button.command);
  }

  wake(): void {
    if (this.waking || this.busyCommand) {
      return;
    }
    this.commandError = null;
    this.waking = true;
    this.service.wake().subscribe({
      next: status => {
        this.waking = false;
        this.adopt(status);
      },
      error: (error: Error) => {
        this.waking = false;
        this.commandError = error.message;
      }
    });
  }

  cancelConfirm(): void {
    this.confirming = null;
  }

  /**
   * Sends the confirmed command only after a fresh read: if the car is already unlocked
   * (or sentry mode already off), nothing is sent.
   */
  confirmPending(): void {
    const command = this.confirming;
    if (this.busyCommand || !command) {
      return;
    }
    this.confirming = null;
    this.busyCommand = command;
    this.service.getStatus().subscribe({
      next: status => {
        this.adopt(status);
        if (teslaCommandStillApplies(this.vehicle, command)) {
          this.busyCommand = null;
          this.send(command);
        } else {
          this.busyCommand = null;
        }
      },
      error: (error: Error) => this.fail(error)
    });
  }

  private send(command: TeslaCommand): void {
    if (!teslaCommandStillApplies(this.vehicle, command)) {
      return;
    }
    this.busyCommand = command;
    this.service.sendCommand(command).subscribe({
      next: status => {
        this.busyCommand = null;
        this.adopt(status);
      },
      error: (error: Error) => this.fail(error)
    });
  }

  private fail(error: Error): void {
    this.busyCommand = null;
    this.commandError = error.message;
  }

  private adopt(status: TeslaStatus): void {
    this.status = status;
    this.now = new Date();
  }
}
