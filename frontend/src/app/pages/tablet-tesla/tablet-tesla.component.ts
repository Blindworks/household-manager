import { Component } from '@angular/core';
import { TabletShellComponent } from '../../components/tablet-shell/tablet-shell.component';
import { TeslaCardComponent } from '../../components/tesla-card/tesla-card.component';
import { TeslaChargingPanelComponent } from '../../components/tesla-charging-panel/tesla-charging-panel.component';
import { TeslaTiresComponent } from '../../components/tesla-tires/tesla-tires.component';
import { TeslaMapComponent } from '../../components/tesla-map/tesla-map.component';
import { TeslaOpeningsComponent } from '../../components/tesla-openings/tesla-openings.component';
import { TeslaDrivesComponent } from '../../components/tesla-drives/tesla-drives.component';
import { TeslaChargesComponent } from '../../components/tesla-charges/tesla-charges.component';
import { TeslaIdlesComponent } from '../../components/tesla-idles/tesla-idles.component';
import { TeslaClimateComponent } from '../../components/tesla-climate/tesla-climate.component';

/**
 * Tesla view for the wall tablet. The tile lives here instead of on the dashboard,
 * where it took too much space; the card and the map load and refresh their own data.
 */
@Component({
  selector: 'app-tablet-tesla',
  standalone: true,
  imports: [TabletShellComponent, TeslaCardComponent, TeslaChargingPanelComponent, TeslaTiresComponent, TeslaMapComponent, TeslaOpeningsComponent, TeslaClimateComponent, TeslaDrivesComponent, TeslaChargesComponent, TeslaIdlesComponent],
  templateUrl: './tablet-tesla.component.html',
  styleUrl: './tablet-tesla.component.scss'
})
export class TabletTeslaComponent {}
