import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { errorMessage } from '../../core/http-error';
import { Wishlist, WishlistItem, WishlistItemRequest } from '../../core/models';
import { PreferenceCell, categoryLabels } from '../../core/wishlist-table';
import { MeService } from '../../services/me.service';

const OTHER = 'Other';

interface Draft {
  preference1: string;
  preference2: string;
  preference3: string;
  categories: string[];
  otherCategory: string;
}

type TextField = 'preference1' | 'preference2' | 'preference3' | 'otherCategory';

const EMPTY_DRAFT: Draft = { preference1: '', preference2: '', preference3: '', categories: [], otherCategory: '' };

@Component({
  selector: 'app-my-wishlist',
  imports: [NgTemplateOutlet, PreferenceCell],
  templateUrl: './my-wishlist.html',
})
export class MyWishlistPage {
  private readonly me = inject(MeService);

  protected readonly wishlist = signal<Wishlist | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly saving = signal(false);
  /** Id of the row being edited, 'new' for the add row, null when nothing is being edited. */
  protected readonly editingId = signal<number | 'new' | null>(null);
  protected readonly draft = signal<Draft>(EMPTY_DRAFT);
  protected readonly submitted = signal(false);

  protected readonly labels = categoryLabels;

  protected readonly otherSelected = computed(() => this.draft().categories.includes(OTHER));
  protected readonly draftEmpty = computed(() => {
    const d = this.draft();
    return !d.preference1.trim() && !d.preference2.trim() && !d.preference3.trim() && !d.categories.length;
  });
  protected readonly otherMissing = computed(() => this.otherSelected() && !this.draft().otherCategory.trim());
  protected readonly busy = computed(() => this.editingId() !== null);

  constructor() {
    this.load();
  }

  protected load(): void {
    this.me.wishlist().subscribe({
      next: (w) => this.wishlist.set(w),
      error: (err) => this.error.set(errorMessage(err)),
    });
  }

  protected startAdd(): void {
    this.draft.set({ ...EMPTY_DRAFT, categories: [] });
    this.submitted.set(false);
    this.error.set(null);
    this.editingId.set('new');
  }

  protected startEdit(item: WishlistItem): void {
    this.draft.set({
      preference1: item.preference1 ?? '',
      preference2: item.preference2 ?? '',
      preference3: item.preference3 ?? '',
      categories: [...item.categories],
      otherCategory: item.otherCategory ?? '',
    });
    this.submitted.set(false);
    this.error.set(null);
    this.editingId.set(item.id);
  }

  protected cancel(): void {
    this.editingId.set(null);
    this.submitted.set(false);
    this.draft.set(EMPTY_DRAFT);
  }

  protected setText(field: TextField, event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.draft.update((d) => ({ ...d, [field]: value }));
  }

  protected toggleCategory(category: string, event: Event): void {
    const checked = (event.target as HTMLInputElement).checked;
    this.draft.update((d) => ({
      ...d,
      categories: checked ? [...d.categories.filter((c) => c !== category), category] : d.categories.filter((c) => c !== category),
    }));
  }

  protected save(): void {
    this.submitted.set(true);
    if (this.saving() || this.draftEmpty() || this.otherMissing()) {
      return;
    }
    const d = this.draft();
    const request: WishlistItemRequest = {
      preference1: d.preference1.trim() || null,
      preference2: d.preference2.trim() || null,
      preference3: d.preference3.trim() || null,
      categories: d.categories,
      otherCategory: this.otherSelected() ? d.otherCategory.trim() : null,
    };
    const id = this.editingId();
    if (id === null) {
      return;
    }
    const call = id === 'new' ? this.me.addItem(request) : this.me.updateItem(id, request);

    this.saving.set(true);
    this.error.set(null);
    call.subscribe({
      next: (saved) => {
        this.wishlist.update((w) =>
          w
            ? {
                ...w,
                items: id === 'new' ? [...w.items, saved] : w.items.map((i) => (i.id === saved.id ? saved : i)),
              }
            : w,
        );
        this.saving.set(false);
        this.cancel();
      },
      error: (err) => {
        this.saving.set(false);
        this.error.set(errorMessage(err, 'Could not save the row.'));
      },
    });
  }

  protected remove(item: WishlistItem): void {
    const label = item.preference1 ?? item.preference2 ?? item.preference3 ?? categoryLabels(item).join(', ');
    if (!confirm(label ? `Delete the row "${label}" from your wishlist?` : 'Delete this empty row from your wishlist?')) {
      return;
    }
    this.error.set(null);
    this.me.deleteItem(item.id).subscribe({
      next: () => this.wishlist.update((w) => (w ? { ...w, items: w.items.filter((i) => i.id !== item.id) } : w)),
      error: (err) => this.error.set(errorMessage(err, 'Could not delete the row.')),
    });
  }
}
