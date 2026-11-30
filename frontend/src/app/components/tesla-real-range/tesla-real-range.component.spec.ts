import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaRealRangeComponent } from './tesla-real-range.component';
import { TeslaRealRangeService } from '../../services/tesla-real-range.service';
import { TeslaRealRange } from '../../models/tesla-real-range.model';

describe('TeslaRealRangeComponent', () => {
  let fixture: ComponentFixture<TeslaRealRangeComponent>;
  let service: jasmine.SpyObj<TeslaRealRangeService>;

  function create(range: TeslaRealRange | Error): void {
    service = jasmine.createSpyObj<TeslaRealRangeService>('TeslaRealRangeService', ['getRealRange']);
    service.getRealRange.and.returnValue(range instanceof Error ? throwError(() => range) : of(range));
    TestBed.configureTestingModule({
      imports: [TeslaRealRangeComponent],
      providers: [{ provide: TeslaRealRangeService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaRealRangeComponent);
    fixture.detectChanges();
  }

  const full: TeslaRealRange = {
    drives: 12, drivesUsed: 10, distanceKm: 420, efficiencyPercent: 82.5, batteryLevel: 60, ratedRangeKm: 300,
    realRangeKm: 247.5, ratedFullRangeKm: 500, realFullRangeKm: 412.5, consumptionWhPerKm: 171,
    capacityKwh: 72, capacitySource: 'ESTIMATED'
  };

  it('shows real and rated range with efficiency and consumption', () => {
    create(full);
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('248 km');
    expect(text).toContain('angezeigt 300 km');
    expect(text).toContain('82,5 %');
    expect(text).toContain('171 Wh/km');
    expect(text).toContain('10 von 12 Fahrten');
    expect(fixture.nativeElement.querySelector('.tesla-range__efficiency').dataset.tone).toBe('watch');
  });

  it('reloads with the chosen basis', () => {
    create(full);
    expect(service.getRealRange).toHaveBeenCalledWith(null);
    const buttons = fixture.nativeElement.querySelectorAll('.tesla-range__basis') as NodeListOf<HTMLButtonElement>;
    buttons[2].click();
    expect(service.getRealRange).toHaveBeenCalledWith(500);
  });

  it('shows a hint without enough drives', () => {
    create({ drives: 0, drivesUsed: 0, distanceKm: 0 });
    expect(fixture.nativeElement.querySelector('.tesla-range__hint').textContent).toContain('Noch keine Fahrt');
  });

  it('shows the error of the first load', () => {
    create(new Error('Reichweiten-Anfrage fehlgeschlagen.'));
    expect(fixture.nativeElement.querySelector('.tesla-range__error').textContent).toContain('fehlgeschlagen');
  });
});
