import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService, NoServerResponseError } from '../../services/auth.service';
import { PageNavigationService } from '../../services/page-navigation.service';

/** Opens a full page outside the service worker so Cloudflare Access can sign in again. */
export const REAUTH_URL = '/api/v1/auth/reauth';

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
  /** Set when the login got no answer: Cloudflare Access is blocking the request. */
  cloudflareSignInNeeded = false;

  /**
   * Holt vorab das XSRF-TOKEN-Cookie. Die Login-Route ist die einzige ohne
   * Guard — ohne diesen GET gaebe es vor dem Login-POST kein Cookie und
   * Spring lehnte ihn mit 403 ab.
   */
  ngOnInit(): void {
    this.auth.primeCsrfToken().subscribe(() => {
      if (!this.auth.serverReachable()) {
        this.showCloudflareSignIn();
      }
    });
  }

  submit(): void {
    if (!this.username || !this.password || this.isLoading) {
      return;
    }
    this.isLoading = true;
    this.errorMessage = null;
    this.cloudflareSignInNeeded = false;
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
        if (e instanceof NoServerResponseError) {
          this.showCloudflareSignIn();
        } else {
          this.errorMessage = e.message;
        }
        this.isLoading = false;
      }
    });
  }

  private showCloudflareSignIn(): void {
    this.cloudflareSignInNeeded = true;
    this.errorMessage = 'Cloudflare lässt die Anmeldung gerade nicht durch. Bitte zuerst bei Cloudflare anmelden.';
  }

  /**
   * Leaves the app for the reauth URL: Cloudflare Access asks for e-mail and
   * code there and then sends the browser back to the login page.
   */
  signInAtCloudflare(): void {
    this.pageNavigation.assign(REAUTH_URL);
  }
}
