import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { errorMessage } from '../../core/http-error';
import { ReceiverInfo } from '../../core/models';
import { WishlistTable } from '../../core/wishlist-table';
import { MeService } from '../../services/me.service';

@Component({
  selector: 'app-my-giftee',
  imports: [RouterLink, WishlistTable],
  template: `
    <h1>My Giftee</h1>
    <p class="muted">The person you are buying a gift for.</p>
    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }
    @if (info(); as r) {
      @if (r.assigned && r.receiver) {
        <div class="card receiver-card">
          <p class="muted">{{ r.eventName }} · you are the Secret Santa for</p>
          <h2 class="receiver-name">🎁 {{ r.receiver.name }}</h2>
          <p class="muted">
            {{ r.receiver.empCode }} · {{ r.receiver.email }} ·
            <span class="tag" [class.tag-remote]="r.receiver.group === 'REMOTE'">{{ r.receiver.group }}</span>
          </p>
        </div>

        <div class="card">
          <h2>Their wishlist</h2>
          <p class="muted small">Read only — only {{ r.receiver.name }} can change it.</p>
          @if (r.wishlist.length) {
            <app-wishlist-table [items]="r.wishlist" />
          } @else {
            <p class="muted">{{ r.receiver.name }} has not added anything to their wishlist yet. Check back later!</p>
          }
        </div>
      } @else {
        <div class="card empty">
          <p class="big">🎄 Not assigned yet</p>
          <p class="muted">{{ r.message }}</p>
          <p>Meanwhile, why not <a routerLink="/my-wishlist">add a few ideas to your wishlist</a>?</p>
        </div>
      }
    } @else if (!error()) {
      <p class="muted">Loading…</p>
    }
  `,
})
export class MyGifteePage {
  private readonly me = inject(MeService);

  protected readonly info = signal<ReceiverInfo | null>(null);
  protected readonly error = signal<string | null>(null);

  constructor() {
    this.me.receiver().subscribe({
      next: (r) => this.info.set(r),
      error: (err) => this.error.set(errorMessage(err)),
    });
  }
}
