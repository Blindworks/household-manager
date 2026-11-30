import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaSoftwareComponent } from './tesla-software.component';
import { TeslaSoftwareService } from '../../services/tesla-software.service';
import { TeslaSoftwareHistory } from '../../models/tesla-software.model';

describe('TeslaSoftwareComponent', () => {
  let fixture: ComponentFixture<TeslaSoftwareComponent>;

  function create(data: TeslaSoftwareHistory | Error): void {
    const service = jasmine.createSpyObj<TeslaSoftwareService>('TeslaSoftwareService', ['getSoftware']);
    service.getSoftware.and.returnValue(data instanceof Error ? throwError(() => data) : of(data));
    TestBed.configureTestingModule({
      imports: [TeslaSoftwareComponent],
      providers: [{ provide: TeslaSoftwareService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaSoftwareComponent);
    fixture.detectChanges();
  }

  afterEach(() => fixture.destroy());

  it('shows the installed version, a pending update and the history', () => {
    create({
      currentVersion: '2026.44.1', currentSince: '2026-11-25T10:00:00', currentSinceRecording: false,
      updateVersion: '2026.44.6', updateStatus: 'available',
      versions: [
        { id: 2, version: '2026.44.1', previousVersion: '2026.38.4', seenAt: '2026-11-25T10:00:00', initial: false, days: 5 },
        { id: 1, version: '2026.38.4', seenAt: '2026-11-01T10:00:00', initial: true, until: '2026-11-25T10:00:00', days: 24 }
      ]
    });
    const text = fixture.nativeElement.textContent as string;
    expect(fixture.nativeElement.querySelector('.tesla-software__version').textContent).toContain('2026.44.1');
    expect(text).toContain('seit 25.11.2026');
    expect(text).toContain('Update 2026.44.6 verfügbar');
    expect(text).toContain('spätestens 01.11.2026 – 25.11.2026 · 24 Tage');
    expect(fixture.nativeElement.querySelectorAll('.tesla-software__row').length).toBe(2);
    expect(fixture.nativeElement.querySelector('.tesla-software__row--current').dataset.version).toBe('2026.44.1');
  });

  it('says when no version was reported yet', () => {
    create({ versions: [] });
    expect(fixture.nativeElement.querySelector('.tesla-software__update')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Noch keine Softwareversion');
  });

  it('shows the error of the first load', () => {
    create(new Error('Software-Verlauf konnte nicht geladen werden.'));
    expect(fixture.nativeElement.querySelector('.tesla-software__error').textContent).toContain('nicht geladen');
  });
});
