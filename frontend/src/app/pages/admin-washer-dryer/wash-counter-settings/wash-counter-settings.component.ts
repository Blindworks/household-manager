import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { WasherDryerService } from '../../../services/washer-dryer.service';
import { WashCount } from '../../../models/washer-dryer.model';

/** Editable part of the counter; empty number inputs become null. */
interface WashCountForm {
  washesSinceCleaning: number | null;
  threshold: number | null;
  pushEnabled: boolean;
}

/** Section "Trommelreinigung" of the washer/dryer admin page: wash counter and its reminder. */
@Component({
  selector: 'app-wash-counter-settings',
  standalone: true,
  imports: [DatePipe, FormsModule],
  templateUrl: './wash-counter-settings.component.html',
  styleUrl: './wash-counter-settings.component.scss'
})
export class WashCounterSettingsComponent implements OnInit {
  private readonly api = inject(WasherDryerService);

  readonly count = signal<WashCount | null>(null);
  readonly form = signal<WashCountForm | null>(null);
  readonly busy = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageIsError = signal(false);

  ngOnInit(): void {
    this.api.getWashCount().subscribe({
      next: count => this.apply(count),
      error: () => this.showError('Der Waschgang-Zähler konnte nicht geladen werden.')
    });
  }

  save(): void {
    const form = this.form();
    const count = this.count();
    if (!form || !count) {
      return;
    }
    if (form.threshold === null || form.washesSinceCleaning === null) {
      this.showError('Bitte beide Zahlen ausfüllen.');
      return;
    }
    // Only a changed count is sent, otherwise a wash counted in the meantime would be lost
    const corrected = form.washesSinceCleaning !== count.washesSinceCleaning;
    this.run(this.api.saveWashCount({
      threshold: form.threshold,
      pushEnabled: form.pushEnabled,
      ...(corrected ? { washesSinceCleaning: form.washesSinceCleaning } : {})
    }), 'Gespeichert.');
  }

  markCleaned(): void {
    this.run(this.api.markDrumCleaned(), 'Der Zähler beginnt wieder bei 0.');
  }

  private run(request: Observable<WashCount>, success: string): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.message.set(null);
    request.subscribe({
      next: count => {
        this.apply(count);
        this.busy.set(false);
        this.messageIsError.set(false);
        this.message.set(success);
      },
      error: (error: HttpErrorResponse) => {
        this.busy.set(false);
        this.showError(error.error?.message ?? 'Speichern fehlgeschlagen.');
      }
    });
  }

  private apply(count: WashCount): void {
    this.count.set(count);
    this.form.set({
      washesSinceCleaning: count.washesSinceCleaning,
      threshold: count.threshold,
      pushEnabled: count.pushEnabled
    });
  }

  private showError(text: string): void {
    this.messageIsError.set(true);
    this.message.set(text);
  }
}
