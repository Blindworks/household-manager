import { Component } from '@angular/core';
import { TabletShellComponent } from '../../components/tablet-shell/tablet-shell.component';
import { TeslaCardComponent } from '../../components/tesla-card/tesla-card.component';
import { TeslaChargingTileComponent } from '../../components/tesla-charging-tile/tesla-charging-tile.component';

/**
 * Tesla view for the wall tablet: status card plus a graphic charging tile while the car charges.
 * All other Tesla features live on the regular page /tesla (menu "Tesla"); the tablet view will be redesigned later.
 */
@Component({
  selector: 'app-tablet-tesla',
  standalone: true,
  imports: [TabletShellComponent, TeslaCardComponent, TeslaChargingTileComponent],
  templateUrl: './tablet-tesla.component.html',
  styleUrl: './tablet-tesla.component.scss'
})
export class TabletTeslaComponent {}
