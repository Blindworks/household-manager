/** GET /v1/tesla/software — installed version, pending update and recorded history (never a Tesla request). */
export interface TeslaSoftwareHistory {
  currentVersion?: string;
  /** When the installed version was first seen; missing if not recorded yet */
  currentSince?: string;
  /** true: currentSince is only the start of recording, the install date is unknown */
  currentSinceRecording?: boolean;
  updateVersion?: string;
  /** Tesla's state of the pending update (available, downloading, scheduled, installing …) */
  updateStatus?: string;
  versions: TeslaSoftwareVersion[];
}

export interface TeslaSoftwareVersion {
  id: number;
  version: string;
  previousVersion?: string;
  seenAt: string;
  /** Already installed when recording started */
  initial: boolean;
  /** When the next version was first seen; missing for the installed one */
  until?: string;
  days: number;
}
