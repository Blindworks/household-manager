import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

/**
 * Shared header of the Tesla cards with the car top view (climate, doors and windows, tire
 * pressure): icon and title on the left, the time of the last update on the right.
 */
@Component({
  selector: 'app-tesla-panel-header',
  standalone: true,
  templateUrl: './tesla-panel-header.component.html',
  styleUrls: ['./tesla-panel-header.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class TeslaPanelHeaderComponent {
  @Input({ required: true }) icon!: string;
  @Input({ required: true }) heading!: string;
  /** Last update, e.g. "Stand 08:12"; nothing is shown without it. */
  @Input() stamp: string | null = null;
}
