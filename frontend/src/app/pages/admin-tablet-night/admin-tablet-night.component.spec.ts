import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TabletNightService } from '../../services/tablet-night.service';
import { AdminTabletNightComponent } from './admin-tablet-night.component';

describe('AdminTabletNightComponent', () => {
  const settings = { enabled: true, from: '20:00', to: '07:00', brightnessPercent: 10 };

  function create(saveSettings = jasmine.createSpy().and.callFake((value: unknown) => of(value))) {
    const api = { getSettings: () => of(settings), saveSettings };
    TestBed.configureTestingModule({
      imports: [AdminTabletNightComponent], providers: [{ provide: TabletNightService, useValue: api }]
    });
    const fixture = TestBed.createComponent(AdminTabletNightComponent);
    fixture.detectChanges();
    return { fixture, saveSettings, text: () => fixture.nativeElement.textContent as string };
  }

  it('saves the edited settings', () => {
    const { fixture, saveSettings, text } = create();
    fixture.componentInstance.settings()!.from = '21:30';
    fixture.componentInstance.save();
    fixture.detectChanges();
    expect(saveSettings).toHaveBeenCalledWith({ ...settings, from: '21:30' });
    expect(text()).toContain('Gespeichert.');
  });

  it('shows why saving was refused', () => {
    const { fixture, text } = create(jasmine.createSpy().and.returnValue(
      throwError(() => ({ error: { message: 'Beginn und Ende dürfen nicht gleich sein.' } }))));
    fixture.componentInstance.save();
    fixture.detectChanges();
    expect(text()).toContain('Beginn und Ende dürfen nicht gleich sein.');
  });
});
