import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { DoorbellSettings, DoorbellStatus } from '../../models/doorbell.model';
import { DoorbellService } from '../../services/doorbell.service';

const STATE_LABELS: Record<string, string> = {
  connected: 'Verbunden, Klingeln wird erkannt',
  connecting: 'Verbindung wird aufgebaut',
  registering: 'Anmeldung bei Blink läuft',
  starting: 'Startet',
  reconnecting: 'Verbindung unterbrochen, neuer Versuch folgt',
  waiting_for_login: 'Nicht bei Blink angemeldet (Admin → Konten)',
  not_configured: 'Nicht eingerichtet: BLINK_FCM_API_KEY fehlt'
};

/** Admin page "Türklingel": dialog on the wall tablet when somebody rings. */
@Component({
  selector: 'app-admin-doorbell',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-doorbell.component.html',
  styleUrl: './admin-doorbell.component.scss'
})
export class AdminDoorbellComponent implements OnInit {
  private readonly api = inject(DoorbellService);

  readonly settings = signal<DoorbellSettings | null>(null);
  readonly status = signal<DoorbellStatus | null>(null);
  readonly statusFailed = signal(false);
  readonly loadError = signal<string | null>(null);
  readonly busy = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageIsError = signal(false);

  ngOnInit(): void {
    this.api.getSettings().subscribe({
      next: settings => this.settings.set({ ...settings }),
      error: () => this.loadError.set('Die Einstellungen konnten nicht geladen werden.')
    });
    this.loadStatus();
  }

  loadStatus(): void {
    this.api.getStatus().subscribe({
      next: status => {
        this.status.set(status);
        this.statusFailed.set(false);
      },
      error: () => this.statusFailed.set(true)
    });
  }

  stateLabel(state: string): string {
    return STATE_LABELS[state] ?? 'Unbekannt';
  }

  save(): void {
    const current = this.settings();
    if (!current || this.busy()) {
      return;
    }
    this.begin();
    this.api.saveSettings(current).subscribe({
      next: saved => {
        this.settings.set({ ...saved });
        this.finish('Gespeichert.');
      },
      error: (error: HttpErrorResponse) => this.finish(error.error?.message ?? 'Speichern fehlgeschlagen.', true)
    });
  }

  test(): void {
    if (this.busy()) {
      return;
    }
    this.begin();
    this.api.testRing().subscribe({
      next: () => this.finish('Der Dialog öffnet sich jetzt am Wandtablet.'),
      error: (error: HttpErrorResponse) => this.finish(error.error?.message ?? 'Test fehlgeschlagen.', true)
    });
  }

  private begin(): void {
    this.busy.set(true);
    this.message.set(null);
  }

  private finish(message: string, isError = false): void {
    this.busy.set(false);
    this.messageIsError.set(isError);
    this.message.set(message);
  }
}
