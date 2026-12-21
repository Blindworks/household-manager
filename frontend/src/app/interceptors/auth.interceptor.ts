import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { AuthService } from '../services/auth.service';

/**
 * API calls skip the Angular service worker. Its fetch handler turns every
 * network failure into a synthetic "504 Gateway Timeout", so a request blocked
 * by Cloudflare Access looked like a server timeout and the login page never
 * offered the Cloudflare sign-in. Without the worker the failure stays status 0.
 */
export const NGSW_BYPASS_HEADER = 'ngsw-bypass';

/** Leitet bei abgelaufener Session (401) zur Login-Seite um. */
export const authInterceptor: HttpInterceptorFn = (original, next) => {
  const router = inject(Router);
  const auth = inject(AuthService);
  const req = original.url.startsWith('/api/')
    ? original.clone({ setHeaders: { [NGSW_BYPASS_HEADER]: 'true' } })
    : original;
  return next(req).pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401 && !req.url.includes('/v1/auth/')) {
        auth.clearUser();
        // Bei parallelen Requests koennen mehrere 401 kurz hintereinander eintreffen;
        // ohne diese Pruefung wuerde ein zweiter Handler die returnUrl mit '/login' ueberschreiben.
        if (!router.url.startsWith('/login')) {
          router.navigate(['/login'], { queryParams: { returnUrl: router.url } });
        }
      }
      return throwError(() => error);
    })
  );
};
