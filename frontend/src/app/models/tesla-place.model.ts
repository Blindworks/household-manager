/** A saved place of the Tesla (Admin → Tesla). Name shown in drives, charges, parking and the place entity. */
export interface TeslaPlace {
  id: number;
  name: string;
  latitude: number;
  longitude: number;
  radiusMeters: number;
  /** Own electricity price at this place; used by the cost forecast instead of the price of the kind. */
  pricePerKwh?: number | null;
  /** Charger power at this place in kW, maintained by hand. */
  chargerPowerKw?: number | null;
}

export interface TeslaPlaces {
  places: TeslaPlace[];
  minRadiusMeters: number;
  maxRadiusMeters: number;
  defaultRadiusMeters: number;
  maxPrice: number;
  minChargerPowerKw: number;
  maxChargerPowerKw: number;
}

export interface TeslaPlaceRequest {
  name: string;
  latitude: number;
  longitude: number;
  radiusMeters: number | null;
  pricePerKwh: number | null;
  chargerPowerKw: number | null;
}
