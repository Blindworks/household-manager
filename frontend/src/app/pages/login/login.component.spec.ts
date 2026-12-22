import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { LoginComponent, REAUTH_URL } from './login.component';
import { PageNavigationService } from '../../services/page-navigation.service';

describe('LoginComponent', () => {
  let httpMock: HttpTestingController;
  let navigation: jasmine.SpyObj<PageNavigationService>;

  beforeEach(() => {
    navigation = jasmine.createSpyObj<PageNavigationService>('PageNavigationService', ['assign']);
    TestBed.configureTestingModule({
      imports: [LoginComponent],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]),
        { provide: PageNavigationService, useValue: navigation }]
    });
    httpMock = TestBed.inject(HttpTestingController);
  });

  function submitWith(status: number) {
    const fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();
    httpMock.expectOne('/api/v1/auth/me').flush('', { status: 401, statusText: 'Unauthorized' });
    const component = fixture.componentInstance;
    component.username = 'Benedikt';
    component.password = 'secret';
    component.submit();
    const req = httpMock.expectOne('/api/v1/auth/login');
    if (status === 0) {
      req.error(new ProgressEvent('error'), { status: 0, statusText: '' });
    } else if (status === -504) {
      // the service worker's synthetic answer when its own fetch fails
      req.flush(null, { status: 504, statusText: 'Gateway Timeout' });
    } else {
      req.flush({}, { status, statusText: 'x' });
    }
    return component;
  }

  it('zeigt ohne Serverantwort den Cloudflare-Knopf statt weiterzuleiten', () => {
    const component = submitWith(0);
    expect(navigation.assign).not.toHaveBeenCalled();
    expect(component.cloudflareSignInNeeded).toBeTrue();
    expect(component.errorMessage).toContain('Cloudflare');
    expect(component.isLoading).toBeFalse();
  });

  it('leitet beim Tipp auf den Knopf zur Cloudflare-Anmeldung', () => {
    const component = submitWith(0);
    component.signInAtCloudflare();
    expect(navigation.assign).toHaveBeenCalledOnceWith(REAUTH_URL);
  });

  it('zeigt bei falschem Passwort die Meldung ohne Weiterleitung', () => {
    const component = submitWith(401);
    expect(navigation.assign).not.toHaveBeenCalled();
    expect(component.errorMessage).toBe('Benutzername oder Passwort falsch.');
    expect(component.cloudflareSignInNeeded).toBeFalse();
  });

  afterEach(() => httpMock.verify());

  it('holt beim Oeffnen das XSRF-Cookie ueber einen GET', () => {
    // Die Login-Route laeuft ohne Guard — ohne diesen GET gibt es vor dem
    // Login-POST kein XSRF-Cookie und Spring antwortet mit 403
    const fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();

    const req = httpMock.expectOne('/api/v1/auth/me');
    expect(req.request.method).toBe('GET');
    req.flush('nicht angemeldet', { status: 401, statusText: 'Unauthorized' });
  });

  it('zeigt bei der 504-Ersatzantwort des Service Workers den Cloudflare-Knopf', () => {
    const component = submitWith(-504);
    expect(component.cloudflareSignInNeeded).toBeTrue();
    expect(component.errorMessage).toContain('Cloudflare');
  });

  it('meldet einen echten 504 mit Inhalt weiter als Serverfehler', () => {
    const fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();
    httpMock.expectOne('/api/v1/auth/me').flush('', { status: 401, statusText: 'Unauthorized' });
    const component = fixture.componentInstance;
    component.username = 'Benedikt';
    component.password = 'secret';
    component.submit();
    httpMock.expectOne('/api/v1/auth/login').flush('<html>504</html>', { status: 504, statusText: 'Gateway Timeout' });
    expect(component.cloudflareSignInNeeded).toBeFalse();
    expect(component.errorMessage).toBe('Anmeldung fehlgeschlagen (HTTP 504).');
  });

  it('zeigt den Cloudflare-Knopf schon beim Oeffnen, wenn der Server nicht antwortet', () => {
    const fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();
    httpMock.expectOne('/api/v1/auth/me').error(new ProgressEvent('error'), { status: 0, statusText: '' });
    fixture.detectChanges();
    expect(fixture.componentInstance.cloudflareSignInNeeded).toBeTrue();
    expect(fixture.nativeElement.querySelector('.login__cloudflare')).not.toBeNull();
  });

  it('zeigt beim Oeffnen keinen Knopf, wenn der Server mit 401 antwortet', () => {
    const fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();
    httpMock.expectOne('/api/v1/auth/me').flush('', { status: 401, statusText: 'Unauthorized' });
    expect(fixture.componentInstance.cloudflareSignInNeeded).toBeFalse();
  });

  it('zeigt nach zu vielen Fehlversuchen die Sperrmeldung des Servers', () => {
    const fixture = TestBed.createComponent(LoginComponent);
    fixture.detectChanges();
    httpMock.expectOne('/api/v1/auth/me').flush('', { status: 401, statusText: 'Unauthorized' });
    const component = fixture.componentInstance;
    component.username = 'sabine';
    component.password = 'x';
    component.submit();
    httpMock.expectOne('/api/v1/auth/login').flush(
      { message: 'Zu viele Fehlversuche. Bitte in 15 Minuten erneut versuchen.' },
      { status: 429, statusText: 'Too Many Requests' });
    expect(component.errorMessage).toBe('Zu viele Fehlversuche. Bitte in 15 Minuten erneut versuchen.');
    expect(component.cloudflareSignInNeeded).toBeFalse();
  });
});
