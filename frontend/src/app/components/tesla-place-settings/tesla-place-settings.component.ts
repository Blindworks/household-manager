import { AfterViewInit, Component, ElementRef, OnDestroy, OnInit, ViewChild, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import * as L from 'leaflet';
import { TeslaPlaceService } from '../../services/tesla-place.service';
import { TractiveService } from '../../services/tractive.service';
import { TeslaPlace, TeslaPlaces } from '../../models/tesla-place.model';
import { useLocalLeafletIcons } from '../../shared/leaflet-icons.util';

const DEFAULT_CENTER: L.LatLngExpression = [50.19, 8.74];

/**
 * Admin section for the saved places of the Tesla (Admin → Tesla). A click on the map sets the center of the
 * place being edited; the circle shows its radius. Drives, charges, parking and sentry show the place name.
 */
@Component({
  selector: 'app-tesla-place-settings',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-place-settings.component.html',
  styleUrls: ['../tesla-tire-settings/tesla-tire-settings.component.scss', './tesla-place-settings.component.scss']
})
export class TeslaPlaceSettingsComponent implements OnInit, AfterViewInit, OnDestroy {
  private readonly service = inject(TeslaPlaceService);
  private readonly tractive = inject(TractiveService);

  @ViewChild('mapContainer') mapContainer?: ElementRef<HTMLDivElement>;

  data: TeslaPlaces | null = null;
  /** Id of the place being edited; null = a new place. */
  editingId: number | null = null;
  name = '';
  latitude: number | null = null;
  longitude: number | null = null;
  radius: number | null = null;
  price: number | null = null;
  power: number | null = null;
  readonly busy = signal(false);
  message: string | null = null;
  messageIsError = false;

  private map?: L.Map;
  private placesLayer?: L.LayerGroup;
  private editLayer?: L.LayerGroup;

  ngOnInit(): void {
    this.load();
  }

  ngAfterViewInit(): void {
    if (!this.mapContainer) {
      return;
    }
    useLocalLeafletIcons();
    this.map = L.map(this.mapContainer.nativeElement).setView(DEFAULT_CENTER, 12);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; OpenStreetMap'
    }).addTo(this.map);
    this.placesLayer = L.layerGroup().addTo(this.map);
    this.editLayer = L.layerGroup().addTo(this.map);
    this.map.on('click', (event: L.LeafletMouseEvent) => {
      this.latitude = Number(event.latlng.lat.toFixed(6));
      this.longitude = Number(event.latlng.lng.toFixed(6));
      this.drawEdit();
    });
    this.drawPlaces();
  }

  ngOnDestroy(): void {
    this.map?.remove();
  }

  get canSave(): boolean {
    const d = this.data;
    if (!d || this.busy() || !this.name.trim() || this.latitude === null || this.longitude === null) {
      return false;
    }
    const radius = normalize(this.radius);
    const price = normalize(this.price);
    const power = normalize(this.power);
    return (radius === null || (radius >= d.minRadiusMeters && radius <= d.maxRadiusMeters))
      && (price === null || (price >= 0 && price <= d.maxPrice))
      && (power === null || (power >= d.minChargerPowerKw && power <= d.maxChargerPowerKw));
  }

  edit(place: TeslaPlace): void {
    this.editingId = place.id;
    this.name = place.name;
    this.latitude = place.latitude;
    this.longitude = place.longitude;
    this.radius = place.radiusMeters;
    this.price = place.pricePerKwh ?? null;
    this.power = place.chargerPowerKw ?? null;
    this.message = null;
    this.drawEdit();
    this.map?.setView([place.latitude, place.longitude], 15);
  }

  resetForm(): void {
    this.editingId = null;
    this.name = '';
    this.latitude = null;
    this.longitude = null;
    this.radius = this.data?.defaultRadiusMeters ?? null;
    this.price = null;
    this.power = null;
    this.drawEdit();
  }

  /** Copies the home position from the dog tracker home (Admin → Hundetracker-Zuhause) into the form. */
  takeHome(): void {
    this.tractive.getHomeSettings().subscribe({
      next: home => {
        if (home.homeLatitude === null || home.homeLongitude === null) {
          this.show('Beim Hundetracker ist kein Zuhause hinterlegt.', true);
          return;
        }
        this.latitude = home.homeLatitude;
        this.longitude = home.homeLongitude;
        if (!this.name.trim()) {
          this.name = 'Zuhause';
        }
        this.drawEdit();
        this.map?.setView([home.homeLatitude, home.homeLongitude], 16);
      },
      error: (err: Error) => this.show(err.message || 'Zuhause konnte nicht geladen werden.', true)
    });
  }

  save(): void {
    if (!this.canSave || this.latitude === null || this.longitude === null) {
      return;
    }
    const request = {
      name: this.name.trim(),
      latitude: this.latitude,
      longitude: this.longitude,
      radiusMeters: normalize(this.radius),
      pricePerKwh: normalize(this.price),
      chargerPowerKw: normalize(this.power)
    };
    this.busy.set(true);
    this.message = null;
    const call = this.editingId === null
      ? this.service.create(request)
      : this.service.update(this.editingId, request);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        this.show('Gespeichert.', false);
        this.load(true);
      },
      error: (err: Error) => {
        this.busy.set(false);
        this.show(err.message, true);
      }
    });
  }

  remove(place: TeslaPlace): void {
    if (this.busy() || !confirm(`Ort „${place.name}“ löschen?`)) {
      return;
    }
    this.busy.set(true);
    this.service.delete(place.id).subscribe({
      next: () => {
        this.busy.set(false);
        this.show('Gelöscht.', false);
        this.load(this.editingId === place.id);
      },
      error: (err: Error) => {
        this.busy.set(false);
        this.show(err.message, true);
      }
    });
  }

  formatPrice(place: TeslaPlace): string {
    return place.pricePerKwh == null ? '–' : `${place.pricePerKwh.toFixed(3).replace('.', ',')} €/kWh`;
  }

  formatPower(place: TeslaPlace): string {
    return place.chargerPowerKw == null ? '–' : `${String(place.chargerPowerKw).replace('.', ',')} kW`;
  }

  private load(resetForm = false): void {
    this.service.list().subscribe({
      next: data => {
        const first = this.data === null;
        this.data = data;
        if (first || resetForm) {
          this.resetForm();
        }
        this.drawPlaces();
      },
      error: (err: Error) => this.show(err.message, true)
    });
  }

  private drawPlaces(): void {
    if (!this.map || !this.placesLayer || !this.data) {
      return;
    }
    this.placesLayer.clearLayers();
    for (const place of this.data.places) {
      L.circle([place.latitude, place.longitude], {
        radius: place.radiusMeters, color: '#2563eb', weight: 1, fillOpacity: 0.08
      }).bindTooltip(place.name).addTo(this.placesLayer);
    }
    if (this.data.places.length > 0 && this.editingId === null && this.latitude === null) {
      const bounds = L.latLngBounds(this.data.places.map(p => [p.latitude, p.longitude] as L.LatLngTuple));
      this.map.fitBounds(bounds.pad(0.3), { maxZoom: 15 });
    }
  }

  private drawEdit(): void {
    if (!this.editLayer) {
      return;
    }
    this.editLayer.clearLayers();
    if (this.latitude === null || this.longitude === null) {
      return;
    }
    const radius = normalize(this.radius) ?? this.data?.defaultRadiusMeters ?? 150;
    L.marker([this.latitude, this.longitude]).addTo(this.editLayer);
    L.circle([this.latitude, this.longitude], {
      radius, color: '#16a34a', weight: 2, fillOpacity: 0.12
    }).addTo(this.editLayer);
  }

  onRadiusChange(): void {
    this.drawEdit();
  }

  private show(message: string, isError: boolean): void {
    this.message = message;
    this.messageIsError = isError;
  }
}

/** An empty number input binds null (or ''), which means "not set". */
function normalize(value: number | null | string): number | null {
  return value === null || value === '' ? null : Number(value);
}
