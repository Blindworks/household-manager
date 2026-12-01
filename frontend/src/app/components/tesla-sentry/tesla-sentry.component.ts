import { Component, DestroyRef, ElementRef, OnInit, ViewChild, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import * as L from 'leaflet';
import { TeslaSentryService } from '../../services/tesla-sentry.service';
import { TeslaSentryHistory, TeslaSentrySession } from '../../models/tesla-sentry.model';
import { formatDuration } from '../../shared/tesla-charges.util';
import {
  formatBatteryUsed, sentryDayLabel, sentryFacts, sentryPlaceLabel, sentryPlaceSplit, sentryTimeLabel
} from '../../shared/tesla-sentry.util';
import { teslaMarkerHtml } from '../../shared/tesla-map.util';

/**
 * Sentry mode history of the Tesla, own history only (never a Tesla request): the running period
 * first, then period 7/30/90 days with totals and a map of all places where sentry mode was on;
 * tapping a row zooms to its place. Reloads every 5 minutes; a failed reload keeps the last list.
 * The map container is always in the DOM.
 */
@Component({
  selector: 'app-tesla-sentry',
  standalone: true,
  templateUrl: './tesla-sentry.component.html',
  styleUrls: ['./tesla-sentry.component.scss']
})
export class TeslaSentryComponent implements OnInit {
  static readonly REFRESH_MS = 5 * 60_000;
  static readonly CURRENT_KEY = 'current';
  readonly rangeOptions = [7, 30, 90];

  private readonly service = inject(TeslaSentryService);
  private readonly destroyRef = inject(DestroyRef);
  private request: Subscription | null = null;
  private map?: L.Map;
  private layer?: L.LayerGroup;

  @ViewChild('mapContainer') private mapContainer?: ElementRef<HTMLDivElement>;

  days = 30;
  data: TeslaSentryHistory | null = null;
  error: string | null = null;
  loading = false;
  selectedKey: string | null = null;

  readonly formatDuration = formatDuration;
  readonly formatBatteryUsed = formatBatteryUsed;
  readonly dayLabel = sentryDayLabel;
  readonly timeLabel = sentryTimeLabel;
  readonly placeLabel = sentryPlaceLabel;
  readonly facts = sentryFacts;
  readonly placeSplit = sentryPlaceSplit;

  /** The running period first, then the finished ones. */
  get rows(): TeslaSentrySession[] {
    if (!this.data) {
      return [];
    }
    return this.data.current ? [this.data.current, ...this.data.sessions] : this.data.sessions;
  }

  /** Rows with a recorded position (the map shows only these). */
  get placed(): TeslaSentrySession[] {
    return this.rows.filter(session => session.latitude != null && session.longitude != null);
  }

  get selected(): TeslaSentrySession | undefined {
    return this.rows.find(session => this.keyOf(session) === this.selectedKey);
  }

  keyOf(session: TeslaSentrySession): string {
    return session.id == null ? TeslaSentryComponent.CURRENT_KEY : String(session.id);
  }

  ngOnInit(): void {
    this.load();
    const timer = setInterval(() => this.load(), TeslaSentryComponent.REFRESH_MS);
    this.destroyRef.onDestroy(() => {
      clearInterval(timer);
      this.request?.unsubscribe();
      this.map?.remove();
    });
  }

  setDays(days: number): void {
    if (days === this.days) {
      return;
    }
    this.days = days;
    this.data = null;
    this.selectedKey = null;
    this.load();
  }

  toggle(session: TeslaSentrySession): void {
    const key = this.keyOf(session);
    this.selectedKey = this.selectedKey === key ? null : key;
    setTimeout(() => this.renderMap());
  }

  private load(): void {
    this.request?.unsubscribe();
    this.loading = this.data === null;
    this.request = this.service.getSentry(this.days).subscribe({
      next: data => {
        this.loading = false;
        this.error = null;
        this.data = data;
        if (this.selectedKey !== null && !this.selected) {
          this.selectedKey = null;
        }
        setTimeout(() => this.renderMap());
      },
      error: (error: Error) => {
        this.loading = false;
        if (!this.data) {
          this.error = error.message;
        }
      }
    });
  }

  private renderMap(): void {
    const container = this.mapContainer?.nativeElement;
    const placed = this.placed;
    if (!container || placed.length === 0) {
      return;
    }
    if (!this.map) {
      // Same look as the location map: dark tiles (SCSS), no zoom buttons (pinch/scroll zoom stays).
      this.map = L.map(container, { zoomControl: false });
      L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '&copy; OpenStreetMap',
        maxZoom: 19
      }).addTo(this.map);
      this.layer = L.layerGroup().addTo(this.map);
    }
    this.map.invalidateSize();
    this.layer!.clearLayers();
    const selectedKey = this.selectedKey;
    for (const session of placed) {
      const active = this.keyOf(session) === selectedKey;
      // Selected and running period as the full Tesla marker, the other places muted.
      const prominent = active || (selectedKey === null && session.ongoing);
      const icon = L.divIcon({
        className: prominent ? 'tesla-marker' : 'tesla-marker tesla-sentry-marker--muted',
        html: teslaMarkerHtml(null),
        iconSize: prominent ? [28, 28] : [18, 18],
        iconAnchor: prominent ? [14, 14] : [9, 9]
      });
      L.marker(L.latLng(session.latitude!, session.longitude!), {
        icon, keyboard: false, zIndexOffset: prominent ? 1000 : 0
      }).addTo(this.layer!);
    }
    const selected = this.selected;
    if (selected?.latitude != null && selected.longitude != null) {
      this.map.setView(L.latLng(selected.latitude, selected.longitude), 16);
    } else {
      const bounds = L.latLngBounds(placed.map(s => L.latLng(s.latitude!, s.longitude!)));
      this.map.fitBounds(bounds, { maxZoom: 15, padding: [24, 24] });
    }
  }
}
