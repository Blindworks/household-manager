import { formatDays, softwareSinceLabel, softwareUpdateLabel, versionPeriodLabel } from './tesla-software.util';

describe('tesla-software.util', () => {
  it('formats days', () => {
    expect(formatDays(1)).toBe('1 Tag');
    expect(formatDays(0)).toBe('0 Tage');
  });

  it('marks an install date known only from the start of recording', () => {
    expect(softwareSinceLabel({ currentSince: '2026-11-30T10:00:00', currentSinceRecording: true, versions: [] }))
      .toBe('spätestens seit 30.11.2026');
    expect(softwareSinceLabel({ versions: [] })).toBe('');
  });

  it('translates the update status', () => {
    expect(softwareUpdateLabel({ versions: [] })).toBeNull();
    expect(softwareUpdateLabel({ updateStatus: 'downloading', updateVersion: '2026.44.6', versions: [] }))
      .toBe('Update 2026.44.6 wird geladen');
    expect(softwareUpdateLabel({ updateStatus: 'weird', versions: [] })).toBe('Update: weird');
  });

  it('labels the installed version without an end', () => {
    expect(versionPeriodLabel({ id: 1, version: 'v', seenAt: '2026-11-25T10:00:00', initial: false, days: 5 }))
      .toBe('seit 25.11.2026 · 5 Tage');
  });
});
