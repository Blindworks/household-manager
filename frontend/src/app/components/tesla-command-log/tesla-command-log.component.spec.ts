import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaCommandLogComponent } from './tesla-command-log.component';
import { TeslaCommandLogService } from '../../services/tesla-command-log.service';
import { TeslaCommandLog } from '../../models/tesla-command-log.model';

describe('TeslaCommandLogComponent', () => {
  let fixture: ComponentFixture<TeslaCommandLogComponent>;
  let service: jasmine.SpyObj<TeslaCommandLogService>;

  function create(data: TeslaCommandLog | Error): void {
    service = jasmine.createSpyObj<TeslaCommandLogService>('TeslaCommandLogService', ['getLog']);
    service.getLog.and.returnValue(data instanceof Error ? throwError(() => data) : of(data));
    TestBed.configureTestingModule({
      imports: [TeslaCommandLogComponent],
      providers: [{ provide: TeslaCommandLogService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaCommandLogComponent);
    fixture.detectChanges();
  }

  afterEach(() => fixture.destroy());

  it('lists commands with origin, source and error', () => {
    create({
      days: 30, total: 2, failed: 1,
      entries: [
        { id: 2, executedAt: '2026-11-30T18:05:00', source: 'FLEET', command: 'set_charge_limit', label: 'Ladelimit setzen',
          params: '80 %', origin: 'FLOW', originLabel: 'Flow „Laden nachts“', success: false,
          errorMessage: 'Das Auto ist nicht rechtzeitig aufgewacht.', durationMs: 2400 },
        { id: 1, executedAt: '2026-11-29T07:30:00', source: 'TESSIE', command: 'lock', label: 'verriegeln',
          origin: 'USER', originLabel: 'bene', success: true, durationMs: 900 }
      ]
    });
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('2 Befehle in 30 Tagen');
    expect(text).toContain('1 fehlgeschlagen');
    expect(text).toContain('Ladelimit setzen · 80 %');
    expect(text).toContain('Flow „Laden nachts“ · Tesla direkt · 2,4 s');
    expect(text).toContain('Das Auto ist nicht rechtzeitig aufgewacht.');
    expect(text).toContain('30.11. 18:05');
    expect(fixture.nativeElement.querySelectorAll('.tesla-commands__row--failed').length).toBe(1);
  });

  it('reloads with only failed commands', () => {
    create({ days: 30, total: 0, failed: 0, entries: [] });
    expect(fixture.nativeElement.textContent).toContain('Keine Befehle in diesem Zeitraum.');
    const buttons = fixture.nativeElement.querySelectorAll('.tesla-commands__chip') as NodeListOf<HTMLButtonElement>;
    buttons[buttons.length - 1].click();
    expect(service.getLog).toHaveBeenCalledWith(30, true);
  });

  it('shows the error of the first load', () => {
    create(new Error('Befehlsprotokoll konnte nicht geladen werden.'));
    expect(fixture.nativeElement.querySelector('.tesla-commands__error').textContent).toContain('nicht geladen');
  });
});
