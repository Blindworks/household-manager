import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TeslaPanelHeaderComponent } from './tesla-panel-header.component';

describe('TeslaPanelHeaderComponent', () => {
  let fixture: ComponentFixture<TeslaPanelHeaderComponent>;

  beforeEach(() => {
    fixture = TestBed.createComponent(TeslaPanelHeaderComponent);
    fixture.componentRef.setInput('icon', 'tire_repair');
    fixture.componentRef.setInput('heading', 'Reifendruck');
  });

  it('shows icon, title and the last update', () => {
    fixture.componentRef.setInput('stamp', 'Stand 08:12');
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.tesla-panel-header__title')?.textContent).toContain('Reifendruck');
    expect(el.querySelector('.material-symbols-outlined')?.textContent).toBe('tire_repair');
    expect(el.querySelector('.tesla-panel-header__stamp')?.textContent).toBe('Stand 08:12');
  });

  it('leaves out the stamp without a time', () => {
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.tesla-panel-header__stamp')).toBeNull();
  });
});
