import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { TeslaAlertSettings, TeslaAlertTestResult } from '../models/tesla-alert.model';

/** REST access to the Tesla alert settings (ADMIN). */
@Injectable({ providedIn: 'root' })
export class TeslaAlertService {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/v1/tesla/settings/alerts';

  get(): Observable<TeslaAlertSettings> {
    return this.http.get<TeslaAlertSettings>(this.url);
  }

  save(settings: TeslaAlertSettings): Observable<TeslaAlertSettings> {
    return this.http.put<TeslaAlertSettings>(this.url, {
      pushEnabled: settings.pushEnabled,
      telegramEnabled: settings.telegramEnabled,
      rules: settings.rules.map(rule => ({
        type: rule.type,
        enabled: rule.enabled,
        threshold: rule.threshold,
        option: rule.option,
        time: rule.time,
        lastDoneDate: rule.lastDoneDate || null,
        lastDoneKm: rule.lastDoneKm
      }))
    });
  }

  sendTest(): Observable<TeslaAlertTestResult> {
    return this.http.post<TeslaAlertTestResult>(`${this.url}/test`, {});
  }
}
