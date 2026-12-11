import { Injectable } from '@angular/core';

/** Full-page navigation outside the Angular router (bypasses the service worker for /api/ URLs). */
@Injectable({ providedIn: 'root' })
export class PageNavigationService {
  assign(url: string): void {
    window.location.assign(url);
  }
}
