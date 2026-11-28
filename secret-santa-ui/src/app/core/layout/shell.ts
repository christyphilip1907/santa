import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../auth.service';

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header class="navbar">
      <a class="brand" [routerLink]="auth.homeUrl()">🎅 Secret Santa</a>
      <nav>
        @if (auth.isAdmin()) {
          <a routerLink="/admin/draw" routerLinkActive="active">Draw</a>
          <a routerLink="/admin/status" routerLinkActive="active">Status</a>
          <a routerLink="/admin/delegations" routerLinkActive="active">Delegations</a>
        }
        <a routerLink="/my-giftee" routerLinkActive="active">My Giftee</a>
        <a routerLink="/my-wishlist" routerLinkActive="active">My wishlist</a>
        <a routerLink="/my-delegation" routerLinkActive="active">Delegation</a>
      </nav>
      <div class="user">
        @if (auth.user(); as user) {
          <span title="{{ user.empCode }}">{{ user.name }}</span>
          @if (auth.isAdmin()) {
            <span class="badge">Admin</span>
          }
        }
        <button type="button" class="btn btn-light" (click)="auth.logout()">Log out</button>
      </div>
    </header>
    <main class="container">
      <router-outlet />
    </main>
  `,
})
export class Shell {
  protected readonly auth = inject(AuthService);
}
