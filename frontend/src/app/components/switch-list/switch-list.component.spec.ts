import { TestBed } from '@angular/core/testing';
import { SwitchListComponent } from './switch-list.component';
import { SwitchEntity } from '../../models/switch.model';

describe('SwitchListComponent', () => {
  const entity = (overrides: Partial<SwitchEntity> = {}): SwitchEntity => ({
    entityId: 'switch.kasa_abc',
    domain: 'SWITCH',
    source: 'KASA',
    displayName: 'Stehlampe',
    state: 'on',
    available: true,
    icon: 'toggle_on',
    confirmRequired: false,
    toggleCount: 3,
    lastToggledAt: null,
    ...overrides
  });

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SwitchListComponent]
    }).compileComponents();
  });

  function render(switches: SwitchEntity[], pendingIds = new Set<string>()) {
    const fixture = TestBed.createComponent(SwitchListComponent);
    fixture.componentRef.setInput('switches', switches);
    fixture.componentRef.setInput('pendingIds', pendingIds);
    fixture.detectChanges();
    return fixture;
  }

  it('zeigt jeden Schalter mit Namen an', () => {
    const fixture = render([entity(), entity({ entityId: 'switch.kasa_x', displayName: 'Ventilator' })]);

    const text = (fixture.nativeElement as HTMLElement).textContent;
    expect(text).toContain('Stehlampe');
    expect(text).toContain('Ventilator');
  });

  it('beschriftet den Zustand', () => {
    const fixture = render([entity({ state: 'on' })]);

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('An');
  });

  it('zeigt nicht verfuegbare Schalter als solche', () => {
    const fixture = render([entity({ state: 'unavailable', available: false })]);

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Nicht verfügbar');
  });

  it('emittiert den Schalter beim Klick', () => {
    const fixture = render([entity()]);
    const emitted: SwitchEntity[] = [];
    fixture.componentInstance.toggled.subscribe(item => emitted.push(item));

    const button = (fixture.nativeElement as HTMLElement).querySelector('button')!;
    button.click();

    expect(emitted.length).toBe(1);
    expect(emitted[0].entityId).toBe('switch.kasa_abc');
  });

  it('deaktiviert Zeilen mit laufendem Schaltbefehl', () => {
    const fixture = render([entity()], new Set(['switch.kasa_abc']));

    const button = (fixture.nativeElement as HTMLElement).querySelector('button')!;
    expect(button.disabled).toBeTrue();
  });

  it('zeigt bei leerer Liste nichts an', () => {
    const fixture = render([]);

    expect((fixture.nativeElement as HTMLElement).querySelectorAll('button').length).toBe(0);
  });

  it('setzt die Variant-Klasse fuer den Dialog', () => {
    const fixture = render([entity()]);
    fixture.componentRef.setInput('variant', 'dialog');
    fixture.detectChanges();

    const list = (fixture.nativeElement as HTMLElement).querySelector('.switch-list')!;
    expect(list.classList).toContain('switch-list--dialog');
  });

  it('ordnet die Schalter im Grid-Layout dreispaltig an', () => {
    const fixture = render([entity()]);
    fixture.componentRef.setInput('layout', 'grid');
    fixture.detectChanges();

    const list = (fixture.nativeElement as HTMLElement).querySelector('.switch-list')!;
    expect(list.classList).toContain('switch-list--grid');
    expect(getComputedStyle(list).gridTemplateColumns.split(' ').length).toBe(3);
  });

  it('bleibt ohne Layout-Angabe eine einspaltige Liste', () => {
    const fixture = render([entity()]);

    const list = (fixture.nativeElement as HTMLElement).querySelector('.switch-list')!;
    expect(list.classList).not.toContain('switch-list--grid');
  });

  it('spiegelt den Zustand in aria-pressed', () => {
    const fixture = render([entity({ state: 'off' })]);

    const button = (fixture.nativeElement as HTMLElement).querySelector('button')!;
    expect(button.getAttribute('aria-pressed')).toBe('false');
  });

  it('zeigt die leistung eines eingeschalteten schalters an', () => {
    const fixture = render([entity({ powerWatts: 1240.5 })]);

    const power = (fixture.nativeElement as HTMLElement).querySelector('.switch-list__power');
    expect(power?.textContent).toContain('1.241 W');
  });

  it('zeigt ohne messwert keine leistung an', () => {
    const fixture = render([entity()]);

    expect((fixture.nativeElement as HTMLElement).querySelector('.switch-list__power')).toBeNull();
  });

  it('zeigt bei ausgeschaltetem schalter keine leistung an', () => {
    const fixture = render([entity({ state: 'off', powerWatts: 3 })]);

    expect((fixture.nativeElement as HTMLElement).querySelector('.switch-list__power')).toBeNull();
  });

  it('kennzeichnet lampen und zeigt ein passendes symbol', () => {
    const fixture = render([entity({ displayName: 'Stehlampe' }), entity({ entityId: 'switch.x', displayName: 'Fernseher' })]);

    const rows = (fixture.nativeElement as HTMLElement).querySelectorAll('.switch-list__row');
    expect(rows[0].classList).toContain('switch-list__row--lamp');
    expect(rows[0].querySelector('.switch-list__icon')?.textContent).toBe('floor_lamp');
    expect(rows[1].classList).not.toContain('switch-list__row--lamp');
    expect(rows[1].querySelector('.switch-list__icon')?.textContent).toBe('tv');
  });

  it('zeigt ohne freigabe keine kachel-auswahl', () => {
    const fixture = render([entity()]);

    expect((fixture.nativeElement as HTMLElement).querySelector('.switch-list__tile-rule')).toBeNull();
  });

  it('zeigt die kachel-regel des schalters und meldet eine aenderung', () => {
    const fixture = TestBed.createComponent(SwitchListComponent);
    fixture.componentRef.setInput('switches', [entity({ tileVisibility: 'NEVER' })]);
    fixture.componentRef.setInput('tileVisibilityEditable', true);
    fixture.detectChanges();
    const changes: unknown[] = [];
    fixture.componentInstance.tileVisibilityChanged.subscribe(change => changes.push(change));

    const select = (fixture.nativeElement as HTMLElement).querySelector('select') as HTMLSelectElement;
    expect(select.value).toBe('NEVER');
    select.value = 'ALWAYS';
    select.dispatchEvent(new Event('change'));

    expect(changes).toEqual([{ entity: jasmine.objectContaining({ entityId: 'switch.kasa_abc' }), visibility: 'ALWAYS' }]);
  });
});
