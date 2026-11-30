import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaStatesComponent } from './tesla-states.component';
import { TeslaStatesService } from '../../services/tesla-states.service';
import { TeslaStates } from '../../models/tesla-states.model';

const states: TeslaStates = {
  hours: 24, from: '2026-11-29T12:00:00', to: '2026-11-30T12:00:00', maxGapMinutes: 35,
  totals: [
    { kind: 'UNKNOWN', minutes: 120, percent: 8 },
    { kind: 'DRIVING', minutes: 60, percent: 4 },
    { kind: 'ASLEEP', minutes: 1260, percent: 88 }
  ],
  segments: [
    { kind: 'UNKNOWN', startedAt: '2026-11-29T12:00:00', endedAt: '2026-11-29T14:00:00', minutes: 120, reads: 0 },
    { kind: 'DRIVING', startedAt: '2026-11-29T14:00:00', endedAt: '2026-11-29T15:00:00', minutes: 60, reads: 4 },
    { kind: 'ASLEEP', startedAt: '2026-11-29T15:00:00', endedAt: '2026-11-30T12:00:00', minutes: 1260, reads: 84 }
  ],
  points: [
    { at: '2026-11-29T14:00:00', state: 'DRIVING', batteryLevel: 80, insideTemp: 20 },
    { at: '2026-11-29T15:00:00', state: 'DRIVING', batteryLevel: 74, insideTemp: 21 },
    { at: '2026-11-29T16:00:00', state: 'ASLEEP' }
  ]
};

describe('TeslaStatesComponent', () => {
  let fixture: ComponentFixture<TeslaStatesComponent>;
  let service: jasmine.SpyObj<TeslaStatesService>;

  function create(result = of(states)): HTMLElement {
    service = jasmine.createSpyObj<TeslaStatesService>('TeslaStatesService', ['getStates']);
    service.getStates.and.returnValue(result);
    TestBed.configureTestingModule({
      imports: [TeslaStatesComponent],
      providers: [{ provide: TeslaStatesService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaStatesComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  afterEach(() => fixture.destroy());

  it('draws the state bar, the current state and the totals', () => {
    const host = create();
    expect(service.getStates).toHaveBeenCalledWith(24);
    expect(host.querySelectorAll('.tesla-states__piece').length).toBe(3);
    expect(host.querySelector('.tesla-states__piece--asleep')).not.toBeNull();
    expect(host.querySelector('.tesla-states__now')?.textContent).toContain('Schläft');
    expect(host.querySelectorAll('.tesla-states__total').length).toBe(3);
  });

  it('offers only metrics with values', () => {
    const host = create();
    const labels = Array.from(host.querySelectorAll('.tesla-states__metrics button')).map(b => b.textContent?.trim());
    expect(labels).toEqual(['Akku', 'Temperatur']);
    expect(fixture.componentInstance.chartOptions).not.toBeNull();
  });

  it('shows the details of a tapped gap', () => {
    const host = create();
    (host.querySelector('.tesla-states__piece--unknown') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(host.querySelector('.tesla-states__detail')?.textContent).toContain('35 min');
  });

  it('shows the error of the first load', () => {
    const host = create(throwError(() => new Error('kaputt')));
    expect(host.textContent).toContain('kaputt');
  });
});
