import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Subject, catchError, forkJoin, merge, of, switchMap, timer } from 'rxjs';
import { blobErrorMessage, drawFileName, saveBlob } from '../../core/download';
import { errorMessage } from '../../core/http-error';
import { Assignment, EventSummary, MsgStatus, SantaEvent } from '../../core/models';
import { AdminService } from '../../services/admin.service';

type StatusFilter = 'ALL' | MsgStatus;

const REFRESH_MS = 5000;

@Component({
  selector: 'app-admin-status',
  imports: [DatePipe, RouterLink],
  templateUrl: './admin-status.html',
})
export class AdminStatusPage {
  private readonly admin = inject(AdminService);
  private readonly refresh$ = new Subject<void>();

  protected readonly statuses: MsgStatus[] = ['PENDING', 'SENT', 'FAILED'];

  /** undefined = first load in progress, null = no event yet. */
  protected readonly event = signal<SantaEvent | null | undefined>(undefined);
  /** All events, newest first (for the selector). */
  protected readonly events = signal<EventSummary[]>([]);
  /** null = always show the latest event. */
  protected readonly selectedId = signal<number | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly lastUpdated = signal<Date | null>(null);
  protected readonly resending = signal<ReadonlySet<number>>(new Set());
  protected readonly filter = signal<StatusFilter>('ALL');
  protected readonly search = signal('');
  protected readonly exporting = signal(false);

  protected readonly isConfirmed = computed(() => this.event()?.status === 'CONFIRMED');
  /** Older events are read-only: no resend. */
  protected readonly isLatest = computed(() => {
    const ev = this.event();
    const latest = this.events()[0];
    return !!ev && (!latest || latest.id === ev.id);
  });
  protected readonly rows = computed<Assignment[]>(() => {
    const filter = this.filter();
    const term = this.search().trim().toLowerCase();
    return (this.event()?.assignments ?? []).filter(
      (a) =>
        (filter === 'ALL' || a.msgStatus === filter) &&
        (!term ||
          a.giverName.toLowerCase().includes(term) ||
          a.giverCode.toLowerCase().includes(term) ||
          a.giverEmail.toLowerCase().includes(term) ||
          a.receiverName.toLowerCase().includes(term)),
    );
  });

  constructor() {
    merge(timer(0, REFRESH_MS), this.refresh$)
      .pipe(
        switchMap(() => {
          const id = this.selectedId();
          return forkJoin({
            list: this.admin.events(),
            ev: id === null ? this.admin.latestEvent() : this.admin.event(id),
          }).pipe(
            catchError((err) => {
              this.error.set(errorMessage(err, 'Could not load the status.'));
              return of(undefined);
            }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((result) => {
        if (result === undefined) {
          return;
        }
        this.events.set(result.list);
        this.event.set(result.ev);
        this.error.set(null);
        this.lastUpdated.set(new Date());
      });
  }

  protected selectEvent(value: string): void {
    const id = Number(value);
    // Picking the newest event means "follow the latest", so a newly created event shows up automatically.
    this.selectedId.set(id === this.events()[0]?.id ? null : id);
    this.event.set(undefined);
    this.filter.set('ALL');
    this.search.set('');
    this.notice.set(null);
    this.refresh();
  }

  protected refresh(): void {
    this.refresh$.next();
  }

  protected exportDraw(ev: SantaEvent): void {
    if (this.exporting()) {
      return;
    }
    this.exporting.set(true);
    this.admin.exportDraw(ev.id).subscribe({
      next: (blob) => {
        this.exporting.set(false);
        saveBlob(blob, drawFileName(ev.name));
      },
      error: async (err) => {
        this.exporting.set(false);
        this.error.set(await blobErrorMessage(err, 'Could not export the draw.'));
      },
    });
  }

  protected isResending(id: number): boolean {
    return this.resending().has(id);
  }

  protected resend(a: Assignment): void {
    if (this.isResending(a.id)) {
      return;
    }
    this.setResending(a.id, true);
    this.notice.set(null);
    this.admin.resend(a.id).subscribe({
      next: () => {
        this.setResending(a.id, false);
        this.notice.set(`A new e-mail with a fresh password is on its way to ${a.giverName}.`);
        this.refresh();
      },
      error: (err) => {
        this.setResending(a.id, false);
        this.error.set(errorMessage(err, 'Resend failed.'));
      },
    });
  }

  private setResending(id: number, on: boolean): void {
    this.resending.update((current) => {
      const next = new Set(current);
      if (on) {
        next.add(id);
      } else {
        next.delete(id);
      }
      return next;
    });
  }
}
