import { TestBed, discardPeriodicTasks, fakeAsync, flushMicrotasks, tick } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { SwUpdate } from '@angular/service-worker';
import { DeploymentReloadService } from './deployment-reload.service';
import { buildSignature, runningBuildSignature } from '../shared/build-signature.util';

const page = (hash: string) =>
  `<link rel="stylesheet" href="styles-AAAAAAAA.css"><script src="main-${hash}.js" type="module"></script>`;

describe('buildSignature', () => {
  it('changes with the entry files', () => {
    expect(buildSignature(page('BBBBBBBB'))).toBe('main-BBBBBBBB.js styles-AAAAAAAA.css');
    expect(buildSignature(page('CCCCCCCC'))).not.toBe(buildSignature(page('BBBBBBBB')));
  });

  it('is null for the dev server and foreign pages', () => {
    expect(buildSignature('<script src="main.js"></script>')).toBeNull();
    expect(buildSignature('<h1>Sign in</h1>')).toBeNull();
  });

  it('reads the running build from the document, ignoring lazy chunks', () => {
    const doc = new DOMParser().parseFromString(
      `<link rel="modulepreload" href="chunk-DDDDDDDD.js">${page('BBBBBBBB')}`, 'text/html');
    expect(runningBuildSignature(doc)).toBe(buildSignature(page('BBBBBBBB')));
  });
});

describe('DeploymentReloadService', () => {
  const running = buildSignature(page('BBBBBBBB'))!;
  let service: DeploymentReloadService;
  let http: HttpTestingController;
  let router: { url: string };
  let sw: { isEnabled: boolean; checkForUpdate: jasmine.Spy };
  let reload: jasmine.Spy;

  beforeEach(() => {
    sessionStorage.removeItem('deploymentReload.last');
    router = { url: '/' };
    sw = { isEnabled: true, checkForUpdate: jasmine.createSpy().and.resolveTo(true) };
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(), provideHttpClientTesting(),
        { provide: Router, useValue: router },
        { provide: SwUpdate, useValue: sw }
      ]
    });
  });

  afterEach(() => sessionStorage.removeItem('deploymentReload.last'));

  function create(): void {
    service = TestBed.inject(DeploymentReloadService);
    http = TestBed.inject(HttpTestingController);
    reload = spyOn(service, 'reloadPage');
    spyOn(service, 'isServiceWorkerControlled').and.returnValue(false);
    tick(DeploymentReloadService.IDLE_MS);
  }

  function check(): void {
    service.check(running).catch(() => undefined);
    flushMicrotasks();
  }

  function answerIndex(hash: string): void {
    http.expectOne('/index.html').flush(page(hash));
    flushMicrotasks();
  }

  function answerBackend(): void {
    http.expectOne('/api/v1/auth/me').flush({});
    flushMicrotasks();
  }

  it('reloads once for a new build', fakeAsync(() => {
    create();
    check();
    answerIndex('CCCCCCCC');
    answerBackend();
    expect(reload).toHaveBeenCalledTimes(1);

    check();
    answerIndex('CCCCCCCC');
    http.expectNone('/api/v1/auth/me');
    expect(reload).toHaveBeenCalledTimes(1);
  }));

  it('does nothing while the build is unchanged', fakeAsync(() => {
    create();
    check();
    answerIndex('BBBBBBBB');
    http.expectNone('/api/v1/auth/me');
    expect(reload).not.toHaveBeenCalled();
  }));

  it('waits until the backend answers again', fakeAsync(() => {
    create();
    check();
    answerIndex('CCCCCCCC');
    http.expectOne('/api/v1/auth/me').flush(null, { status: 502, statusText: 'Bad Gateway' });
    flushMicrotasks();
    expect(reload).not.toHaveBeenCalled();

    check();
    answerIndex('CCCCCCCC');
    answerBackend();
    expect(reload).toHaveBeenCalledTimes(1);
  }));

  it('leaves pages with forms alone', fakeAsync(() => {
    create();
    router.url = '/admin/users';
    check();
    http.expectNone('/index.html');
    router.url = '/tablet/temperatures?x=1';
    check();
    answerIndex('BBBBBBBB');
    expect(reload).not.toHaveBeenCalled();
  }));

  it('lets a controlling service worker fetch the new build first', fakeAsync(() => {
    create();
    (service.isServiceWorkerControlled as jasmine.Spy).and.returnValue(true);
    let finish!: (updated: boolean) => void;
    sw.checkForUpdate.and.returnValue(new Promise<boolean>(resolve => (finish = resolve)));
    check();
    answerIndex('CCCCCCCC');
    answerBackend();
    expect(reload).not.toHaveBeenCalled();
    finish(true);
    flushMicrotasks();
    expect(reload).toHaveBeenCalledTimes(1);
  }));

  it('waits for two minutes without a touch and survives a failed check', fakeAsync(() => {
    const script = document.createElement('script');
    script.type = 'text/plain';
    script.setAttribute('src', 'main-BBBBBBBB.js');
    document.head.appendChild(script);
    create();
    service.start();
    script.remove();

    document.dispatchEvent(new Event('pointerdown'));
    tick(DeploymentReloadService.CHECK_INTERVAL_MS);
    http.expectNone('/index.html');

    tick(DeploymentReloadService.CHECK_INTERVAL_MS);
    http.expectOne('/index.html').error(new ProgressEvent('error'));
    flushMicrotasks();

    tick(DeploymentReloadService.CHECK_INTERVAL_MS);
    answerIndex('CCCCCCCC');
    answerBackend();
    expect(reload).toHaveBeenCalledTimes(1);
    discardPeriodicTasks();
  }));
});
