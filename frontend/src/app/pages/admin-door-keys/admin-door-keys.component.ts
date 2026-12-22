import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DoorKeyInfo, DoorKeyService } from '../../services/door-key.service';

@Component({
  selector: 'app-admin-door-keys',
  standalone: true,
  imports: [DatePipe, FormsModule],
  templateUrl: './admin-door-keys.component.html',
  styleUrl: './admin-door-keys.component.scss'
})
export class AdminDoorKeysComponent implements OnInit {
  private readonly api = inject(DoorKeyService);

  readonly openUrl = `${window.location.origin}/api/v1/door-keys/open`;
  readonly headerName = 'X-Door-Key';

  readonly keys = signal<DoorKeyInfo[]>([]);
  readonly createdKey = signal<string | null>(null);
  readonly copied = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);
  name = '';

  ngOnInit(): void {
    this.load();
  }

  create(): void {
    const name = this.name.trim();
    if (!name || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.api.createKey(name).subscribe({
      next: created => {
        this.busy.set(false);
        this.createdKey.set(created.key);
        this.copied.set(null);
        this.name = '';
        this.load();
      },
      error: (error: HttpErrorResponse) => {
        this.busy.set(false);
        this.fail(error);
      }
    });
  }

  remove(key: DoorKeyInfo): void {
    if (!confirm(`Schlüssel „${key.name}“ löschen? Dieses Handy öffnet die Haustür dann nicht mehr.`)) {
      return;
    }
    this.error.set(null);
    this.api.deleteKey(key.id).subscribe({
      next: () => this.load(),
      error: (error: HttpErrorResponse) => this.fail(error)
    });
  }

  copy(text: string): void {
    // Undefined without HTTPS; the text stays selectable by hand
    navigator.clipboard?.writeText(text).then(
      () => this.copied.set(text),
      () => this.error.set('Kopieren nicht möglich, bitte von Hand markieren.')
    );
  }

  private load(): void {
    this.api.getKeys().subscribe({
      next: keys => this.keys.set(keys),
      error: (error: HttpErrorResponse) => this.fail(error)
    });
  }

  private fail(error: HttpErrorResponse): void {
    this.error.set(error.error?.message ?? 'Das hat nicht geklappt.');
  }
}
