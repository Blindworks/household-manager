import { Component } from '@angular/core';
import { TabletShellComponent } from '../../components/tablet-shell/tablet-shell.component';
import { TeslaCardComponent } from '../../components/tesla-card/tesla-card.component';

/**
 * Tesla view for the wall tablet: basic status card only. All other Tesla features live on
 * the regular page /tesla (menu "Tesla"); the tablet view will be redesigned later.
 */
@Component({
  selector: 'app-tablet-tesla',
  standalone: true,
  imports: [TabletShellComponent, TeslaCardComponent],
  templateUrl: './tablet-tesla.component.html',
  styleUrl: './tablet-tesla.component.scss'
})
export class TabletTeslaComponent {}
