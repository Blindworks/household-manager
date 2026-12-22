import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { VisionComponent } from './vision.component';

describe('VisionComponent', () => {
  let fixture: ComponentFixture<VisionComponent>;
  let httpMock: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [VisionComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(VisionComponent);
    httpMock = TestBed.inject(HttpTestingController);
  });

  function flushInitialRequests(loggedIn: boolean): void {
    fixture.detectChanges();
    httpMock.expectOne('/api/v1/vision/status').flush({
      sidecarReachable: true, loggedIn, cameraFound: true, cameraName: 'Haustuer', lastPollAt: null
    });
    httpMock.expectOne('/api/v1/vision/persons').flush([
      { id: 1, name: 'Benedikt', active: true, photoCount: 3 }
    ]);
    httpMock.expectOne(r => r.url.startsWith('/api/v1/vision/recognitions')).flush([]);
    fixture.detectChanges();
  }

  it('zeigt Personen mit Fotoanzahl', () => {
    flushInitialRequests(true);
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Benedikt');
    expect(text).toContain('3');
  });

  it('verweist auf Admin → Konten, wenn nicht angemeldet', () => {
    flushInitialRequests(false);
    const el = fixture.nativeElement as HTMLElement;
    const hint = el.querySelector('.vision__login-hint a') as HTMLAnchorElement;
    expect(hint.getAttribute('href')).toBe('/admin?tab=konten');
    expect(el.querySelector('input[type="password"]')).toBeFalsy();
  });

  it('benennt eine Person ueber die Inline-Bearbeitung um', () => {
    flushInitialRequests(true);
    const el = fixture.nativeElement as HTMLElement;

    (el.querySelector('.vision__rename') as HTMLButtonElement).click();
    fixture.detectChanges();
    const input = el.querySelector('.vision__rename-input') as HTMLInputElement;
    expect(input).toBeTruthy();
    input.value = 'Benedikt L.';
    input.dispatchEvent(new Event('input'));
    (el.querySelector('.vision__rename-save') as HTMLButtonElement).click();

    const update = httpMock.expectOne('/api/v1/vision/persons/1');
    expect(update.request.method).toBe('PUT');
    expect(update.request.body).toEqual({ name: 'Benedikt L.', active: true });
    update.flush({ id: 1, name: 'Benedikt L.', active: true, photoCount: 3 });
    httpMock.expectOne('/api/v1/vision/persons')
      .flush([{ id: 1, name: 'Benedikt L.', active: true, photoCount: 3 }]);
    fixture.detectChanges();

    expect(el.textContent).toContain('Benedikt L.');
    expect(el.querySelector('.vision__rename-input')).toBeFalsy();
  });

  it('schaltet eine Person auf inaktiv und markiert sie in der Liste', () => {
    flushInitialRequests(true);
    const el = fixture.nativeElement as HTMLElement;

    (el.querySelector('.vision__toggle-active') as HTMLButtonElement).click();

    const update = httpMock.expectOne('/api/v1/vision/persons/1');
    expect(update.request.method).toBe('PUT');
    expect(update.request.body).toEqual({ name: 'Benedikt', active: false });
    update.flush({ id: 1, name: 'Benedikt', active: false, photoCount: 3 });
    httpMock.expectOne('/api/v1/vision/persons')
      .flush([{ id: 1, name: 'Benedikt', active: false, photoCount: 3 }]);
    fixture.detectChanges();

    expect(el.querySelector('.vision__person--inactive')).toBeTruthy();
    expect(el.textContent).toContain('inaktiv');
    expect(el.querySelector('.vision__toggle-active')?.textContent?.trim()).toBe('Aktivieren');
  });

  it('zeigt eine Fehlermeldung, wenn das Anlegen einer Person fehlschlaegt', () => {
    flushInitialRequests(true);
    const el = fixture.nativeElement as HTMLElement;
    const nameInput = el.querySelector('.vision__new-person input') as HTMLInputElement;
    nameInput.value = 'Benedikt';
    nameInput.dispatchEvent(new Event('input'));

    (el.querySelector('.vision__new-person button') as HTMLButtonElement).click();
    httpMock.expectOne('/api/v1/vision/persons')
      .flush({ message: 'Name ist bereits vergeben.' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();

    expect(el.querySelector('.vision__error')?.textContent).toContain('Name ist bereits vergeben.');
  });

  it('meldet einen fehlgeschlagenen Personen-Ladevorgang im Abschnitt statt im Aktions-Banner', () => {
    fixture.detectChanges();
    httpMock.expectOne('/api/v1/vision/status').flush({
      sidecarReachable: true, loggedIn: true, cameraFound: true, cameraName: 'Haustuer', lastPollAt: null
    });
    httpMock.expectOne('/api/v1/vision/persons')
      .flush({ message: 'Personen konnten nicht geladen werden.' },
             { status: 500, statusText: 'Server Error' });
    httpMock.expectOne(r => r.url.startsWith('/api/v1/vision/recognitions')).flush([]);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Personen konnten nicht geladen werden.');
    expect(el.querySelector('.vision__error')).toBeFalsy();
  });

  const recognition = {
    id: 7, recognizedAt: '2026-12-21T16:10:12', personId: null, personName: null,
    confidence: null, unknownFaces: 1, thumbnailBase64: 'AAAA'
  };

  function openImage(): HTMLElement {
    flushInitialRequests(true);
    fixture.componentInstance.recognitions = [recognition];
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    (el.querySelector('.vision__thumb') as HTMLButtonElement).click();
    fixture.detectChanges();
    return el;
  }

  it('opens the large picture in a dialog and closes it again', () => {
    const el = openImage();
    expect(el.querySelector('.vision__dialog img')?.getAttribute('src')).toBe('/api/v1/vision/recognitions/7/image');
    expect(el.querySelector('.vision__dialog')?.textContent).toContain('21.12.2026 16:10');

    (el.querySelector('.vision__dialog-close') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.querySelector('.vision__dialog')).toBeNull();
  });

  it('shows the small picture when there is no large one', () => {
    const el = openImage();
    fixture.componentInstance.showThumbnailInstead();
    fixture.detectChanges();
    expect(el.querySelector('.vision__dialog img')?.getAttribute('src')).toBe('data:image/jpeg;base64,AAAA');
    expect(el.querySelector('.vision__dialog')?.textContent).toContain('nur das kleine Bild');
  });

  it('refreshes the recognitions while the page stays open', () => {
    jasmine.clock().install();
    try {
      flushInitialRequests(true);
      jasmine.clock().tick(60_000);
      httpMock.expectOne('/api/v1/vision/status');
      httpMock.expectOne(r => r.url.startsWith('/api/v1/vision/recognitions')).flush([recognition]);
      fixture.detectChanges();
      expect((fixture.nativeElement as HTMLElement).textContent).toContain('21.12.2026 16:10');
    } finally {
      fixture.destroy();
      jasmine.clock().uninstall();
    }
  });
});
