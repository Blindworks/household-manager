import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  ElectricityMeterValue,
  MeterReadingReminder,
  MeterReadingScheduleSettings
} from '../models/meter-reading-schedule.model';

/** Weekly meter reading routine: reminder (all users) and settings (ADMIN). */
@Injectable({ providedIn: 'root' })
export class MeterReadingScheduleService {
  private readonly http = inject(HttpClient);
  private readonly adminUrl = '/api/v1/admin/meter-reading-schedule';

  getReminder(): Observable<MeterReadingReminder> {
    return this.http.get<MeterReadingReminder>('/api/v1/meter-readings/reminder');
  }

  getSettings(): Observable<MeterReadingScheduleSettings> {
    return this.http.get<MeterReadingScheduleSettings>(`${this.adminUrl}/settings`);
  }

  saveSettings(settings: MeterReadingScheduleSettings): Observable<MeterReadingScheduleSettings> {
    return this.http.put<MeterReadingScheduleSettings>(`${this.adminUrl}/settings`, settings);
  }

  getElectricity(): Observable<ElectricityMeterValue> {
    return this.http.get<ElectricityMeterValue>(`${this.adminUrl}/electricity`);
  }
}
