import { Component, input } from '@angular/core';
import { WishlistItem } from './models';

export function isLink(value: string | null): boolean {
  return !!value && /^https?:\/\/\S+$/i.test(value.trim());
}

/** Category labels for display, with the free-text "Other" value shown as "Other: …". */
export function categoryLabels(item: Pick<WishlistItem, 'categories' | 'otherCategory'>): string[] {
  return item.categories.map((c) => (c === 'Other' && item.otherCategory ? `Other: ${item.otherCategory}` : c));
}

/** Displays a single preference cell; values that are web links become clickable. */
@Component({
  selector: 'app-pref',
  template: `
    @if (value(); as v) {
      @if (isLink(v)) {
        <a [href]="v" target="_blank" rel="noopener noreferrer">{{ v }}</a>
      } @else {
        {{ v }}
      }
    } @else {
      <span class="muted">—</span>
    }
  `,
})
export class PreferenceCell {
  readonly value = input<string | null>(null);
  protected readonly isLink = isLink;
}

/** Read-only wishlist table (used on the "My Giftee" page). */
@Component({
  selector: 'app-wishlist-table',
  imports: [PreferenceCell],
  template: `
    <div class="wish-table-wrap">
      <table class="table wish-table">
        <thead>
          <tr>
            <th>#</th>
            <th>Preference 1</th>
            <th>Preference 2</th>
            <th>Preference 3</th>
            <th>Category</th>
          </tr>
        </thead>
        <tbody>
          @for (item of items(); track item.id; let i = $index) {
            <tr>
              <td>{{ i + 1 }}</td>
              <td class="pref"><app-pref [value]="item.preference1" /></td>
              <td class="pref"><app-pref [value]="item.preference2" /></td>
              <td class="pref"><app-pref [value]="item.preference3" /></td>
              <td>
                <div class="cat-list">
                  @for (c of labels(item); track c) {
                    <span class="tag">{{ c }}</span>
                  } @empty {
                    <span class="muted">—</span>
                  }
                </div>
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class WishlistTable {
  readonly items = input.required<WishlistItem[]>();
  protected readonly labels = categoryLabels;
}
