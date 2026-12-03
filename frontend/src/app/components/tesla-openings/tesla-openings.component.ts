import { Component, DestroyRef, HostBinding, Input, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, interval, startWith, switchMap } from 'rxjs';
import { TeslaService } from '../../services/tesla.service';
import { TeslaPanelHeaderComponent } from '../tesla-panel-header/tesla-panel-header.component';
import { teslaUpdatedLabel } from '../../shared/tesla-view.util';
import { TeslaOpenings, TeslaStatus, TeslaVehicle } from '../../models/tesla.model';
import {
  TeslaOpeningButton,
  TESLA_MODEL3_TOP_IMAGE,
  TeslaSideMarker,
  TeslaTopMarker,
  teslaHasTopView,
  teslaIsDriving,
  teslaLockLabel,
  teslaOpeningButtons,
  teslaOpeningStillApplies,
  teslaOpeningsKnown,
  teslaOpeningsSummary,
  teslaSideMarkers,
  teslaTopMarkers
} from '../../shared/tesla-openings.util';

/**
 * Doors, frunk, trunk and windows of the car in the Tesla view: a picture of the car with a marker
 * on every open part, a summary line and buttons (frunk, trunk, vent/close windows).
 * Picture: a Model 3 gets the bundled top view (Tesla render, one marker per door and window);
 * other models get the side photo from Tesla's configurator (it has no top view). If that is
 * missing or fails to load, the schematic drawing is shown instead.
 * Reads GET /v1/tesla/vehicle every 60 s (the backend's memory, no extra call to Tesla);
 * a failed read keeps the last state. Hidden while no vehicle is known.
 *
 * Opening asks first and re-reads the state before sending; closing is direct.
 * Own styles, colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-openings',
  standalone: true,
  imports: [TeslaPanelHeaderComponent],
  templateUrl: './tesla-openings.component.html',
  styleUrls: ['./tesla-openings.component.scss']
})
export class TeslaOpeningsComponent implements OnInit {
  static readonly REFRESH_MS = 60_000;
  /** Inside the combined vehicle card: no own frame and header, the parent card shows them. */
  @Input() @HostBinding('class.tesla-embedded') embedded = false;

  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);

  status: TeslaStatus | null = null;
  busy: TeslaOpeningButton | null = null;
  confirming: TeslaOpeningButton | null = null;
  commandError: string | null = null;
  readonly topImageSrc = TESLA_MODEL3_TOP_IMAGE;
  /** The bundled top view failed to load: side photo or drawing from then on */
  topImageFailed = false;
  /** Side image version that failed to load: drawing until the version changes */
  failedSideImageVersion: string | null = null;

  /** Last update of the car's state, shown in the card header. */
  get updatedLabel(): string | null {
    return teslaUpdatedLabel(this.status?.vehicle?.measuredAt, new Date());
  }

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

  /** Model 3 with a loadable top view. */
  get showTopView(): boolean {
    return !this.topImageFailed && teslaHasTopView(this.vehicle?.carType);
  }

  get topMarkers(): TeslaTopMarker[] {
    return teslaTopMarkers(this.vehicle?.openings);
  }

  onTopImageError(): void {
    this.topImageFailed = true;
  }

  /** URL of the side photo, or null (top view shown, no configurator image, or it failed to load). */
  get sideImageSrc(): string | null {
    if (this.showTopView) {
      return null;
    }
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
