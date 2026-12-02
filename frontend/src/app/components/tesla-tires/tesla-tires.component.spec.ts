import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaTiresComponent } from './tesla-tires.component';
import { TeslaTiresService } from '../../services/tesla-tires.service';
import { TeslaTires } from '../../models/tesla-tires.model';

describe('TeslaTiresComponent', () => {
  let fixture: ComponentFixture<TeslaTiresComponent>;
  let service: jasmine.SpyObj<TeslaTiresService>;

  function create(tires: TeslaTires): void {
    service = jasmine.createSpyObj<TeslaTiresService>('TeslaTiresService', ['getTires', 'getHistory']);
    service.getTires.and.returnValue(of(tires));
    service.getHistory.and.returnValue(of({ days: 30, lowPressureBar: 2.6, points: [] }));
    TestBed.configureTestingModule({
      imports: [TeslaTiresComponent],
      providers: [{ provide: TeslaTiresService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaTiresComponent);
    fixture.detectChanges();
  }

  it('stays hidden without any pressure', () => {
    create({ configured: true, lowPressureBar: 2.6, lowTires: [] });
    expect(fixture.nativeElement.querySelector('.tesla-tires')).toBeNull();
  });

  it('shows four values and marks the low tire red', () => {
    create({
      configured: true, frontLeft: 2.9, frontRight: 2.9, rearLeft: 2.3, rearRight: 2.9,
      lowPressureBar: 2.6, lowTires: ['RL']
    });
    const values = fixture.nativeElement.querySelectorAll('[data-tire]');
    expect(values.length).toBe(4);
    const low = fixture.nativeElement.querySelector('[data-tire="RL"]');
    expect(low.classList).toContain('tesla-tires__value--low');
    expect(low.textContent).toContain('2,3 bar');
    expect(fixture.nativeElement.querySelector('[data-tire="FL"]').classList).not.toContain('tesla-tires__value--low');
    expect(fixture.nativeElement.querySelector('.tesla-tires__car-image').getAttribute('src'))
      .toBe('assets/tesla/model3-top.png');
    const wheels = fixture.nativeElement.querySelectorAll('[data-wheel]');
    expect(wheels.length).toBe(1);
    expect(wheels[0].getAttribute('data-wheel')).toBe('RL');
  });

  it('loads the history only when opened and shows an empty hint', () => {
    create({ configured: true, frontLeft: 2.9, lowPressureBar: 2.6, lowTires: [] });
    expect(service.getHistory).not.toHaveBeenCalled();
    fixture.nativeElement.querySelector('.tesla-tires__btn').click();
    fixture.detectChanges();
    expect(service.getHistory).toHaveBeenCalledWith(30);
    expect(fixture.nativeElement.querySelector('.tesla-tires__empty')?.textContent).toContain('Noch kein Verlauf');
  });
});
