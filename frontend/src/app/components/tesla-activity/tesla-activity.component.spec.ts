import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaActivityComponent } from './tesla-activity.component';
import { TeslaActivityService } from '../../services/tesla-activity.service';
import { TeslaActivity } from '../../models/tesla-activity.model';

const activity: TeslaActivity = {
  hours: 24, from: '2026-11-29T12:00:00', to: '2026-11-30T12:00:00',
  totals: [
    { kind: 'DRIVING', minutes: 60, percent: 4 },
    { kind: 'CHARGING', minutes: 120, percent: 8 },
    { kind: 'PARKED', minutes: 1080, percent: 75 },
    { kind: 'UNKNOWN', minutes: 180, percent: 13 }
  ],
  distanceKm: 42.3, energyAddedKwh: 11,
  segments: [
    { kind: 'PARKED', startedAt: '2026-11-29T12:00:00', endedAt: '2026-11-30T06:00:00', minutes: 1080, ongoing: false,
      startBattery: 80, endBattery: 76, atHome: true },
    { kind: 'DRIVING', startedAt: '2026-11-30T06:00:00', endedAt: '2026-11-30T07:00:00', minutes: 60, ongoing: false,
      startBattery: 76, endBattery: 66, distanceKm: 42.3 },
    { kind: 'CHARGING', startedAt: '2026-11-30T07:00:00', endedAt: '2026-11-30T09:00:00', minutes: 120, ongoing: false,
      energyAddedKwh: 11 },
    { kind: 'UNKNOWN', startedAt: '2026-11-30T09:00:00', endedAt: '2026-11-30T12:00:00', minutes: 180, ongoing: false }
  ],
  battery: [{ at: '2026-11-30T06:00:00', battery: 76 }, { at: '2026-11-30T07:00:00', battery: 66 }]
};

describe('TeslaActivityComponent', () => {
  let fixture: ComponentFixture<TeslaActivityComponent>;
  let service: jasmine.SpyObj<TeslaActivityService>;

  function create(data: TeslaActivity): void {
    service = jasmine.createSpyObj<TeslaActivityService>('TeslaActivityService', ['getActivity']);
    service.getActivity.and.returnValue(of(data));
    TestBed.configureTestingModule({
      imports: [TeslaActivityComponent],
      providers: [{ provide: TeslaActivityService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaActivityComponent);
    fixture.detectChanges();
  }

  afterEach(() => fixture.destroy());

  it('draws one bar piece per segment and the totals', () => {
    create(activity);
    const host = fixture.nativeElement as HTMLElement;
    expect(service.getActivity).toHaveBeenCalledWith(24);
    expect(host.querySelectorAll('.tesla-activity__piece').length).toBe(4);
    expect(host.querySelector('.tesla-activity__piece--driving')).not.toBeNull();
    expect(host.querySelectorAll('.tesla-activity__total').length).toBe(4);
    expect(host.querySelector('.tesla-activity__summary')?.textContent).toContain('42,3 km gefahren');
  });

  it('shows the details of a tapped piece', () => {
    create(activity);
    const host = fixture.nativeElement as HTMLElement;
    (host.querySelector('.tesla-activity__piece--driving') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(host.querySelector('.tesla-activity__detail')?.textContent).toContain('Fahren');
    expect(host.querySelector('.tesla-activity__detail')?.textContent).toContain('76 % → 66 %');
  });

  it('reloads with the chosen range', () => {
    create(activity);
    const buttons = (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('.tesla-activity__range');
    buttons[2].click();
    expect(service.getActivity).toHaveBeenCalledWith(168);
  });

  it('says so when nothing was recorded', () => {
    create({ ...activity, distanceKm: 0, energyAddedKwh: 0, battery: [],
      segments: [{ kind: 'UNKNOWN', startedAt: activity.from, endedAt: activity.to, minutes: 1440, ongoing: false }] });
    expect((fixture.nativeElement as HTMLElement).querySelector('.tesla-activity__empty')?.textContent)
      .toContain('nichts aufgezeichnet');
  });
});
