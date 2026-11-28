import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { errorMessage } from '../../core/http-error';
import { DelegateOption, MyDelegation } from '../../core/models';
import { MeService } from '../../services/me.service';

const MAX_NOTE = 500;

@Component({
  selector: 'app-my-delegation',
  imports: [DatePipe],
  templateUrl: './my-delegation.html',
})
export class MyDelegationPage {
  private readonly me = inject(MeService);

  protected readonly maxNote = MAX_NOTE;

  protected readonly delegation = signal<MyDelegation | null>(null);
  protected readonly candidates = signal<DelegateOption[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly editing = signal(false);
  protected readonly saving = signal(false);
  protected readonly submitted = signal(false);

  protected readonly search = signal('');
  protected readonly selectedId = signal<number | null>(null);
  protected readonly note = signal('');

  protected readonly filtered = computed(() => {
    const term = this.search().trim().toLowerCase();
    const selected = this.selectedId();
    return this.candidates().filter(
      (c) =>
        c.id === selected || !term || c.name.toLowerCase().includes(term) || c.empCode.toLowerCase().includes(term),
    );
  });

  /** The form is shown when there is no delegation yet or the user clicked "Change". */
  protected readonly showForm = computed(() => {
    const d = this.delegation();
    return !!d && d.open && d.canDelegate && (!d.delegate || this.editing());
  });

  constructor() {
    this.me.delegation().subscribe({
      next: (d) => {
        this.delegation.set(d);
        if (d.open && d.canDelegate) {
          this.loadCandidates();
        }
      },
      error: (err) => this.error.set(errorMessage(err, 'Could not load your delegation.')),
    });
  }

  protected startEdit(): void {
    const d = this.delegation();
    this.selectedId.set(d?.delegate?.id ?? null);
    this.note.set(d?.note ?? '');
    this.search.set('');
    this.submitted.set(false);
    this.notice.set(null);
    this.editing.set(true);
  }

  protected cancel(): void {
    this.editing.set(false);
    this.submitted.set(false);
  }

  protected select(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    this.selectedId.set(value ? Number(value) : null);
  }

  protected setText(target: 'search' | 'note', event: Event): void {
    const value = (event.target as HTMLInputElement | HTMLTextAreaElement).value;
    if (target === 'search') {
      this.search.set(value);
    } else {
      this.note.set(value);
    }
  }

  protected save(): void {
    this.submitted.set(true);
    const delegateId = this.selectedId();
    if (delegateId === null || this.saving()) {
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.notice.set(null);
    this.me.saveDelegation({ delegateId, note: this.note().trim() || null }).subscribe({
      next: (d) => {
        this.saving.set(false);
        this.delegation.set(d);
        this.editing.set(false);
        this.submitted.set(false);
        this.notice.set(
          `Saved. ${d.delegate?.name} will collect your gift. We are e-mailing them, with a copy to you.`,
        );
      },
      error: (err) => {
        this.saving.set(false);
        this.error.set(errorMessage(err, 'Could not save your delegation.'));
      },
    });
  }

  protected remove(): void {
    if (this.saving() || !confirm('Remove your delegation? You will collect the gift yourself.')) {
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.notice.set(null);
    this.me.removeDelegation().subscribe({
      next: () => {
        this.saving.set(false);
        this.delegation.update((d) => (d ? { ...d, delegate: null, note: null, updatedAt: null } : d));
        this.selectedId.set(null);
        this.note.set('');
        this.notice.set('Delegation removed. You will collect your gift yourself. We have let your colleague know.');
      },
      error: (err) => {
        this.saving.set(false);
        this.error.set(errorMessage(err, 'Could not remove your delegation.'));
      },
    });
  }

  private loadCandidates(): void {
    this.me.delegationCandidates().subscribe({
      next: (list) => this.candidates.set(list),
      error: (err) => this.error.set(errorMessage(err, 'Could not load the list of colleagues.')),
    });
  }
}
