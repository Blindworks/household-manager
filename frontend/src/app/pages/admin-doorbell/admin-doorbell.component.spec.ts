import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { DoorbellService } from '../../services/doorbell.service';
import { AdminDoorbellComponent } from './admin-doorbell.component';

describe('AdminDoorbellComponent', () => {
  function create(overrides: Partial<Record<keyof DoorbellService, jasmine.Spy>> = {}) {
    const api = {
      getSettings: jasmine.createSpy().and.returnValue(of({ enabled: true, displaySeconds: 60 })),
      getStatus: jasmine.createSpy().and.returnValue(of({ state: 'not_configured', error: null, lastRingAt: null })),
      saveSettings: jasmine.createSpy().and.callFake((settings: unknown) => of(settings)),
      testRing: jasmine.createSpy().and.returnValue(of(undefined)),
      ...overrides
    };
    TestBed.configureTestingModule({
      imports: [AdminDoorbellComponent], providers: [{ provide: DoorbellService, useValue: api }]
    });
    const fixture = TestBed.createComponent(AdminDoorbellComponent);
    fixture.detectChanges();
    return { fixture, api, text: () => fixture.nativeElement.textContent as string };
  }

  it('says what is missing when ring detection is not set up', () => {
    expect(create().text()).toContain('BLINK_FCM_API_KEY fehlt');
  });

  it('saves the edited settings', () => {
    const { fixture, api, text } = create();
    fixture.componentInstance.settings()!.displaySeconds = 90;
    fixture.componentInstance.save();
    fixture.detectChanges();
    expect(api.saveSettings).toHaveBeenCalledWith({ enabled: true, displaySeconds: 90 });
    expect(text()).toContain('Gespeichert.');
  });

  it('shows why the test failed', () => {
    const testRing = jasmine.createSpy().and.returnValue(
      throwError(() => ({ error: { message: 'Keine Blink-Türklingel gefunden.' } })));
    const { fixture, text } = create({ testRing });
    fixture.componentInstance.test();
    fixture.detectChanges();
    expect(text()).toContain('Keine Blink-Türklingel gefunden.');
  });
});
