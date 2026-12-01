import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, interval, startWith, switchMap } from 'rxjs';
import { TeslaService } from '../../services/tesla.service';
import { TeslaOpenings, TeslaStatus, TeslaVehicle } from '../../models/tesla.model';
import {
  TeslaOpeningButton,
  TeslaSideMarker,
  teslaIsDriving,
  teslaLockLabel,
  teslaOpeningButtons,
  teslaOpeningStillApplies,
  teslaOpeningsKnown,
  teslaOpeningsSummary,
  teslaSideMarkers
} from '../../shared/tesla-openings.util';

/**
 * Doors, frunk, trunk and windows of the car in the Tesla view: the side photo from Tesla's
 * configurator with markers on the open parts (the configurator has no top view), a summary line
 * and buttons (frunk, trunk, vent/close windows). Without a photo, or when it fails to load, the
 * schematic top view is shown instead.
 * Reads GET /v1/tesla/vehicle every 60 s (the backend's memory, no extra call to Tesla);
 * a failed read keeps the last state. Hidden while no vehicle is known.
 *
 * Opening asks first and re-reads the state before sending; closing is direct.
 * Own styles, colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-openings',
  standalone: true,
  templateUrl: './tesla-openings.component.html',
  styleUrls: ['./tesla-openings.component.scss']
})
export class TeslaOpeningsComponent implements OnInit {
  static readonly REFRESH_MS = 60_000;

  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);

  status: TeslaStatus | null = null;
  busy: TeslaOpeningButton | null = null;
  confirming: TeslaOpeningButton | null = null;
  commandError: string | null = null;
  /** Side image version that failed to load: drawing until the version changes */
  failedSideImageVersion: string | null = null;

  get vehicle(): TeslaVehicle | undefined {
    return this.status?.configured ? this.status.vehicle : undefined;
  }

  get openings(): TeslaOpenings {
    return this.vehicle?.openings ?? {};
  }

  get known(): boolean {
    return teslaOpeningsKnown(this.vehicle?.openings);
  }

  get summary(): string {
    return teslaOpeningsSummary(this.vehicle?.openings);
  }

  get lockLabel(): string | null {
    return this.vehicle ? teslaLockLabel(this.vehicle) : null;
  }

  get driving(): boolean {
    return !!this.vehicle && teslaIsDriving(this.vehicle);
  }

  /** URL of the side photo, or null (no configurator image, or it failed to load). */
  get sideImageSrc(): string | null {
    const version = this.vehicle ? this.status?.sideImageVersion : undefined;
    if (!version || version === this.failedSideImageVersion) {
      return null;
    }
    return this.service.sideImageUrl(version);
  }

  get sideMarkers(): TeslaSideMarker[] {
    return teslaSideMarkers(this.vehicle?.openings);
  }

  onSideImageError(): void {
    this.failedSideImageVersion = this.status?.sideImageVersion ?? null;
  }

  get buttons(): TeslaOpeningButton[] {
    return this.vehicle ? teslaOpeningButtons(this.vehicle) : [];
  }

  ngOnInit(): void {
    interval(TeslaOpeningsComponent.REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.service.getStatus().pipe(catchError(() => EMPTY))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(status => (this.status = status));
  }

  press(button: TeslaOpeningButton): void {
    if (this.busy || this.driving) {
      return;
    }
    this.commandError = null;
    if (button.confirm) {
      this.confirming = button;
      return;
    }
    this.send(button);
  }

  cancelConfirm(): void {
    this.confirming = null;
  }

  /** Re-reads the state first: if the part changed meanwhile, nothing is sent. */
  confirm(): void {
    const button = this.confirming;
    if (!button || this.busy) {
      return;
    }
    this.confirming = null;
    this.busy = button;
    this.service.getStatus().subscribe({
      next: status => {
        this.status = status;
        this.busy = null;
        this.send(button);
      },
      error: (error: Error) => this.fail(error)
    });
  }

  private send(button: TeslaOpeningButton): void {
    if (!teslaOpeningStillApplies(this.vehicle, button)) {
      return;
    }
    this.busy = button;
    this.service.sendCommand(button.command).subscribe({
      next: status => {
        this.busy = null;
        this.status = status;
      },
      error: (error: Error) => this.fail(error)
    });
  }

  private fail(error: Error): void {
    this.busy = null;
    this.commandError = error.message;
  }
}
