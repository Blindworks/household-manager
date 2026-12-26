import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { TabletNightSettings } from '../../models/tablet-night.model';
import { TabletNightService } from '../../services/tablet-night.service';

/** Admin page "Tablet-Nachtruhe": when motion must not wake the wall tablet. */
@Component({
  selector: 'app-admin-tablet-night',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './admin-tablet-night.component.html',
  styleUrl: './admin-tablet-night.component.scss'
})
export class AdminTabletNightComponent implements OnInit {
  private readonly api = inject(TabletNightService);

  readonly settings = signal<TabletNightSettings | null>(null);
  readonly loadError = signal<string | null>(null);
  readonly busy = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageIsError = signal(false);

  ngOnInit(): void {
    this.api.getSettings().subscribe({
      next: settings => this.settings.set({ ...settings }),
      error: () => this.loadError.set('Die Einstellungen konnten nicht geladen werden.')
    });
  }

  save(): void {
    const current = this.settings();
    if (!current || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.message.set(null);
    this.api.saveSettings(current).subscribe({
      next: saved => {
        this.settings.set({ ...saved });
        this.finish('Gespeichert.');
      },
      error: (error: HttpErrorResponse) => this.finish(error.error?.message ?? 'Speichern fehlgeschlagen.', true)
    });
  }

  private finish(message: string, isError = false): void {
    this.busy.set(false);
    this.messageIsError.set(isError);
    this.message.set(message);
  }
}
