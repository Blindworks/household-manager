import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import { TeslaSoftwareService } from '../../services/tesla-software.service';
import { TeslaSoftwareHistory } from '../../models/tesla-software.model';
import { softwareSinceLabel, softwareUpdateLabel, versionPeriodLabel } from '../../shared/tesla-software.util';

/**
 * Software version history of the Tesla, own history only (never a Tesla request): installed version,
 * a pending update and every recorded version change. Reloads every 15 minutes; a failed reload
 * keeps the last state.
 */
@Component({
  selector: 'app-tesla-software',
  standalone: true,
  templateUrl: './tesla-software.component.html',
  styleUrls: ['./tesla-software.component.scss']
})
export class TeslaSoftwareComponent implements OnInit {
  static readonly REFRESH_MS = 15 * 60_000;

  private readonly service = inject(TeslaSoftwareService);
  private readonly destroyRef = inject(DestroyRef);
  private request: Subscription | null = null;

  data: TeslaSoftwareHistory | null = null;
  error: string | null = null;
  loading = false;

  readonly sinceLabel = softwareSinceLabel;
  readonly updateLabel = softwareUpdateLabel;
  readonly periodLabel = versionPeriodLabel;

  ngOnInit(): void {
    this.load();
    const timer = setInterval(() => this.load(), TeslaSoftwareComponent.REFRESH_MS);
    this.destroyRef.onDestroy(() => {
      clearInterval(timer);
      this.request?.unsubscribe();
    });
  }

  private load(): void {
    this.request?.unsubscribe();
    this.loading = this.data === null;
    this.request = this.service.getSoftware().subscribe({
      next: data => {
        this.loading = false;
        this.error = null;
        this.data = data;
      },
      error: (error: Error) => {
        this.loading = false;
        if (!this.data) {
          this.error = error.message;
        }
      }
    });
  }
}
