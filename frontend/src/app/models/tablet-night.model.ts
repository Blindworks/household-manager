/** Night rest of the wall tablet, maintained on the admin page; times as `HH:mm`. */
export interface TabletNightSettings {
  enabled: boolean;
  from: string;
  to: string;
  brightnessPercent: number;
}

export interface TabletNightStatus {
  /** Motion does not wake the display now. */
  active: boolean;
  /** It is night, but the night rest is lifted until its end. */
  paused: boolean;
  endsAt: string;
  brightnessPercent: number;
}
