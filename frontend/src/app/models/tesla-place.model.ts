/** A saved place of the Tesla (Admin → Tesla). Name shown in drives, charges, parking and the place entity. */
export interface TeslaPlace {
  id: number;
  name: string;
  latitude: number;
  longitude: number;
  radiusMeters: number;
}

export interface TeslaPlaces {
  places: TeslaPlace[];
  minRadiusMeters: number;
  maxRadiusMeters: number;
  defaultRadiusMeters: number;
}

export interface TeslaPlaceRequest {
  name: string;
  latitude: number;
  longitude: number;
  radiusMeters: number | null;
}
