import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaAlertSettingsComponent } from './tesla-alert-settings.component';
import { TeslaAlertService } from '../../services/tesla-alert.service';
import { TeslaAlertRule, TeslaAlertSettings } from '../../models/tesla-alert.model';

function rule(overrides: Partial<TeslaAlertRule>): TeslaAlertRule {
  return {
    type: 'BATTERY_BELOW', group: 'CHARGING', label: 'Akku unter', enabled: false,
    thresholdUnit: '%', threshold: 20, thresholdMin: 5, thresholdMax: 95, thresholdStep: 5,
    optionLabel: null, option: null, hasTime: false, time: null,
    maintenance: false, maintenanceByKm: false, lastDoneDate: null, lastDoneKm: null,
    ...overrides
  };
}

describe('TeslaAlertSettingsComponent', () => {
  let fixture: ComponentFixture<TeslaAlertSettingsComponent>;
  let component: TeslaAlertSettingsComponent;
  let api: jasmine.SpyObj<TeslaAlertService>;
  const settings: TeslaAlertSettings = {
    pushEnabled: true, telegramEnabled: false, lastOdometerKm: 12345.6,
    rules: [
      rule({}),
      rule({ type: 'TIRE_ROTATION', group: 'MAINTENANCE', label: 'Reifen tauschen',
        thresholdUnit: 'km', maintenance: true, maintenanceByKm: true })
    ]
  };

  beforeEach(() => {
    api = jasmine.createSpyObj<TeslaAlertService>('TeslaAlertService', ['get', 'save', 'sendTest']);
    api.get.and.returnValue(of(structuredClone(settings)));
    api.save.and.callFake(s => of(s));
    TestBed.configureTestingModule({
      imports: [TeslaAlertSettingsComponent],
      providers: [{ provide: TeslaAlertService, useValue: api }]
    });
    fixture = TestBed.createComponent(TeslaAlertSettingsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('groups rules into sections and skips empty groups', () => {
    expect(component.sections.map(s => s.title)).toEqual(['Laden', 'Wartung']);
  });

  it('marks a km-based maintenance item done with today and the rounded odometer', () => {
    const tires = component.sections[1].rules[0];
    component.markDone(tires);
    expect(tires.lastDoneKm).toBe(12346);
    expect(tires.lastDoneDate).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it('saves the current settings', () => {
    component.save();
    expect(api.save).toHaveBeenCalled();
    expect(component.messageType()).toBe('success');
  });
});
