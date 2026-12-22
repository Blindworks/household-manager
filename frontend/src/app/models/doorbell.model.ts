/** Answer of GET /v1/blink/ring; everything but `active` is missing while nobody rang. */
export interface DoorbellRing {
  active: boolean;
  ringId?: string | null;
  cameraId?: string | null;
  cameraName?: string | null;
  /** Counted by the server, so a wrong tablet clock does not matter. */
  remainingSeconds?: number | null;
}

export interface DoorbellSettings {
  enabled: boolean;
  displaySeconds: number;
}

/** Connection of the camera service to Google's push service. */
export interface DoorbellStatus {
  state: string;
  error: string | null;
  lastRingAt: string | null;
}
