import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TabletNightStatus } from '../../models/tablet-night.model';
import { TabletNightService } from '../../services/tablet-night.service';
import { TabletNightButtonComponent } from './tablet-night-button.component';

describe('TabletNightButtonComponent', () => {
  const night: TabletNightStatus = { active: true, paused: false, endsAt: '07:00', brightnessPercent: 10 };
  const paused: TabletNightStatus = { ...night, active: false, paused: true };

  beforeEach(() => jasmine.clock().install());
  afterEach(() => jasmine.clock().uninstall());

  function create(status: TabletNightStatus, overrides: Partial<Record<keyof TabletNightService, jasmine.Spy>> = {}) {
    const api = {
      getStatus: jasmine.createSpy().and.returnValue(of(status)),
      pause: jasmine.createSpy().and.returnValue(of(paused)),
      resume: jasmine.createSpy().and.returnValue(of(night)),
      ...overrides
    };
    TestBed.configureTestingModule({
      imports: [TabletNightButtonComponent], providers: [{ provide: TabletNightService, useValue: api }]
    });
    const fixture = TestBed.createComponent(TabletNightButtonComponent);
    jasmine.clock().tick(1);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    const tap = () => {
      element.querySelector('button')!.click();
      fixture.detectChanges();
    };
    return { api, element, tap };
  }

  it('stays hidden during the day', () => {
    const { element } = create({ ...night, active: false });
    expect(element.querySelector('button')).toBeNull();
  });

  it('lifts the night rest and offers to restore it', () => {
    const { api, element, tap } = create(night);
    expect(element.textContent).toContain('Nachtruhe heute aufheben');
    tap();
    expect(api.pause).toHaveBeenCalledTimes(1);
    expect(element.textContent).toContain('Nachtruhe wieder an');
    tap();
    expect(api.resume).toHaveBeenCalledTimes(1);
    expect(element.textContent).toContain('Nachtruhe heute aufheben');
  });

  it('keeps the state and says so when the tap failed', () => {
    const { element, tap } = create(night, {
      pause: jasmine.createSpy().and.returnValue(throwError(() => new Error('offline')))
    });
    tap();
    expect(element.textContent).toContain('Hat nicht geklappt.');
    expect(element.textContent).toContain('Nachtruhe heute aufheben');
  });
});
