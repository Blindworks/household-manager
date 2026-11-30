/** A saved place of the Tesla (Admin → Tesla). Name shown in drives, charges, parking and the place entity. */
export interface TeslaPlace {
  id: number;
  name: string;
  latitude: number;
  longitude: number;
  radiusMeters: number;
  /** Own electricity price at this place; used by the cost forecast instead of the price of the kind. */
  pricePerKwh?: number | null;
}

export interface TeslaPlaces {
  places: TeslaPlace[];
  minRadiusMeters: number;
  maxRadiusMeters: number;
  defaultRadiusMeters: number;
  maxPrice: number;
}

export interface TeslaPlaceRequest {
  name: string;
  latitude: number;
  longitude: number;
  radiusMeters: number | null;
  pricePerKwh: number | null;
}
