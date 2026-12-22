import { Component, input, signal } from '@angular/core';
import { ComponentFixture, TestBed, discardPeriodicTasks, fakeAsync, tick } from '@angular/core/testing';
import { Observable, of, throwError } from 'rxjs';
import { DoorbellRing } from '../../models/doorbell.model';
import { DoorbellService } from '../../services/doorbell.service';
import { ViewModeService } from '../../services/view-mode.service';
import { DoorbellVideoComponent } from '../doorbell-video/doorbell-video.component';
import { DoorbellOverlayComponent, RING_POLL_MS } from './doorbell-overlay.component';

@Component({ selector: 'app-doorbell-video', standalone: true, template: '' })
class FakeVideoComponent {
  readonly cameraId = input.required<string>();
}

const RING: DoorbellRing =
  { active: true, ringId: 'r1', cameraId: '1', cameraName: 'Frontdoor', remainingSeconds: 60 };

describe('DoorbellOverlayComponent', () => {
  let fixture: ComponentFixture<DoorbellOverlayComponent>;
  let answer: Observable<DoorbellRing>;
  const wallTablet = signal(true);
  const getRing = jasmine.createSpy('getRing');

  beforeEach(() => {
    wallTablet.set(true);
    answer = of({ active: false });
    getRing.calls.reset();
    getRing.and.callFake(() => answer);
    TestBed.configureTestingModule({
      imports: [DoorbellOverlayComponent],
      providers: [
        { provide: DoorbellService, useValue: { getRing } },
        { provide: ViewModeService, useValue: { showWallTabletOverlays: wallTablet } }
      ]
    }).overrideComponent(DoorbellOverlayComponent, {
      remove: { imports: [DoorbellVideoComponent] }, add: { imports: [FakeVideoComponent] }
    });
  });

  function create(): void {
    fixture = TestBed.createComponent(DoorbellOverlayComponent);
    poll();
  }

  function poll(): void {
    fixture.detectChanges();
    tick(RING_POLL_MS);
    fixture.detectChanges();
  }

  const dialog = (): HTMLElement | null => fixture.nativeElement.querySelector('[role="dialog"]');

  it('opens within one poll after the press', fakeAsync(() => {
    create();
    expect(dialog()).toBeNull();
    answer = of(RING);
    poll();
    expect(dialog()?.textContent).toContain('Es hat geklingelt');
    expect(dialog()?.querySelector('app-doorbell-video')).not.toBeNull();
    fixture.destroy();
    discardPeriodicTasks();
  }));

  it('keeps the running video while the same ring is reported', fakeAsync(() => {
    answer = of(RING);
    create();
    const video = dialog()?.querySelector('app-doorbell-video');
    answer = of({ ...RING, remainingSeconds: 50 });
    poll();
    expect(dialog()?.querySelector('app-doorbell-video')).toBe(video);
    fixture.destroy();
    discardPeriodicTasks();
  }));

  it('stays closed after closing by hand, a new press opens it again', fakeAsync(() => {
    answer = of(RING);
    create();
    dialog()!.querySelector('button')!.click();
    poll();
    expect(dialog()).toBeNull();
    answer = of({ ...RING, ringId: 'r2' });
    poll();
    expect(dialog()).not.toBeNull();
    fixture.destroy();
    discardPeriodicTasks();
  }));

  it('closes when the time is up, also without the backend', fakeAsync(() => {
    answer = of(RING);
    create();
    answer = throwError(() => new Error('offline'));
    poll();
    expect(dialog()).not.toBeNull();
    tick(60_000);
    fixture.detectChanges();
    expect(dialog()).toBeNull();
    fixture.destroy();
    discardPeriodicTasks();
  }));

  it('does nothing outside the wall tablet', fakeAsync(() => {
    wallTablet.set(false);
    answer = of(RING);
    create();
    expect(getRing).not.toHaveBeenCalled();
    expect(dialog()).toBeNull();
    fixture.destroy();
    discardPeriodicTasks();
  }));
});
