import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AdminDelegations,
  Assignment,
  EventSummary,
  MailStatus,
  SantaEvent,
  UploadSummary,
  WishlistUploadSummary,
} from '../core/models';

@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly http = inject(HttpClient);

  uploadEmployees(file: File): Observable<UploadSummary> {
    const form = new FormData();
    form.append('file', file, file.name);
    return this.http.post<UploadSummary>('/api/admin/employees/upload', form);
  }

  uploadWishlist(file: File): Observable<WishlistUploadSummary> {
    const form = new FormData();
    form.append('file', file, file.name);
    return this.http.post<WishlistUploadSummary>('/api/admin/wishlist/upload', form);
  }

  createEvent(name: string): Observable<SantaEvent> {
    return this.http.post<SantaEvent>('/api/admin/event', { name: name.trim() || null });
  }

  /** Latest event with its assignments, or null when no event exists yet (HTTP 204). */
  latestEvent(): Observable<SantaEvent | null> {
    return this.http.get<SantaEvent | null>('/api/admin/event');
  }

  /** All events, newest first. */
  events(): Observable<EventSummary[]> {
    return this.http.get<EventSummary[]>('/api/admin/events');
  }

  /** One event with its assignments. */
  event(id: number): Observable<SantaEvent> {
    return this.http.get<SantaEvent>(`/api/admin/events/${id}`);
  }

  /** Excel file (sheets "Draw" and "Checks") to verify a draw. */
  exportDraw(eventId: number): Observable<Blob> {
    return this.http.get(`/api/admin/events/${eventId}/export`, { responseType: 'blob' });
  }

  generateDraw(): Observable<SantaEvent> {
    return this.http.post<SantaEvent>('/api/admin/event/generate', null);
  }

  confirmAndSend(): Observable<SantaEvent> {
    return this.http.post<SantaEvent>('/api/admin/event/confirm-send', null);
  }

  resend(assignmentId: number): Observable<Assignment> {
    return this.http.post<Assignment>(`/api/admin/assignments/${assignmentId}/resend`, null);
  }

  mailStatus(): Observable<MailStatus> {
    return this.http.get<MailStatus>('/api/admin/mail');
  }

  sendTestMail(to: string): Observable<void> {
    return this.http.post<void>('/api/admin/mail/test', { to: to.trim() });
  }

  /** Delegations of the latest event, or null when no event exists yet (HTTP 204). */
  delegations(): Observable<AdminDelegations | null> {
    return this.http.get<AdminDelegations | null>('/api/admin/delegations');
  }
}
