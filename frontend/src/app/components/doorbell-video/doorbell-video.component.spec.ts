import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { Subject } from 'rxjs';
import { BlinkService } from '../../services/blink.service';
import { DoorbellService } from '../../services/doorbell.service';
import { DoorbellVideoComponent, FAILURES_BEFORE_SNAPSHOT, LIVE_RETRY_MS } from './doorbell-video.component';

const PIXEL = 'data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEKAAEALAAAAAABAAEAAAICTAEAOw==';

describe('DoorbellVideoComponent', () => {
  let fixture: ComponentFixture<DoorbellVideoComponent>;
  let snapshot: Subject<Blob>;
  let liveUrl: jasmine.Spy;
  let takeSnapshot: jasmine.Spy;
  let video: HTMLVideoElement;

  beforeEach(() => {
    // The element must not really load anything: the test sends the events itself.
    spyOn(HTMLMediaElement.prototype, 'play').and.resolveTo();
    snapshot = new Subject<Blob>();
    liveUrl = jasmine.createSpy('liveUrl').and.callFake((_: string, attempt: number) => `data:,${attempt}`);
    takeSnapshot = jasmine.createSpy('takeSnapshot').and.returnValue(snapshot);
    TestBed.configureTestingModule({
      imports: [DoorbellVideoComponent],
      providers: [
        { provide: DoorbellService, useValue: { liveUrl } },
        { provide: BlinkService, useValue: { thumbnailUrl: () => PIXEL, takeSnapshot } }
      ]
    });
    fixture = TestBed.createComponent(DoorbellVideoComponent);
    fixture.componentRef.setInput('cameraId', '1');
    fixture.detectChanges();
    video = fixture.nativeElement.querySelector('video');
  });

  function fail(): void {
    fixture.componentInstance.onStopped();
    tick(LIVE_RETRY_MS);
    fixture.detectChanges();
  }

  it('starts muted and labels the old picture until the video runs', () => {
    expect(video.muted).toBeTrue();
    expect(fixture.nativeElement.textContent).toContain('das letzte gespeicherte Bild');
    video.dispatchEvent(new Event('playing'));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('img')).toBeNull();
    expect(fixture.nativeElement.textContent.trim()).toBe('Live');
  });

  it('tries again with a new request after a failure', fakeAsync(() => {
    const first = video.src;
    fail();
    expect(liveUrl).toHaveBeenCalledTimes(2);
    expect(video.src).not.toBe(first);
    fixture.destroy();
  }));

  it('asks once for a fresh picture when the live view keeps failing', fakeAsync(() => {
    for (let i = 0; i < FAILURES_BEFORE_SNAPSHOT + 2; i++) {
      fail();
    }
    expect(takeSnapshot).toHaveBeenCalledTimes(1);
    snapshot.next(new Blob(['x'], { type: 'image/jpeg' }));
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('eben aufgenommenes Standbild');
    fixture.destroy();
  }));

  it('ends the request and the retries when it is closed', fakeAsync(() => {
    fixture.componentInstance.onStopped();
    fixture.destroy();
    tick(LIVE_RETRY_MS);
    expect(video.hasAttribute('src')).toBeFalse();
    expect(liveUrl).toHaveBeenCalledTimes(1);
  }));
});
