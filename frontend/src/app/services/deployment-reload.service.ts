import { DOCUMENT } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { SwUpdate } from '@angular/service-worker';
import { Subscription, catchError, exhaustMap, firstValueFrom, from, of, timer } from 'rxjs';
import { buildSignature, runningBuildSignature } from '../shared/build-signature.util';
import { NGSW_BYPASS_HEADER } from '../interceptors/auth.interceptor';

/**
 * Reloads an open dashboard after a new frontend was deployed, so the wall
 * tablet never has to be reloaded by hand. Compares the build running in this
 * document with the index.html on the server, which also works without a
 * service worker (the tablet may use plain http).
 */
@Injectable({ providedIn: 'root' })
export class DeploymentReloadService {
  static readonly CHECK_INTERVAL_MS = 60_000;
  /** Nobody is torn out of a dialog: reload only after this long without a touch. */
  static readonly IDLE_MS = 2 * 60_000;
  /** Reload at most once per build within this time, so a stale cache cannot cause a loop. */
  static readonly RETRY_SAME_BUILD_MS = 60 * 60_000;
  private static readonly SERVICE_WORKER_TIMEOUT_MS = 60_000;
  private static readonly STORAGE_KEY = 'deploymentReload.last';

  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);
  private readonly swUpdate = inject(SwUpdate);

  private lastInteractionAt = Date.now();
  private subscription?: Subscription;

  start(): void {
    const running = runningBuildSignature(this.document);
    if (!running || this.subscription) {
      return;
    }
    for (const type of ['pointerdown', 'keydown', 'wheel']) {
      this.document.addEventListener(type, () => (this.lastInteractionAt = Date.now()),
        { capture: true, passive: true });
    }
    this.subscription = timer(DeploymentReloadService.CHECK_INTERVAL_MS, DeploymentReloadService.CHECK_INTERVAL_MS)
      .pipe(exhaustMap(() => from(this.check(running)).pipe(catchError(() => of(undefined)))))
      .subscribe();
  }

  /** One check; rejects while the server is unreachable (e.g. mid-deployment), the next tick tries again. */
  async check(running: string): Promise<void> {
    if (!this.mayReload()) {
      return;
    }
    const html = await firstValueFrom(this.http.get('/index.html', {
      responseType: 'text',
      headers: { [NGSW_BYPASS_HEADER]: 'true', 'Cache-Control': 'no-cache' }
    }));
    const deployed = buildSignature(html);
    if (!deployed || deployed === running || this.recentlyReloadedFor(deployed)) {
      return;
    }
    // The backend usually restarts in the same deployment. Reloading before it
    // answers would strand the tablet on the login page.
    await firstValueFrom(this.http.get('/api/v1/auth/me'));
    await this.updateServiceWorker();
    if (this.mayReload() && this.remember(deployed)) {
      this.reloadPage();
    }
  }

  /** Own method so tests can stub the hard reload. */
  reloadPage(): void {
    this.document.defaultView?.location.reload();
  }

  /** Whether a service worker answers this page's requests; own method for tests. */
  isServiceWorkerControlled(): boolean {
    return this.swUpdate.isEnabled && !!this.document.defaultView?.navigator.serviceWorker?.controller;
  }

  /** Only the dashboard and the tablet views; other pages may hold half-filled forms. */
  private mayReload(): boolean {
    const path = this.router.url.split(/[?#]/)[0];
    return (path === '/' || path.startsWith('/tablet/'))
      && Date.now() - this.lastInteractionAt >= DeploymentReloadService.IDLE_MS;
  }

  /** A controlling service worker would serve the old build again, so it has to fetch the new one first. */
  private async updateServiceWorker(): Promise<void> {
    if (!this.isServiceWorkerControlled()) {
      return;
    }
    let timeout: ReturnType<typeof setTimeout> | undefined;
    try {
      await Promise.race([
        this.swUpdate.checkForUpdate(),
        new Promise((_, reject) => {
          timeout = setTimeout(() => reject(new Error('Service worker update timed out')),
            DeploymentReloadService.SERVICE_WORKER_TIMEOUT_MS);
        })
      ]);
    } finally {
      clearTimeout(timeout);
    }
  }

  private recentlyReloadedFor(build: string): boolean {
    try {
      const last = JSON.parse(sessionStorage.getItem(DeploymentReloadService.STORAGE_KEY) ?? 'null');
      return last?.build === build && Date.now() - last.at < DeploymentReloadService.RETRY_SAME_BUILD_MS;
    } catch {
      return false;
    }
  }

  /** False when the guard cannot be stored: without it a stale cache could reload forever. */
  private remember(build: string): boolean {
    try {
      sessionStorage.setItem(DeploymentReloadService.STORAGE_KEY, JSON.stringify({ build, at: Date.now() }));
      return true;
    } catch {
      return false;
    }
  }
}
