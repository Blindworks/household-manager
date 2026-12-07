import { Component } from '@angular/core';
import { TeslaChargesComponent } from '../tesla-charges/tesla-charges.component';
import { TeslaChargingCostsComponent } from '../tesla-charging-costs/tesla-charging-costs.component';

export type TeslaChargingTab = 'sessions' | 'costs';

/**
 * One card for charging on /tesla: tabs "Ladevorgänge" (sessions, price per station) and "Kosten" (charging
 * costs per period). Only the active tab is rendered, so switching to "Kosten" always reads fresh costs.
 */
@Component({
  selector: 'app-tesla-charging',
  standalone: true,
  imports: [TeslaChargesComponent, TeslaChargingCostsComponent],
  templateUrl: './tesla-charging.component.html',
  styleUrls: ['./tesla-charging.component.scss']
})
export class TeslaChargingComponent {
  readonly tabs: readonly { id: TeslaChargingTab; label: string }[] = [
    { id: 'sessions', label: 'Ladevorgänge' },
    { id: 'costs', label: 'Kosten' }
  ];

  tab: TeslaChargingTab = 'sessions';

  select(tab: TeslaChargingTab): void {
    this.tab = tab;
  }
}
