import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { TeslaAlertService } from '../../services/tesla-alert.service';
import { TeslaAlertGroup, TeslaAlertRule, TeslaAlertSettings } from '../../models/tesla-alert.model';

interface AlertSection {
  group: TeslaAlertGroup;
  title: string;
  rules: TeslaAlertRule[];
}

const GROUP_TITLES: Record<TeslaAlertGroup, string> = {
  GENERAL: 'Allgemein',
  DRIVING: 'Fahren',
  CHARGING: 'Laden',
  MAINTENANCE: 'Wartung'
};

/**
 * Section "Warnungen" on Admin → Tesla: one switch and parameter per alert, the channels
 * (push, Telegram) and a test message. Everything is saved with one button.
 */
@Component({
  selector: 'app-tesla-alert-settings',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-alert-settings.component.html',
  styleUrl: './tesla-alert-settings.component.scss'
})
export class TeslaAlertSettingsComponent implements OnInit {
  private readonly api = inject(TeslaAlertService);

  readonly busy = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageType = signal<'success' | 'error' | null>(null);

  settings: TeslaAlertSettings | null = null;
  sections: AlertSection[] = [];
  loadFailed = false;

  ngOnInit(): void {
    this.api.get().subscribe({
      next: settings => this.apply(settings),
      error: () => (this.loadFailed = true)
    });
  }

  save(): void {
    if (!this.settings || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.api.save(this.settings).subscribe({
      next: settings => {
        this.apply(settings);
        this.show('Gespeichert.', 'success');
      },
      error: (err: HttpErrorResponse) => this.show(errorText(err, 'Speichern fehlgeschlagen.'), 'error')
    });
  }

  sendTest(): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.api.sendTest().subscribe({
      next: result => this.show(result.delivered ? 'Testnachricht gesendet.'
        : 'Nicht zugestellt: ' + (result.problem ?? 'unbekannt'), result.delivered ? 'success' : 'error'),
      error: (err: HttpErrorResponse) => this.show(errorText(err, 'Test fehlgeschlagen.'), 'error')
    });
  }

  /** "Erledigt heute": today's date and, for km-based items, the last known odometer. */
  markDone(rule: TeslaAlertRule): void {
    rule.lastDoneDate = todayIso();
    if (rule.maintenanceByKm && this.settings?.lastOdometerKm != null) {
      rule.lastDoneKm = Math.round(this.settings.lastOdometerKm);
    }
  }

  private apply(settings: TeslaAlertSettings): void {
    this.settings = settings;
    this.sections = (Object.keys(GROUP_TITLES) as TeslaAlertGroup[])
      .map(group => ({ group, title: GROUP_TITLES[group], rules: settings.rules.filter(r => r.group === group) }))
      .filter(section => section.rules.length > 0);
  }

  private show(text: string, type: 'success' | 'error'): void {
    this.busy.set(false);
    this.message.set(text);
    this.messageType.set(type);
  }
}

function todayIso(): string {
  const now = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

function errorText(err: HttpErrorResponse, fallback: string): string {
  const body = err.error as { message?: string } | null;
  return body?.message ?? fallback;
}
