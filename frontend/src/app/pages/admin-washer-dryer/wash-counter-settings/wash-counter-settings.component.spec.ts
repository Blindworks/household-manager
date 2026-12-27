import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { WashCounterSettingsComponent } from './wash-counter-settings.component';
import { WasherDryerService } from '../../../services/washer-dryer.service';
import { WashCount } from '../../../models/washer-dryer.model';

describe('WashCounterSettingsComponent', () => {
  const count: WashCount = {
    washesSinceCleaning: 12, totalWashes: 12, threshold: 30, pushEnabled: true, lastCleanedAt: null
  };
  let api: jasmine.SpyObj<WasherDryerService>;
  let fixture: ComponentFixture<WashCounterSettingsComponent>;

  beforeEach(() => {
    api = jasmine.createSpyObj('WasherDryerService', ['getWashCount', 'saveWashCount', 'markDrumCleaned']);
    api.getWashCount.and.returnValue(of(count));
    api.saveWashCount.and.returnValue(of(count));
    api.markDrumCleaned.and.returnValue(of({ ...count, washesSinceCleaning: 0 }));
    TestBed.configureTestingModule({
      imports: [WashCounterSettingsComponent],
      providers: [{ provide: WasherDryerService, useValue: api }]
    });
    fixture = TestBed.createComponent(WashCounterSettingsComponent);
    fixture.detectChanges();
  });

  it('sends the count only when it was corrected', () => {
    fixture.componentInstance.form()!.threshold = 20;
    fixture.componentInstance.save();
    expect(api.saveWashCount).toHaveBeenCalledWith({ threshold: 20, pushEnabled: true });

    fixture.componentInstance.form()!.washesSinceCleaning = 25;
    fixture.componentInstance.save();
    expect(api.saveWashCount).toHaveBeenCalledWith({ threshold: 30, pushEnabled: true, washesSinceCleaning: 25 });
  });

  it('rejects an empty number without a request', () => {
    fixture.componentInstance.form()!.threshold = null;
    fixture.componentInstance.save();

    expect(api.saveWashCount).not.toHaveBeenCalled();
    expect(fixture.componentInstance.messageIsError()).toBeTrue();
  });

  it('starts again from zero after the cleaning', () => {
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button.ghost')!.click();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('0 von 30 Waschgängen');
  });
});
