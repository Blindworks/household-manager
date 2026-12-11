import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService, NoServerResponseError } from '../../services/auth.service';
import { PageNavigationService } from '../../services/page-navigation.service';

/** Opens a full page outside the service worker so Cloudflare Access can sign in again. */
export const REAUTH_URL = '/api/v1/auth/reauth';
const REAUTH_ATTEMPT_KEY = 'login.reauthAttemptAt';
const REAUTH_RETRY_AFTER_MS = 60_000;

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss'
})
export class LoginComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly pageNavigation = inject(PageNavigationService);

  username = '';
  password = '';
  errorMessage: string | null = null;
  isLoading = false;

  /**
   * Holt vorab das XSRF-TOKEN-Cookie. Die Login-Route ist die einzige ohne
   * Guard — ohne diesen GET gaebe es vor dem Login-POST kein Cookie und
   * Spring lehnte ihn mit 403 ab.
   */
  ngOnInit(): void {
    this.auth.primeCsrfToken().subscribe();
  }

  submit(): void {
    if (!this.username || !this.password || this.isLoading) {
      return;
    }
    this.isLoading = true;
    this.errorMessage = null;
    this.auth.login({ username: this.username, password: this.password }).subscribe({
      next: user => {
        if (user.mustChangePassword) {
          this.router.navigate(['/change-password']);
          return;
        }
        const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl') ?? '/';
        this.router.navigateByUrl(returnUrl);
      },
      error: (e: Error) => {
        if (e instanceof NoServerResponseError && this.startReauth()) {
          this.errorMessage = 'Cloudflare-Anmeldung abgelaufen. Du wirst weitergeleitet …';
          return;
        }
        this.errorMessage = e.message;
        this.isLoading = false;
      }
    });
  }

  /**
   * Leaves the app for the reauth URL, at most once a minute: if the server is
   * really down (e.g. on the LAN), the user sees the error instead of a loop.
   */
  private startReauth(): boolean {
    const last = Number(sessionStorage.getItem(REAUTH_ATTEMPT_KEY) ?? 0);
    const now = Date.now();
    if (now - last < REAUTH_RETRY_AFTER_MS) {
      return false;
    }
    sessionStorage.setItem(REAUTH_ATTEMPT_KEY, String(now));
    this.pageNavigation.assign(REAUTH_URL);
    return true;
  }
}
