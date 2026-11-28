import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { errorMessage } from '../../core/http-error';
import { AdminDelegations } from '../../core/models';
import { AdminService } from '../../services/admin.service';

@Component({
  selector: 'app-admin-delegations',
  imports: [DatePipe],
  template: `
    <div class="page-header">
      <h1>Gift collection delegations</h1>
      <div class="muted small">
        @if (lastUpdated(); as t) {
          Last updated {{ t | date: 'mediumTime' }}
        }
        <button type="button" class="btn btn-link" (click)="load()" [disabled]="loading()">Refresh</button>
      </div>
    </div>
    <p class="muted">Employees who will not be available and the colleague who collects the gift for them.</p>

    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }

    @if (data() === undefined) {
      @if (!error()) {
        <p class="muted">Loading…</p>
      }
    } @else if (data() === null) {
      <div class="card empty">No event yet. Delegations open once an event has been created.</div>
    } @else if (data(); as d) {
      <p>
        <strong>{{ d.eventName }}</strong> ·
        {{ d.delegations.length }} {{ d.delegations.length === 1 ? 'delegation' : 'delegations' }}
      </p>

      <div class="row">
        <input
          type="search"
          placeholder="Search employee, collector, Secret Santa or note…"
          [value]="search()"
          (input)="search.set($any($event.target).value)"
        />
      </div>

      <table class="table">
        <thead>
          <tr>
            <th>Employee (not available)</th>
            <th>Collected by</th>
            <th>Their Secret Santa</th>
            <th>Note</th>
            <th>Updated</th>
          </tr>
        </thead>
        <tbody>
          @for (r of rows(); track r.id) {
            <tr>
              <td>
                {{ r.employeeName }} <span class="muted">({{ r.employeeCode }})</span>
                <div class="muted small">{{ r.employeeEmail }}</div>
              </td>
              <td>
                {{ r.delegateName }} <span class="muted">({{ r.delegateCode }})</span>
                <div class="muted small">{{ r.delegateEmail }}</div>
              </td>
              <td>{{ r.giverName ?? '—' }}</td>
              <td class="note-cell">{{ r.note ?? '—' }}</td>
              <td>{{ r.updatedAt | date: 'short' }}</td>
            </tr>
          } @empty {
            <tr>
              <td colspan="5" class="muted center">
                {{ d.delegations.length ? 'No matching rows.' : 'Nobody has delegated gift collection yet.' }}
              </td>
            </tr>
          }
        </tbody>
      </table>
    }
  `,
})
export class AdminDelegationsPage {
  private readonly admin = inject(AdminService);

  /** undefined = loading, null = no event yet. */
  protected readonly data = signal<AdminDelegations | null | undefined>(undefined);
  protected readonly error = signal<string | null>(null);
  protected readonly loading = signal(false);
  protected readonly lastUpdated = signal<Date | null>(null);
  protected readonly search = signal('');

  protected readonly rows = computed(() => {
    const term = this.search().trim().toLowerCase();
    return (this.data()?.delegations ?? []).filter(
      (r) =>
        !term ||
        [r.employeeName, r.employeeCode, r.employeeEmail, r.delegateName, r.delegateCode, r.giverName, r.note].some(
          (v) => v?.toLowerCase().includes(term),
        ),
    );
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.admin.delegations().subscribe({
      next: (d) => {
        this.data.set(d);
        this.error.set(null);
        this.loading.set(false);
        this.lastUpdated.set(new Date());
      },
      error: (err) => {
        this.error.set(errorMessage(err, 'Could not load the delegations.'));
        this.loading.set(false);
      },
    });
  }
}
