import { TeslaDrive, TeslaDriveDetail } from '../models/tesla-drives.model';

/** Only formatting of recorded drives (list and detail). */

const KM = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 1, minimumFractionDigits: 1 });
const WHOLE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 0 });

export function formatKm(km: number | null | undefined): string {
  return km == null ? '–' : `${KM.format(km)} km`;
}

/** "Mo., 30.11." */
export function driveDayLabel(drive: TeslaDrive): string {
  const date = new Date(drive.startedAt);
  return date.toLocaleDateString('de-DE', { weekday: 'short', day: '2-digit', month: '2-digit' });
}

/** "08:00–08:30"; a drive over midnight shows the end day too. */
export function driveTimeLabel(drive: TeslaDrive): string {
  const start = new Date(drive.startedAt);
  const end = new Date(drive.endedAt);
  const time = (d: Date) => d.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  const sameDay = start.toDateString() === end.toDateString();
  const endLabel = sameDay ? time(end)
    : `${end.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit' })} ${time(end)}`;
  return `${time(start)}–${endLabel}`;
}

function place(atHome: boolean | undefined, savedPlace: string | undefined): string {
  if (savedPlace) {
    return savedPlace;
  }
  if (atHome === true) {
    return 'Zuhause';
  }
  return atHome === false ? 'Unterwegs' : '–';
}

/** "Zuhause → Unterwegs", "Arbeit → Zuhause" (a saved place wins over home/away). */
export function driveRouteLabel(drive: TeslaDrive): string {
  return `${place(drive.startAtHome, drive.startPlace)} → ${place(drive.endAtHome, drive.endPlace)}`;
}

/** Short facts after the distance: battery used, top speed, outside temperature. */
export function driveFacts(drive: TeslaDrive): string[] {
  const facts: string[] = [];
  if (drive.batteryUsed != null) {
    facts.push(`Akku ${drive.batteryUsed > 0 ? '−' : '+'}${Math.abs(drive.batteryUsed)} %`);
  }
  if (drive.rangeUsedKm != null && drive.rangeUsedKm > 0) {
    facts.push(`Reichweite −${WHOLE.format(drive.rangeUsedKm)} km`);
  }
  if (drive.maxSpeedKmh != null) {
    facts.push(`bis ${WHOLE.format(drive.maxSpeedKmh)} km/h`);
  }
  if (drive.outsideTemp != null) {
    facts.push(`${KM.format(drive.outsideTemp)} °C`);
  }
  return facts;
}

/** One labelled value of the drive details. */
export interface DriveDetailFact {
  label: string;
  value: string;
}

/** "1 h 18 min", "25 min" */
export function formatDriveDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return hours > 0 ? `${hours} h ${rest} min` : `${rest} min`;
}

function fromTo(from: number | undefined, to: number | undefined, unit: string, format: Intl.NumberFormat): string | null {
  if (from == null && to == null) {
    return null;
  }
  const text = (v: number | undefined) => v == null ? '–' : format.format(v);
  return `${text(from)} → ${text(to)} ${unit}`;
}

/** Everything known about one drive as label/value pairs; unknown values are left out. */
export function driveDetailFacts(detail: TeslaDriveDetail): DriveDetailFact[] {
  const d = detail.drive;
  const facts: DriveDetailFact[] = [];
  const add = (label: string, value: string | null) => {
    if (value != null) {
      facts.push({ label, value });
    }
  };
  add('Strecke', formatKm(d.distanceKm));
  add('Dauer', `ca. ${formatDriveDuration(detail.durationMinutes)}`);
  add('Ø Tempo', detail.averageSpeedKmh != null ? `ca. ${WHOLE.format(detail.averageSpeedKmh)} km/h` : null);
  add('Höchsttempo', d.maxSpeedKmh != null ? `${WHOLE.format(d.maxSpeedKmh)} km/h` : null);
  add('Energie', detail.energyKwh != null ? `ca. ${KM.format(detail.energyKwh)} kWh` : null);
  add('Verbrauch', detail.whPerKm != null ? `${WHOLE.format(detail.whPerKm)} Wh/km` : null);
  add('Akku', fromTo(d.startBattery, d.endBattery, '%', WHOLE));
  add('Reichweite', fromTo(detail.startRangeKm, detail.endRangeKm, 'km', WHOLE));
  add('Effizienz', detail.efficiencyPercent != null
    ? `${WHOLE.format(detail.efficiencyPercent)} % der Nennreichweite` : null);
  add('Innen', fromTo(detail.insideTempStart, detail.insideTempEnd, '°C', KM));
  add('Außen', fromTo(detail.outsideTempStart, detail.outsideTempEnd, '°C', KM)
    ?? (d.outsideTemp != null ? `${KM.format(d.outsideTemp)} °C` : null));
  add('Klima', detail.climateOn == null ? null : detail.climateOn ? 'an' : 'aus');
  add('Kilometerstand', `${WHOLE.format(d.odometerKm)} km`);
  return facts;
}

/** True when the reads during the drive are enough for a chart (at least two with speed or battery). */
export function hasDriveChart(detail: TeslaDriveDetail): boolean {
  return detail.samples.filter(s => s.speedKmh != null || s.batteryLevel != null).length >= 2;
}

/** Speed (left axis) and battery (right axis) over the drive, from the regular reads. */
export function driveDetailChart(detail: TeslaDriveDetail, textColor: string): Record<string, unknown> {
  const number = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 0 });
  return {
    animation: false,
    grid: { left: 56, right: 48, top: 28, bottom: 28 },
    legend: { top: 0, textStyle: { color: textColor } },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'time', min: detail.drive.startedAt, max: detail.drive.endedAt, axisLabel: { color: textColor } },
    yAxis: [
      {
        type: 'value', min: 0,
        axisLabel: { color: textColor, formatter: (v: number) => `${number.format(v)} km/h` },
        splitLine: { lineStyle: { opacity: 0.15 } }
      },
      {
        type: 'value', min: 0, max: 100,
        axisLabel: { color: textColor, formatter: (v: number) => `${v} %` },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: 'Tempo', type: 'line', showSymbol: true, symbolSize: 5, color: '#3e6ae1',
        tooltip: { valueFormatter: (v: number) => `${number.format(v)} km/h` },
        data: detail.samples.filter(s => s.speedKmh != null).map(s => [s.at, s.speedKmh])
      },
      {
        name: 'Akku', type: 'line', yAxisIndex: 1, showSymbol: true, symbolSize: 5, color: '#2e7d32',
        tooltip: { valueFormatter: (v: number) => `${v} %` },
        data: detail.samples.filter(s => s.batteryLevel != null).map(s => [s.at, s.batteryLevel])
      }
    ]
  };
}
