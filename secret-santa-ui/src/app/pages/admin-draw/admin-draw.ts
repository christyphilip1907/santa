import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { blobErrorMessage, drawFileName, saveBlob } from '../../core/download';
import { errorMessage } from '../../core/http-error';
import { MailStatus, SantaEvent, UploadSummary, WishlistUploadSummary } from '../../core/models';
import { AdminService } from '../../services/admin.service';

@Component({
  selector: 'app-admin-draw',
  imports: [DatePipe, RouterLink],
  templateUrl: './admin-draw.html',
})
export class AdminDrawPage {
  private readonly admin = inject(AdminService);
  private readonly router = inject(Router);

  /** undefined = still loading, null = no event yet. */
  protected readonly event = signal<SantaEvent | null | undefined>(undefined);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly info = signal<string | null>(null);

  protected readonly file = signal<File | null>(null);
  protected readonly uploading = signal(false);
  protected readonly uploadSummary = signal<UploadSummary | null>(null);
  protected readonly uploadError = signal<string | null>(null);

  protected readonly wishFile = signal<File | null>(null);
  protected readonly wishUploading = signal(false);
  protected readonly wishSummary = signal<WishlistUploadSummary | null>(null);
  protected readonly wishError = signal<string | null>(null);

  protected readonly eventName = signal('');
  protected readonly showConfirm = signal(false);

  protected readonly mail = signal<MailStatus | null>(null);
  protected readonly testTo = signal('');
  protected readonly testing = signal(false);
  protected readonly testResult = signal<{ ok: boolean; text: string } | null>(null);
  protected readonly exporting = signal(false);

  protected readonly isDraft = computed(() => this.event()?.status === 'DRAFT');
  protected readonly isConfirmed = computed(() => this.event()?.status === 'CONFIRMED');
  protected readonly assignments = computed(() => this.event()?.assignments ?? []);
  protected readonly hasDraftPreview = computed(() => this.isDraft() && this.assignments().length > 0);
  protected readonly canCreateEvent = computed(() => this.event() === null || this.isConfirmed());
  protected readonly groupCounts = computed(() => {
    const list = this.assignments();
    return {
      office: list.filter((a) => a.group === 'OFFICE').length,
      remote: list.filter((a) => a.group === 'REMOTE').length,
    };
  });
  protected readonly generateLabel = computed(() => {
    if (this.hasDraftPreview()) {
      return '🔀 Re-shuffle';
    }
    return this.isConfirmed() ? 'Start a new draw' : '🎲 Generate draw';
  });

  constructor() {
    this.load();
    this.admin.mailStatus().subscribe({
      next: (m) => this.mail.set(m),
      error: () => this.mail.set(null),
    });
  }

  /** Downloads the current draw as Excel so it can be checked before "Confirm & send". */
  protected exportDraw(): void {
    const ev = this.event();
    if (!ev || this.exporting()) {
      return;
    }
    this.exporting.set(true);
    this.error.set(null);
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

  protected sendTestMail(): void {
    const to = this.testTo().trim();
    if (!to || this.testing()) {
      return;
    }
    this.testing.set(true);
    this.testResult.set(null);
    this.admin.sendTestMail(to).subscribe({
      next: () => {
        this.testing.set(false);
        this.testResult.set({ ok: true, text: `Test e-mail sent to ${to}. Check that inbox (and the spam folder).` });
      },
      error: (err) => {
        this.testing.set(false);
        this.testResult.set({ ok: false, text: errorMessage(err, 'The test e-mail could not be sent.') });
      },
    });
  }

  protected load(): void {
    this.admin.latestEvent().subscribe({
      next: (ev) => this.event.set(ev ?? null),
      error: (err) => {
        this.event.set(null);
        this.error.set(errorMessage(err));
      },
    });
  }

  protected onFileSelected(input: HTMLInputElement): void {
    this.file.set(input.files?.item(0) ?? null);
    this.uploadSummary.set(null);
    this.uploadError.set(null);
  }

  protected upload(input: HTMLInputElement): void {
    const file = this.file();
    if (!file) {
      this.uploadError.set('Please choose a CSV file first.');
      return;
    }
    this.uploading.set(true);
    this.uploadError.set(null);
    this.uploadSummary.set(null);
    this.admin.uploadEmployees(file).subscribe({
      next: (summary) => {
        this.uploadSummary.set(summary);
        this.uploading.set(false);
        this.file.set(null);
        input.value = '';
        if (summary.draftDrawCleared) {
          this.load();
        }
      },
      error: (err) => {
        this.uploadError.set(errorMessage(err, 'Upload failed.'));
        this.uploading.set(false);
      },
    });
  }

  protected onWishFileSelected(input: HTMLInputElement): void {
    this.wishFile.set(input.files?.item(0) ?? null);
    this.wishSummary.set(null);
    this.wishError.set(null);
  }

  protected uploadWishlist(input: HTMLInputElement): void {
    const file = this.wishFile();
    if (!file) {
      this.wishError.set('Please choose an Excel (.xlsx) file first.');
      return;
    }
    this.wishUploading.set(true);
    this.wishError.set(null);
    this.wishSummary.set(null);
    this.admin.uploadWishlist(file).subscribe({
      next: (summary) => {
        this.wishSummary.set(summary);
        this.wishUploading.set(false);
        this.wishFile.set(null);
        input.value = '';
      },
      error: (err) => {
        this.wishError.set(errorMessage(err, 'Upload failed.'));
        this.wishUploading.set(false);
      },
    });
  }

  protected createEvent(): void {
    this.run(() => this.admin.createEvent(this.eventName()), (ev) => {
      this.event.set(ev);
      this.eventName.set('');
      this.info.set(`Event "${ev.name}" created. Employees can now add wishlist items.`);
    });
  }

  protected generate(): void {
    this.run(() => this.admin.generateDraw(), (ev) => {
      this.event.set(ev);
      this.info.set(`Draw generated for ${ev.assignments.length} participants. Nothing has been e-mailed yet.`);
    });
  }

  protected confirmAndSend(): void {
    this.showConfirm.set(false);
    this.run(() => this.admin.confirmAndSend(), () => void this.router.navigate(['/admin/status']));
  }

  private run<T>(action: () => Observable<T>, onSuccess: (value: T) => void): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.info.set(null);
    action().subscribe({
      next: (value) => {
        this.busy.set(false);
        onSuccess(value);
      },
      error: (err) => {
        this.busy.set(false);
        this.error.set(errorMessage(err));
      },
    });
  }
}
