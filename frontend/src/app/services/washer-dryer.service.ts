import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { WasherDryerSettings, WasherDryerStatus } from '../models/washer-dryer.model';

/** REST service of the washer/dryer detection (ADMIN only). */
@Injectable({ providedIn: 'root' })
export class WasherDryerService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/admin/washer-dryer';

  getSettings(): Observable<WasherDryerSettings> {
    return this.http.get<WasherDryerSettings>(`${this.baseUrl}/settings`);
  }

  saveSettings(settings: WasherDryerSettings): Observable<WasherDryerSettings> {
    return this.http.put<WasherDryerSettings>(`${this.baseUrl}/settings`, settings);
  }

  getStatus(): Observable<WasherDryerStatus> {
    return this.http.get<WasherDryerStatus>(`${this.baseUrl}/status`);
  }
}
