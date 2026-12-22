import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { DoorbellRing, DoorbellSettings, DoorbellStatus } from '../models/doorbell.model';

/** REST service of the doorbell dialog and its admin page. */
@Injectable({ providedIn: 'root' })
export class DoorbellService {
  private readonly http = inject(HttpClient);
  private readonly adminUrl = '/api/v1/admin/doorbell';

  getRing(): Observable<DoorbellRing> {
    return this.http.get<DoorbellRing>('/api/v1/blink/ring');
  }

  /**
   * `attempt` makes every try a new request; `ngsw-bypass` keeps the endless answer away from
   * the service worker.
   */
  liveUrl(cameraId: string, attempt: number): string {
    return `/api/v1/blink/cameras/${encodeURIComponent(cameraId)}/live?ngsw-bypass=true&t=${attempt}`;
  }

  getSettings(): Observable<DoorbellSettings> {
    return this.http.get<DoorbellSettings>(`${this.adminUrl}/settings`);
  }

  saveSettings(settings: DoorbellSettings): Observable<DoorbellSettings> {
    return this.http.put<DoorbellSettings>(`${this.adminUrl}/settings`, settings);
  }

  getStatus(): Observable<DoorbellStatus> {
    return this.http.get<DoorbellStatus>(`${this.adminUrl}/status`);
  }

  testRing(): Observable<void> {
    return this.http.post<void>(`${this.adminUrl}/test`, {});
  }
}
