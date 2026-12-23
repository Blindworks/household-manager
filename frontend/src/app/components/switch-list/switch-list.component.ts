import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { SwitchEntity } from '../../models/switch.model';
import { SwitchLook, switchLook } from '../../shared/switch-look.util';
import { TILE_VISIBILITY_OPTIONS, TileVisibility } from '../../models/entity-state.model';

/**
 * Praesentationale Liste von Schalter-Zeilen (Icon, Name, Zustand) im
 * Karten-Stil: flach und grau = aus, erhabene Karte mit farbigem Symbol = an
 * (Lampen gelb, uebrige Geraete blau).
 * Haelt keinen Zustand und ruft keine Services auf: Kachel und Dialog reichen
 * die Daten herein und behandeln das `toggled`-Ereignis.
 */
@Component({
  selector: 'app-switch-list',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './switch-list.component.html',
  styleUrl: './switch-list.component.scss'
})
export class SwitchListComponent {
  @Input({ required: true }) switches: SwitchEntity[] = [];

  /** Entity-IDs mit laufendem Schaltbefehl; deren Zeilen sind gesperrt. */
  @Input() pendingIds: ReadonlySet<string> = new Set<string>();

  /** Tonalitaet: dunkle Kachel oder heller Dialog. */
  @Input() variant: 'tile' | 'dialog' = 'tile';

  /**
   * Arrangement: stacked (default) or a grid of three columns (two on phones).
   * The dashboard tile uses the grid, otherwise the switches would run across
   * the full width of the wall tablet.
   */
  @Input() layout: 'list' | 'grid' = 'list';

  /** Shows a selector below each switch for its rule on the dashboard switch tile. */
  @Input() tileVisibilityEditable = false;

  @Output() toggled = new EventEmitter<SwitchEntity>();

  /** The tile rule chosen for a switch; only emitted while `tileVisibilityEditable` is set. */
  @Output() tileVisibilityChanged = new EventEmitter<{ entity: SwitchEntity; visibility: TileVisibility }>();

  readonly tileVisibilityOptions = TILE_VISIBILITY_OPTIONS;

  tileVisibilityOf(entity: SwitchEntity): TileVisibility {
    return entity.tileVisibility ?? 'AUTO';
  }

  onTileVisibilityChange(entity: SwitchEntity, value: string): void {
    this.tileVisibilityChanged.emit({ entity, visibility: value as TileVisibility });
  }

  look(entity: SwitchEntity): SwitchLook {
    return switchLook(entity);
  }

  isOn(entity: SwitchEntity): boolean {
    return entity.state === 'on';
  }

  isPending(entity: SwitchEntity): boolean {
    return this.pendingIds.has(entity.entityId);
  }

  /** Beschriftung des Schalterzustands. */
  stateLabel(entity: SwitchEntity): string {
    if (!entity.available) {
      return 'Nicht verfügbar';
    }
    return this.isOn(entity) ? 'An' : 'Aus';
  }

  /** Formatierte Leistungsanzeige, z. B. "1.240 W"; null wenn nichts anzuzeigen ist. */
  powerLabel(entity: SwitchEntity): string | null {
    if (!entity.available || !this.isOn(entity) || entity.powerWatts == null) {
      return null;
    }
    return `${Math.round(entity.powerWatts).toLocaleString('de-DE')} W`;
  }
}
