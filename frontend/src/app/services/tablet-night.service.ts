import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { TabletNightSettings, TabletNightStatus } from '../models/tablet-night.model';

/** REST service of the wall tablet's night rest. */
@Injectable({ providedIn: 'root' })
export class TabletNightService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/v1/tablet-night';
  private readonly settingsUrl = '/api/v1/admin/tablet-night/settings';

  getStatus(): Observable<TabletNightStatus> {
    return this.http.get<TabletNightStatus>(this.url);
  }

  /** Lifts the night rest until its end. */
  pause(): Observable<TabletNightStatus> {
    return this.http.post<TabletNightStatus>(`${this.url}/pause`, {});
  }

  resume(): Observable<TabletNightStatus> {
    return this.http.post<TabletNightStatus>(`${this.url}/resume`, {});
  }

  getSettings(): Observable<TabletNightSettings> {
    return this.http.get<TabletNightSettings>(this.settingsUrl);
  }

  saveSettings(settings: TabletNightSettings): Observable<TabletNightSettings> {
    return this.http.put<TabletNightSettings>(this.settingsUrl, settings);
  }
}
