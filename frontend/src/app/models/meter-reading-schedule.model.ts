import { MeterType } from './meter-reading.model';

export type Weekday = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

/** Weekly meter reading routine (Admin → Zählerstände). */
export interface MeterReadingScheduleSettings {
  dayOfWeek: Weekday;
  /** HH:mm */
  time: string;
  autoElectricity: boolean;
  electricityEntityId: string;
  remindGas: boolean;
  remindWater: boolean;
}

/** Open reminder of the weekly meter reading. */
export interface MeterReadingReminder {
  due: boolean;
  /** Local date-time of the most recent due time. */
  dueAt: string;
  missing: MeterType[];
  lastValues: Partial<Record<MeterType, number>>;
}

/** Current value of the electricity meter sensor. */
export interface ElectricityMeterValue {
  entityId: string;
  value: number | null;
  updatedAt: string | null;
  usable: boolean;
  problem: string | null;
}
