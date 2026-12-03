import { Component, Input } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TeslaVehicleViewsComponent } from './tesla-vehicle-views.component';
import { TeslaClimateComponent } from '../tesla-climate/tesla-climate.component';
import { TeslaOpeningsComponent } from '../tesla-openings/tesla-openings.component';
import { TeslaTiresComponent } from '../tesla-tires/tesla-tires.component';

@Component({ selector: 'app-tesla-climate', standalone: true, template: '<p class="stub">climate</p>' })
class ClimateStub {
  @Input() embedded = false;
  climate: object | undefined = {};
  updatedLabel: string | null = 'Stand 08:42';
}

@Component({ selector: 'app-tesla-openings', standalone: true, template: '<p class="stub">openings</p>' })
class OpeningsStub {
  @Input() embedded = false;
  vehicle: object | undefined = {};
  updatedLabel: string | null = 'Stand 08:40';
}

@Component({ selector: 'app-tesla-tires', standalone: true, template: '<p class="stub">tires</p>' })
class TiresStub {
  @Input() embedded = false;
  visible = true;
  anyLow = false;
  updatedLabel: string | null = 'Gemessen 30.11. 20:42';
}

describe('TeslaVehicleViewsComponent', () => {
  let fixture: ComponentFixture<TeslaVehicleViewsComponent>;

  beforeEach(() => {
    localStorage.removeItem('tesla.vehicleView');
    TestBed.overrideComponent(TeslaVehicleViewsComponent, {
      remove: { imports: [TeslaClimateComponent, TeslaOpeningsComponent, TeslaTiresComponent] },
      add: { imports: [ClimateStub, OpeningsStub, TiresStub] }
    });
    fixture = TestBed.createComponent(TeslaVehicleViewsComponent);
  });

  afterEach(() => localStorage.removeItem('tesla.vehicleView'));

  const el = (): HTMLElement => fixture.nativeElement;
  const tabs = (): string[] =>
    Array.from(el().querySelectorAll<HTMLElement>('.tesla-vehicle-views__tab')).map(t => t.dataset['view'] ?? '');
  const visiblePanel = (): string | undefined =>
    Array.from(el().querySelectorAll('.tesla-vehicle-views__panel'))
      .find(p => !p.classList.contains('tesla-vehicle-views__panel--hidden'))
      ?.querySelector('.stub')?.textContent ?? undefined;
  const stamp = (): string | undefined => el().querySelector('.tesla-vehicle-views__stamp')?.textContent ?? undefined;

  it('shows climate first with its stamp and all three tabs', () => {
    fixture.detectChanges();
    expect(tabs()).toEqual(['climate', 'openings', 'tires']);
    expect(visiblePanel()).toBe('climate');
    expect(stamp()).toBe('Stand 08:42');
  });

  it('switches the view and the stamp on a tab click and remembers it', () => {
    fixture.detectChanges();
    el().querySelector<HTMLButtonElement>('[data-view="tires"]')!.click();
    fixture.detectChanges();
    expect(visiblePanel()).toBe('tires');
    expect(stamp()).toBe('Gemessen 30.11. 20:42');
    expect(localStorage.getItem('tesla.vehicleView')).toBe('tires');
  });

  it('embeds all three panels without their own frame', () => {
    fixture.detectChanges();
    const embedded = [ClimateStub, OpeningsStub, TiresStub]
      .map(stub => fixture.debugElement.query(d => d.componentInstance instanceof stub).componentInstance.embedded);
    expect(embedded).toEqual([true, true, true]);
  });

  it('leaves out a tab without data and falls back to the next view', () => {
    localStorage.setItem('tesla.vehicleView', 'climate');
    fixture = TestBed.createComponent(TeslaVehicleViewsComponent);
    fixture.detectChanges();
    const climate = fixture.debugElement.query(d => d.componentInstance instanceof ClimateStub).componentInstance;
    climate.climate = undefined;
    fixture.detectChanges();
    expect(tabs()).toEqual(['openings', 'tires']);
    expect(visiblePanel()).toBe('openings');
  });

  it('marks the tire tab while a tire is low', () => {
    fixture.detectChanges();
    const tires = fixture.debugElement.query(d => d.componentInstance instanceof TiresStub).componentInstance;
    tires.anyLow = true;
    fixture.detectChanges();
    expect(el().querySelector('[data-view="tires"] .tesla-vehicle-views__alert')).not.toBeNull();
  });
});
