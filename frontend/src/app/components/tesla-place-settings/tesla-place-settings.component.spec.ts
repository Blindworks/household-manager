import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaPlaceSettingsComponent } from './tesla-place-settings.component';
import { TeslaPlaceService } from '../../services/tesla-place.service';
import { TractiveService } from '../../services/tractive.service';

describe('TeslaPlaceSettingsComponent', () => {
  let fixture: ComponentFixture<TeslaPlaceSettingsComponent>;
  let component: TeslaPlaceSettingsComponent;
  let service: jasmine.SpyObj<TeslaPlaceService>;
  let tractive: jasmine.SpyObj<TractiveService>;

  const data = {
    places: [{ id: 3, name: 'Arbeit', latitude: 50.1, longitude: 8.7, radiusMeters: 200, pricePerKwh: 0.39 }],
    minRadiusMeters: 25, maxRadiusMeters: 10000, defaultRadiusMeters: 150, maxPrice: 2,
    minChargerPowerKw: 1, maxChargerPowerKw: 400
  };

  beforeEach(() => {
    service = jasmine.createSpyObj('TeslaPlaceService', ['list', 'create', 'update', 'delete']);
    service.list.and.returnValue(of(data));
    service.create.and.returnValue(of(data.places[0]));
    service.update.and.returnValue(of(data.places[0]));
    tractive = jasmine.createSpyObj('TractiveService', ['getHomeSettings']);
    TestBed.configureTestingModule({
      imports: [TeslaPlaceSettingsComponent],
      providers: [
        { provide: TeslaPlaceService, useValue: service },
        { provide: TractiveService, useValue: tractive }
      ]
    });
    fixture = TestBed.createComponent(TeslaPlaceSettingsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  afterEach(() => fixture.destroy());

  it('lists the places', () => {
    expect(fixture.nativeElement.textContent).toContain('Arbeit');
    expect(fixture.nativeElement.textContent).toContain('0,390 €/kWh');
  });

  it('needs a name and a position before saving', () => {
    expect(component.canSave).toBeFalse();
    component.name = 'Eltern';
    component.latitude = 50.2;
    component.longitude = 8.8;
    expect(component.canSave).toBeTrue();
    component.radius = 5;
    expect(component.canSave).toBeFalse();
  });

  it('creates a new place with the default radius when the field is empty', () => {
    component.name = ' Eltern ';
    component.latitude = 50.2;
    component.longitude = 8.8;
    component.radius = null;
    component.save();
    expect(service.create).toHaveBeenCalledWith(
      { name: 'Eltern', latitude: 50.2, longitude: 8.8, radiusMeters: null, pricePerKwh: null, chargerPowerKw: null });
  });

  it('updates the place being edited', () => {
    component.edit(data.places[0]);
    component.name = 'Büro';
    component.save();
    expect(service.update).toHaveBeenCalledWith(3, jasmine.objectContaining({ name: 'Büro', radiusMeters: 200 }));
  });

  it('takes over the dog tracker home', () => {
    tractive.getHomeSettings.and.returnValue(of({
      homeLatitude: 50.18, homeLongitude: 8.73, homeRadiusMeters: 100, homeArrivalRadiusMeters: 200,
      poweredOffAfterMinutes: 60, poweredOffMinBatteryPercent: 20, homeZoneName: 'Zuhause'
    }));
    component.takeHome();
    expect(component.latitude).toBe(50.18);
    expect(component.longitude).toBe(8.73);
    expect(component.name).toBe('Zuhause');
  });
});
