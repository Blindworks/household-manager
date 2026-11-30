import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import { TeslaWeatherService } from '../../services/tesla-weather.service';
import { TeslaWeather } from '../../models/tesla-weather.model';
import {
  dayLabel, formatPrecipitation, formatShortTemperature, formatTemperature, frostLabel, hourLabel, hourStrip,
  rainLabel, staleLabel, stationLabel, weatherLabel, weatherSymbol
} from '../../shared/tesla-weather.util';

/**
 * Weather at the car's last known position (DWD via Bright Sky). Reads only the backend's memory, never a
 * Tesla request; reloads every 5 minutes, a failed reload keeps the last state. Hidden while the feature
 * is switched off on Admin → Tesla.
 */
@Component({
  selector: 'app-tesla-weather',
  standalone: true,
  templateUrl: './tesla-weather.component.html',
  styleUrls: ['./tesla-weather.component.scss']
})
export class TeslaWeatherComponent implements OnInit {
  static readonly REFRESH_MS = 5 * 60_000;

  private readonly service = inject(TeslaWeatherService);
  private readonly destroyRef = inject(DestroyRef);
  private request: Subscription | null = null;

  data: TeslaWeather | null = null;
  error: string | null = null;
  loading = false;

  readonly symbol = weatherSymbol;
  readonly label = weatherLabel;
  readonly temperature = formatTemperature;
  readonly shortTemperature = formatShortTemperature;
  readonly precipitation = formatPrecipitation;
  readonly hourLabel = hourLabel;
  readonly strip = hourStrip;
  readonly station = stationLabel;
  readonly frost = frostLabel;
  readonly rain = rainLabel;
  readonly staleText = staleLabel;

  ngOnInit(): void {
    this.load();
    const timer = setInterval(() => this.load(), TeslaWeatherComponent.REFRESH_MS);
    this.destroyRef.onDestroy(() => {
      clearInterval(timer);
      this.request?.unsubscribe();
    });
  }

  dayName(date: string): string {
    return dayLabel(date, this.data?.fetchedAt?.substring(0, 10) ?? date);
  }

  private load(): void {
    this.request?.unsubscribe();
    this.loading = this.data === null;
    this.request = this.service.getWeather().subscribe({
      next: data => {
        this.loading = false;
        this.error = null;
        this.data = data;
      },
      error: (error: Error) => {
        this.loading = false;
        if (!this.data) {
          this.error = error.message;
        }
      }
    });
  }
}
