import { Component, DestroyRef, signal } from '@angular/core';
import { AsyncPipe } from '@angular/common';
import { TeslaCardComponent } from '../../components/tesla-card/tesla-card.component';
import { TeslaChargingPanelComponent } from '../../components/tesla-charging-panel/tesla-charging-panel.component';
import { TeslaVehicleViewsComponent } from '../../components/tesla-vehicle-views/tesla-vehicle-views.component';
import { TeslaMapComponent } from '../../components/tesla-map/tesla-map.component';
import { TeslaWeatherComponent } from '../../components/tesla-weather/tesla-weather.component';
import { TeslaNavigationComponent } from '../../components/tesla-navigation/tesla-navigation.component';
import { TeslaNearbyChargingComponent } from '../../components/tesla-nearby-charging/tesla-nearby-charging.component';
import { TeslaDrivesComponent } from '../../components/tesla-drives/tesla-drives.component';
import { TeslaChargingComponent } from '../../components/tesla-charging/tesla-charging.component';
import { TeslaActivityComponent } from '../../components/tesla-activity/tesla-activity.component';
import { TeslaStatesComponent } from '../../components/tesla-states/tesla-states.component';
import { TeslaIdlesComponent } from '../../components/tesla-idles/tesla-idles.component';
import { TeslaSentryComponent } from '../../components/tesla-sentry/tesla-sentry.component';
import { TeslaSoftwareComponent } from '../../components/tesla-software/tesla-software.component';
import { TeslaCommandLogComponent } from '../../components/tesla-command-log/tesla-command-log.component';
import { TeslaCostComponent } from '../../components/tesla-cost/tesla-cost.component';
import { TeslaBatteryComponent } from '../../components/tesla-battery/tesla-battery.component';
import { TeslaRealRangeComponent } from '../../components/tesla-real-range/tesla-real-range.component';
import { TeslaConsumptionComponent } from '../../components/tesla-consumption/tesla-consumption.component';
import { AppearanceService } from '../../services/appearance.service';

/**
 * Full Tesla page in the regular app navigation (menu "Tesla"). All Tesla features live here;
 * the wall tablet view (/tablet/tesla) only shows the basic status card. New Tesla features
 * belong on this page. Each card loads and refreshes its own data.
 *
 * The status card is always shown; every other card starts collapsed and is only created
 * (and starts loading) once its header is tapped. Collapsing destroys it again.
 */
/** One collapsible card on the Tesla page. */
export interface TeslaPageSection {
  key: string;
  title: string;
  icon: string;
  wide: boolean;
}

/** Order, titles and widths of the collapsible cards (single definition). */
export const TESLA_PAGE_SECTIONS: readonly TeslaPageSection[] = [
  { key: 'map', title: 'Karte', icon: 'map', wide: true },
  { key: 'weather', title: 'Wetter am Auto', icon: 'partly_cloudy_day', wide: true },
  { key: 'navigation', title: 'Ziel senden', icon: 'near_me', wide: true },
  { key: 'nearby-charging', title: 'Laden in der Nähe', icon: 'ev_station', wide: true },
  { key: 'charging-panel', title: 'Ladesteuerung', icon: 'bolt', wide: false },
  { key: 'vehicle-views', title: 'Klima, Türen und Reifen', icon: 'directions_car', wide: false },
  { key: 'battery', title: 'Batteriezustand', icon: 'battery_full', wide: false },
  { key: 'real-range', title: 'Reale Reichweite', icon: 'route', wide: false },
  { key: 'consumption', title: 'Verbrauch', icon: 'speed', wide: true },
  { key: 'cost', title: 'Kostenprognose', icon: 'euro', wide: true },
  { key: 'charging', title: 'Laden', icon: 'electric_car', wide: true },
  { key: 'activity', title: 'Aktivität', icon: 'timeline', wide: true },
  { key: 'command-log', title: 'Befehle', icon: 'terminal', wide: true },
  { key: 'states', title: 'Zustandsverlauf', icon: 'monitoring', wide: true },
  { key: 'drives', title: 'Fahrten', icon: 'road', wide: true },
  { key: 'idles', title: 'Parkzeiten', icon: 'local_parking', wide: true },
  { key: 'sentry', title: 'Wächter-Verlauf', icon: 'shield', wide: true },
  { key: 'software', title: 'Software', icon: 'system_update', wide: true }
];

@Component({
  selector: 'app-tesla',
  standalone: true,
  imports: [AsyncPipe, TeslaCardComponent, TeslaChargingPanelComponent, TeslaVehicleViewsComponent, TeslaMapComponent, TeslaWeatherComponent, TeslaNavigationComponent, TeslaNearbyChargingComponent, TeslaDrivesComponent, TeslaChargingComponent, TeslaIdlesComponent, TeslaSentryComponent, TeslaSoftwareComponent, TeslaCommandLogComponent, TeslaActivityComponent, TeslaStatesComponent, TeslaBatteryComponent, TeslaCostComponent, TeslaRealRangeComponent, TeslaConsumptionComponent],
  templateUrl: './tesla.component.html',
  styleUrl: './tesla.component.scss'
})
export class TeslaComponent {
  readonly sections = TESLA_PAGE_SECTIONS;
  private readonly openKeys = signal<ReadonlySet<string>>(new Set());
  /** Cards whose content exists: open ones plus closing ones until their collapse animation ended. */
  private readonly renderedKeys = signal<ReadonlySet<string>>(new Set());
  private readonly closeTimers = new Map<string, ReturnType<typeof setTimeout>>();

  constructor(readonly appearance: AppearanceService, destroyRef: DestroyRef) {
    destroyRef.onDestroy(() => this.closeTimers.forEach(timer => clearTimeout(timer)));
  }

  isOpen(key: string): boolean {
    return this.openKeys().has(key);
  }

  isRendered(key: string): boolean {
    return this.renderedKeys().has(key);
  }

  toggle(key: string): void {
    if (this.isOpen(key)) {
      this.openKeys.update(keys => without(keys, key));
      // The content stays until the collapse animation ended, then it is destroyed (and stops loading data).
      this.closeTimers.set(key, setTimeout(() => {
        this.closeTimers.delete(key);
        this.renderedKeys.update(keys => without(keys, key));
      }, COLLAPSE_MS));
    } else {
      clearTimeout(this.closeTimers.get(key));
      this.closeTimers.delete(key);
      this.openKeys.update(keys => new Set(keys).add(key));
      this.renderedKeys.update(keys => new Set(keys).add(key));
    }
  }
}

/** Duration of the collapse animation, must match `$collapse-duration` in the SCSS. */
export const COLLAPSE_MS = 250;

function without(keys: ReadonlySet<string>, key: string): ReadonlySet<string> {
  const next = new Set(keys);
  next.delete(key);
  return next;
}
