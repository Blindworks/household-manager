import { Component } from '@angular/core';
import { AsyncPipe } from '@angular/common';
import { TeslaCardComponent } from '../../components/tesla-card/tesla-card.component';
import { TeslaChargingPanelComponent } from '../../components/tesla-charging-panel/tesla-charging-panel.component';
import { TeslaTiresComponent } from '../../components/tesla-tires/tesla-tires.component';
import { TeslaMapComponent } from '../../components/tesla-map/tesla-map.component';
import { TeslaWeatherComponent } from '../../components/tesla-weather/tesla-weather.component';
import { TeslaNavigationComponent } from '../../components/tesla-navigation/tesla-navigation.component';
import { TeslaNearbyChargingComponent } from '../../components/tesla-nearby-charging/tesla-nearby-charging.component';
import { TeslaOpeningsComponent } from '../../components/tesla-openings/tesla-openings.component';
import { TeslaDrivesComponent } from '../../components/tesla-drives/tesla-drives.component';
import { TeslaChargesComponent } from '../../components/tesla-charges/tesla-charges.component';
import { TeslaActivityComponent } from '../../components/tesla-activity/tesla-activity.component';
import { TeslaStatesComponent } from '../../components/tesla-states/tesla-states.component';
import { TeslaIdlesComponent } from '../../components/tesla-idles/tesla-idles.component';
import { TeslaSentryComponent } from '../../components/tesla-sentry/tesla-sentry.component';
import { TeslaSoftwareComponent } from '../../components/tesla-software/tesla-software.component';
import { TeslaCommandLogComponent } from '../../components/tesla-command-log/tesla-command-log.component';
import { TeslaClimateComponent } from '../../components/tesla-climate/tesla-climate.component';
import { TeslaCostComponent } from '../../components/tesla-cost/tesla-cost.component';
import { TeslaChargingCostsComponent } from '../../components/tesla-charging-costs/tesla-charging-costs.component';
import { TeslaBatteryComponent } from '../../components/tesla-battery/tesla-battery.component';
import { TeslaRealRangeComponent } from '../../components/tesla-real-range/tesla-real-range.component';
import { TeslaConsumptionComponent } from '../../components/tesla-consumption/tesla-consumption.component';
import { AppearanceService } from '../../services/appearance.service';

/**
 * Full Tesla page in the regular app navigation (menu "Tesla"). All Tesla features live here;
 * the wall tablet view (/tablet/tesla) only shows the basic status card. New Tesla features
 * belong on this page. Each card loads and refreshes its own data.
 */
@Component({
  selector: 'app-tesla',
  standalone: true,
  imports: [AsyncPipe, TeslaCardComponent, TeslaChargingPanelComponent, TeslaTiresComponent, TeslaMapComponent, TeslaWeatherComponent, TeslaNavigationComponent, TeslaNearbyChargingComponent, TeslaOpeningsComponent, TeslaClimateComponent, TeslaDrivesComponent, TeslaChargesComponent, TeslaIdlesComponent, TeslaSentryComponent, TeslaSoftwareComponent, TeslaCommandLogComponent, TeslaActivityComponent, TeslaStatesComponent, TeslaBatteryComponent, TeslaCostComponent, TeslaChargingCostsComponent, TeslaRealRangeComponent, TeslaConsumptionComponent],
  templateUrl: './tesla.component.html',
  styleUrl: './tesla.component.scss'
})
export class TeslaComponent {
  constructor(readonly appearance: AppearanceService) {}
}
