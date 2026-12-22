import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { DoorKeyService } from '../../services/door-key.service';
import { AdminDoorKeysComponent } from './admin-door-keys.component';

describe('AdminDoorKeysComponent', () => {
  const phone = { id: 3, name: 'iPhone', createdAt: '2026-12-22T15:00:00', lastUsedAt: null };

  function create(overrides: Partial<Record<keyof DoorKeyService, jasmine.Spy>> = {}) {
    const api = {
      getKeys: jasmine.createSpy().and.returnValue(of([phone])),
      createKey: jasmine.createSpy().and.returnValue(of({ info: phone, key: 'door_secret' })),
      deleteKey: jasmine.createSpy().and.returnValue(of(undefined)),
      ...overrides
    };
    TestBed.configureTestingModule({
      imports: [AdminDoorKeysComponent], providers: [{ provide: DoorKeyService, useValue: api }]
    });
    const fixture = TestBed.createComponent(AdminDoorKeysComponent);
    fixture.detectChanges();
    return { fixture, api, text: () => fixture.nativeElement.textContent as string };
  }

  it('shows the key with URL, header and steps once after creating it', () => {
    const { fixture, api, text } = create();
    expect(text()).not.toContain('Sofort ausführen');
    fixture.componentInstance.name = ' iPhone ';
    fixture.componentInstance.create();
    fixture.detectChanges();
    expect(api.createKey).toHaveBeenCalledWith('iPhone');
    expect(text()).toContain('door_secret');
    expect(text()).toContain('/api/v1/door-keys/open');
    expect(text()).toContain('X-Door-Key');
    expect(text()).toContain('Sofort ausführen');
  });

  it('shows why creating failed', () => {
    const { fixture, text } = create({
      createKey: jasmine.createSpy().and.returnValue(throwError(() => ({ error: { message: 'Name vergeben' } })))
    });
    fixture.componentInstance.name = 'iPhone';
    fixture.componentInstance.create();
    fixture.detectChanges();
    expect(text()).toContain('Name vergeben');
    expect(fixture.componentInstance.busy()).toBeFalse();
  });

  it('deletes only after confirmation', () => {
    const { fixture, api } = create();
    const confirmSpy = spyOn(window, 'confirm').and.returnValue(false);
    fixture.componentInstance.remove(phone);
    expect(api.deleteKey).not.toHaveBeenCalled();
    confirmSpy.and.returnValue(true);
    fixture.componentInstance.remove(phone);
    expect(api.deleteKey).toHaveBeenCalledWith(3);
  });
});
