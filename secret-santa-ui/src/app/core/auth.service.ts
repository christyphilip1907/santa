import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, map, tap } from 'rxjs';
import { LoginResponse, Session, User } from './models';

const STORAGE_KEY = 'santa.session';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly session = signal<Session | null>(this.restore());

  readonly user = computed<User | null>(() => this.session()?.user ?? null);
  readonly isAdmin = computed(() => this.user()?.role === 'ADMIN');

  login(empCode: string, password: string): Observable<User> {
    return this.http.post<LoginResponse>('/api/auth/login', { empCode, password }).pipe(
      tap((res) => {
        const session: Session = { token: res.token, expiresAt: res.expiresAt, user: res.user };
        localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
        this.session.set(session);
      }),
      map((res) => res.user),
    );
  }

  logout(): void {
    this.clear();
    void this.router.navigate(['/login']);
  }

  /** Returns the token if the session is still valid; clears an expired session. */
  token(): string | null {
    const session = this.session();
    if (!session) {
      return null;
    }
    if (AuthService.isExpired(session)) {
      this.clear();
      return null;
    }
    return session.token;
  }

  isLoggedIn(): boolean {
    return this.token() !== null;
  }

  homeUrl(): string {
    return this.isAdmin() ? '/admin/draw' : '/my-giftee';
  }

  private clear(): void {
    localStorage.removeItem(STORAGE_KEY);
    this.session.set(null);
  }

  private restore(): Session | null {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) {
        return null;
      }
      const session = JSON.parse(raw) as Session;
      if (!session?.token || !session.user || AuthService.isExpired(session)) {
        localStorage.removeItem(STORAGE_KEY);
        return null;
      }
      return session;
    } catch {
      localStorage.removeItem(STORAGE_KEY);
      return null;
    }
  }

  private static isExpired(session: Session): boolean {
    const expires = Date.parse(session.expiresAt);
    return Number.isNaN(expires) || expires <= Date.now();
  }
}
