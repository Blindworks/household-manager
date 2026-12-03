import { Component } from '@angular/core';
import { TeslaClimateComponent } from '../tesla-climate/tesla-climate.component';
import { TeslaOpeningsComponent } from '../tesla-openings/tesla-openings.component';
import { TeslaTiresComponent } from '../tesla-tires/tesla-tires.component';
import {
  TESLA_VEHICLE_VIEW_TABS,
  TeslaVehicleView,
  TeslaVehicleViewTab,
  activeVehicleView,
  loadVehicleView,
  saveVehicleView
} from '../../shared/tesla-vehicle-views.util';

/**
 * One card on /tesla for everything shown on the car's top view: climate, doors and windows,
 * tire pressure. Tabs in the header switch between them; the chosen tab is remembered per device.
 * All three panels stay mounted (hidden when not shown), so their state and 60-s refresh survive a
 * switch. A tab appears only while its panel has data; the card is hidden without any.
 * Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-vehicle-views',
  standalone: true,
  imports: [TeslaClimateComponent, TeslaOpeningsComponent, TeslaTiresComponent],
  templateUrl: './tesla-vehicle-views.component.html',
  styleUrls: ['./tesla-vehicle-views.component.scss']
})
export class TeslaVehicleViewsComponent {
  chosen: TeslaVehicleView = loadVehicleView();

  /** Tabs whose panel currently has data. */
  tabs(climate: TeslaClimateComponent, openings: TeslaOpeningsComponent, tires: TeslaTiresComponent): TeslaVehicleViewTab[] {
    const available: Record<TeslaVehicleView, boolean> = {
      climate: !!climate.climate,
      openings: !!openings.vehicle,
      tires: tires.visible
    };
    return TESLA_VEHICLE_VIEW_TABS.filter(tab => available[tab.view]);
  }

  active(tabs: TeslaVehicleViewTab[]): TeslaVehicleView | null {
    return activeVehicleView(this.chosen, tabs.map(tab => tab.view));
  }

  stamp(
    view: TeslaVehicleView | null,
    climate: TeslaClimateComponent,
    openings: TeslaOpeningsComponent,
    tires: TeslaTiresComponent
  ): string | null {
    switch (view) {
      case 'climate':
        return climate.updatedLabel;
      case 'openings':
        return openings.updatedLabel;
      case 'tires':
        return tires.updatedLabel;
      default:
        return null;
    }
  }

  select(view: TeslaVehicleView): void {
    this.chosen = view;
    saveVehicleView(view);
  }
}
