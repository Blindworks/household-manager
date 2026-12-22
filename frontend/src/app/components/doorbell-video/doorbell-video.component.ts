import { Component, ElementRef, OnDestroy, OnInit, inject, input, signal, viewChild } from '@angular/core';
import { Subscription } from 'rxjs';
import { BlinkService } from '../../services/blink.service';
import { DoorbellService } from '../../services/doorbell.service';

/** Pause before the next try: the doorbell may refuse the live view while it records the press. */
export const LIVE_RETRY_MS = 3_000;
/** After this many failed tries in a row the camera is asked for a fresh still picture, once. */
export const FAILURES_BEFORE_SNAPSHOT = 3;

/**
 * Live video of one camera without sound. Until it runs, the last still picture is shown and
 * labelled as such, so an old picture never passes for the person at the door.
 */
@Component({
  selector: 'app-doorbell-video',
  standalone: true,
  templateUrl: './doorbell-video.component.html',
  styleUrl: './doorbell-video.component.scss'
})
export class DoorbellVideoComponent implements OnInit, OnDestroy {
  private readonly doorbell = inject(DoorbellService);
  private readonly blink = inject(BlinkService);

  readonly cameraId = input.required<string>();

  readonly live = signal(false);
  readonly stillUrl = signal<string | null>(null);
  readonly stillIsFresh = signal(false);

  private readonly video = viewChild.required<ElementRef<HTMLVideoElement>>('video');
  private attempt = Date.now();
  private failures = 0;
  private retry?: ReturnType<typeof setTimeout>;
  private snapshot?: Subscription;
  private snapshotUrl?: string;

  ngOnInit(): void {
    this.stillUrl.set(this.blink.thumbnailUrl(this.cameraId(), this.attempt));
    this.start();
  }

  ngOnDestroy(): void {
    clearTimeout(this.retry);
    this.snapshot?.unsubscribe();
    if (this.snapshotUrl) {
      URL.revokeObjectURL(this.snapshotUrl);
    }
    // Removing the element alone leaves the request open and the camera streaming.
    const video = this.video().nativeElement;
    video.removeAttribute('src');
    video.load();
  }

  onPlaying(): void {
    this.live.set(true);
    this.failures = 0;
  }

  /** Refused, broken off or at the time limit of the camera service: try again. */
  onStopped(): void {
    clearTimeout(this.retry);
    this.live.set(false);
    this.failures++;
    if (this.failures === FAILURES_BEFORE_SNAPSHOT && !this.snapshot) {
      this.takeSnapshot();
    }
    this.retry = setTimeout(() => this.start(), LIVE_RETRY_MS);
  }

  hideStill(): void {
    this.stillUrl.set(null);
  }

  private start(): void {
    const video = this.video().nativeElement;
    // The attribute alone does not mute an element created by Angular, and only a muted
    // video may start without a tap.
    video.muted = true;
    video.src = this.doorbell.liveUrl(this.cameraId(), ++this.attempt);
    // A failed load also arrives as `error` event, which starts the next try.
    video.play()?.catch(() => undefined);
  }

  private takeSnapshot(): void {
    this.snapshot = this.blink.takeSnapshot(this.cameraId()).subscribe({
      next: picture => {
        this.snapshotUrl = URL.createObjectURL(picture);
        this.stillUrl.set(this.snapshotUrl);
        this.stillIsFresh.set(true);
      },
      error: () => undefined
    });
  }
}
