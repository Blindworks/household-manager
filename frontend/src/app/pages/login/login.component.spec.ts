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
});
