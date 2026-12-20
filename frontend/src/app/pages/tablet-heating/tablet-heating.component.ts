import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Observable, Subscription, forkJoin } from 'rxjs';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { LineChart } from 'echarts/charts';
import { GridComponent, MarkAreaComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import { TabletShellComponent } from '../../components/tablet-shell/tablet-shell.component';
import { ThermostatTileComponent } from '../../components/thermostat-tile/thermostat-tile.component';
import { ThermostatService } from '../../services/thermostat.service';
import { TemperatureService } from '../../services/temperature.service';
import { CurrentTemperatureReading } from '../../models/temperature.model';
import { Thermostat, ThermostatMode, ThermostatRange } from '../../models/thermostat.model';
import { RoomReading, formatTemp, gridColumns, roomReading } from '../../shared/thermostat-view.util';
import {
  HeatingItem,
  ThermostatGroup,
  buildHeatingItems,
  groupTargetsDiffer
} from '../../shared/thermostat-group.util';
import { buildSparklineOptions } from './heating-chart.util';

echarts.use([LineChart, GridComponent, MarkAreaComponent, CanvasRenderer]);

interface RangeOption {
  value: ThermostatRange;
  label: string;
}

/** Feste Stufen der Sammelaktion "Alle auf ...". */
const BULK_LEVELS: readonly number[] = [17, 21];

/**
 * Heizungsansicht fuer das Wandtablet: je Raum eine Kachel mit Ring-Zifferblatt,
 * Bedienung und Verlauf. Die Sammelaktion fragt vor dem Schreiben nach - das ist
 * der einzige Schutz, KIOSK darf serverseitig schreiben.
 */
@Component({
  selector: 'app-tablet-heating',
  standalone: true,
  imports: [TabletShellComponent, ThermostatTileComponent, NgxEchartsDirective, NgTemplateOutlet],
  providers: [provideEchartsCore({ echarts })],
  templateUrl: './tablet-heating.component.html',
  styleUrl: './tablet-heating.component.scss'
})
export class TabletHeatingComponent implements OnInit, OnDestroy {
  /** Das Tablet haengt dauerhaft in dieser Ansicht und muss sich selbst aktualisieren. */
  private static readonly REFRESH_INTERVAL_MS = 60_000;

  private readonly thermostatService = inject(ThermostatService);
  private readonly temperatureService = inject(TemperatureService);
  /** Letzte bekannte Raumtemperaturen; ein fehlgeschlagener Abruf laesst sie stehen. */
  private temperatures: CurrentTemperatureReading[] = [];
  private refreshTimer: number | null = null;
  /** Laufende Verlaufsabrufe, damit ein Zeitraumwechsel sie ablaesen kann. */
  private pendingHistory = new Subscription();

  readonly ranges: RangeOption[] = [
    { value: 'DAY', label: '24 Stunden' },
    { value: 'WEEK', label: '7 Tage' }
  ];
  readonly bulkLevels = BULK_LEVELS;
  readonly formatTemp = formatTemp;

  activeRange: ThermostatRange = 'DAY';

  thermostats: Thermostat[] = [];
  /** Overview: groups as one tile, the rest as single tiles. Rebuilt whenever the list changes. */
  items: HeatingItem[] = [];
  /** Name of the group whose members are shown; null = overview. Not persisted. */
  openGroupName: string | null = null;
  loaded = false;
  loadError: string | null = null;

  /**
   * Chart-Optionen je Thermostat als Felder, die nur bei Datenaenderung neu
   * entstehen. Ein Methodenaufruf im Template lieferte bei jeder Change-
   * Detection ein neues Objekt, und ngx-echarts zeichnete jedes Mal komplett
   * neu (notMerge) - Flackern auf der Wandanzeige.
   */
  readonly sparklines = new Map<number, Record<string, unknown> | null>();
  /** Raumfuehler je Thermostat als Feld, damit die Kachel nicht bei jeder Change-Detection ein neues Objekt bekommt. */
  readonly roomReadings = new Map<number, RoomReading | null>();
  readonly busyIds = new Set<number>();
  readonly tileErrors = new Map<number, string>();

  /** Gewaehlte Zieltemperatur der Sammelaktion; der Dialog haelt nur diese, nie die Zielliste. */
  bulkTemp: number | null = null;
  bulkBusy = false;
  bulkError: string | null = null;

  ngOnInit(): void {
    this.loadThermostats(false);
    this.refreshTimer = window.setInterval(
      () => this.reload(),
      TabletHeatingComponent.REFRESH_INTERVAL_MS
    );
  }

  ngOnDestroy(): void {
    if (this.refreshTimer !== null) {
      window.clearInterval(this.refreshTimer);
      this.refreshTimer = null;
    }
    this.pendingHistory.unsubscribe();
  }

  get columns(): number {
    const openGroup = this.openGroup;
    return gridColumns(openGroup ? openGroup.members.length : this.items.length);
  }

  /** The opened group, resolved from the current list (a refresh may have removed it). */
  get openGroup(): ThermostatGroup | null {
    if (this.openGroupName === null) {
      return null;
    }
    for (const item of this.items) {
      if (item.kind === 'group' && item.group.name === this.openGroupName) {
        return item.group;
      }
    }
    return null;
  }

  openGroupDetails(group: ThermostatGroup): void {
    this.openGroupName = group.name;
  }

  closeGroupDetails(): void {
    this.openGroupName = null;
  }

  groupTargetsDiffer(group: ThermostatGroup): boolean {
    return groupTargetsDiffer(group.members);
  }

  /** Every reachable member gets the same target (same path as "Alle auf", room regulation included). */
  setGroupTarget(group: ThermostatGroup, targetTemp: number): void {
    const ids = this.onlineMemberIds(group);
    if (ids.length === 0) {
      return;
    }
    this.writeGroup(group, this.thermostatService.bulk(ids, targetTemp));
  }

  setGroupMode(group: ThermostatGroup, mode: ThermostatMode): void {
    const ids = this.onlineMemberIds(group);
    if (ids.length === 0) {
      return;
    }
    this.writeGroup(group, forkJoin(ids.map(id => this.thermostatService.setMode(id, mode))));
  }

  get onlineCount(): number {
    return this.thermostats.filter(thermostat => thermostat.online).length;
  }

  setRange(range: ThermostatRange): void {
    if (range === this.activeRange) {
      return;
    }
    this.activeRange = range;
    this.loadHistories(false);
  }

  /** Turnusmaessige Aktualisierung: ein Fehlschlag laesst die Anzeige stehen. */
  reload(): void {
    this.loadThermostats(true);
  }

  setTarget(thermostat: Thermostat, targetTemp: number): void {
    this.write(thermostat.id, this.thermostatService.setTarget(thermostat.id, targetTemp));
  }

  setMode(thermostat: Thermostat, mode: ThermostatMode): void {
    this.write(thermostat.id, this.thermostatService.setMode(thermostat.id, mode));
  }

  openBulk(temp: number): void {
    this.bulkError = null;
    this.bulkTemp = temp;
  }

  cancelBulk(): void {
    this.bulkTemp = null;
    this.bulkError = null;
  }

  /**
   * Loest die Ziele erst jetzt aus der AKTUELLEN Liste auf (Regel confirmToggle):
   * ein Refresh bei offenem Dialog darf kein inzwischen offline gegangenes
   * Thermostat mitschalten.
   */
  confirmBulk(): void {
    const temp = this.bulkTemp;
    if (temp === null) {
      return;
    }
    const ids = this.thermostats.filter(thermostat => thermostat.online).map(thermostat => thermostat.id);
    if (ids.length === 0) {
      this.cancelBulk();
      return;
    }
    this.bulkBusy = true;
    this.thermostatService.bulk(ids, temp).subscribe({
      next: updated => {
        this.bulkBusy = false;
        this.bulkTemp = null;
        this.mergeThermostats(updated);
      },
      error: (error: HttpErrorResponse) => {
        console.error('Sammelaktion fehlgeschlagen:', error);
        this.bulkBusy = false;
        this.bulkError = error.error?.message ?? 'Sammelaktion fehlgeschlagen.';
        this.reload();
      }
    });
  }

  /** Members are resolved from the CURRENT list, so a member that went offline meanwhile is left out. */
  private onlineMemberIds(group: ThermostatGroup): number[] {
    const current = this.items
      .map(item => (item.kind === 'group' && item.group.name === group.name ? item.group : null))
      .find(found => found !== null) ?? group;
    return current.members.filter(member => member.online).map(member => member.id);
  }

  private writeGroup(group: ThermostatGroup, request: Observable<Thermostat[]>): void {
    const tileId = group.tile.id;
    this.busyIds.add(tileId);
    this.tileErrors.delete(tileId);
    request.subscribe({
      next: updated => {
        this.busyIds.delete(tileId);
        this.mergeThermostats(updated);
      },
      error: (error: HttpErrorResponse) => {
        console.error('Gruppe konnte nicht gesetzt werden:', error);
        this.busyIds.delete(tileId);
        this.tileErrors.set(tileId, error.error?.message ?? 'Befehl fehlgeschlagen.');
        this.reload();
      }
    });
  }

  private write(id: number, request: ReturnType<ThermostatService['setTarget']>): void {
    this.busyIds.add(id);
    this.tileErrors.delete(id);
    request.subscribe({
      next: updated => {
        this.busyIds.delete(id);
        this.mergeThermostats([updated]);
      },
      error: (error: HttpErrorResponse) => {
        console.error('Thermostat konnte nicht gesetzt werden:', error);
        this.busyIds.delete(id);
        this.tileErrors.set(id, error.error?.message ?? 'Befehl fehlgeschlagen.');
        // Zurueck auf den Serverwert: die Kachel verwirft ihren optimistischen
        // Stand, sobald ein frisches Objekt ankommt.
        this.reload();
      }
    });
  }

  private mergeThermostats(updated: Thermostat[]): void {
    const byId = new Map(updated.map(thermostat => [thermostat.id, thermostat]));
    this.thermostats = this.thermostats.map(thermostat => byId.get(thermostat.id) ?? thermostat);
    this.rebuildItems();
  }

  private rebuildItems(): void {
    this.items = buildHeatingItems(this.thermostats);
    if (this.openGroupName !== null && this.openGroup === null) {
      this.openGroupName = null;
    }
    this.updateRoomReadings();
  }

  private updateRoomReadings(): void {
    const now = Date.now();
    this.roomReadings.clear();
    for (const thermostat of this.thermostats) {
      this.roomReadings.set(thermostat.id, roomReading(thermostat, this.temperatures, now));
    }
    for (const item of this.items) {
      if (item.kind === 'group') {
        this.roomReadings.set(item.group.tile.id, roomReading(item.group.tile, this.temperatures, now));
      }
    }
  }

  /** Nur wenn ein Thermostat einen Raumfuehler hat - sonst kostet die Ansicht keinen Abruf mehr. */
  private loadRoomTemperatures(): void {
    if (!this.thermostats.some(thermostat => thermostat.roomSensorId)) {
      return;
    }
    this.temperatureService.getCurrent().subscribe({
      next: readings => {
        this.temperatures = readings;
        this.updateRoomReadings();
      },
      error: error => console.error('Raumtemperaturen konnten nicht geladen werden:', error)
    });
  }

  private loadThermostats(silent: boolean): void {
    if (!silent) {
      this.loadError = null;
    }
    this.thermostatService.list().subscribe({
      next: list => {
        this.thermostats = list;
        this.loaded = true;
        this.loadError = null;
        this.rebuildItems();
        this.loadRoomTemperatures();
        this.loadHistories(true);
      },
      error: (error: HttpErrorResponse) => {
        console.error('Fehler beim Laden der Thermostate:', error);
        // Alte Werte sind auf einer Wandanzeige mehr wert als gar keine.
        if (!silent) {
          this.loadError = 'Thermostate konnten nicht geladen werden.';
        }
      }
    });
  }

  private loadHistories(silent: boolean): void {
    // Laufende Abrufe abbestellen, bevor die naechsten starten - sonst koennte
    // eine aeltere, langsamere Antwort die Diagramme zum falschen Zeitraum
    // ueberschreiben.
    this.pendingHistory.unsubscribe();
    this.pendingHistory = new Subscription();
    const range = this.activeRange;

    for (const thermostat of this.thermostats) {
      this.pendingHistory.add(
        this.thermostatService.history(thermostat.id, range).subscribe({
          next: history => {
            this.sparklines.set(thermostat.id, buildSparklineOptions(history.points));
          },
          error: (error: HttpErrorResponse) => {
            console.error('Verlauf konnte nicht geladen werden:', error);
            if (!silent) {
              this.sparklines.set(thermostat.id, null);
            }
          }
        })
      );
    }
  }
}
