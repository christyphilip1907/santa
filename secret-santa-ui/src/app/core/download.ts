import { HttpErrorResponse } from '@angular/common/http';
import { errorMessage } from './http-error';

/** Lets the browser save a downloaded file. */
export function saveBlob(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/** File name for a draw export, e.g. "Secret-Santa-2026-draw.xlsx" (same rule as the backend). */
export function drawFileName(eventName: string): string {
  const safe = eventName.replace(/[^A-Za-z0-9._-]+/g, '-').replace(/^-+|-+$/g, '');
  return `${safe || 'secret-santa'}-draw.xlsx`;
}

/** Like errorMessage(), but also reads the {"message"} JSON when the response type was a Blob. */
export async function blobErrorMessage(err: unknown, fallback: string): Promise<string> {
  if (err instanceof HttpErrorResponse && err.error instanceof Blob) {
    try {
      const body = JSON.parse(await err.error.text());
      if (typeof body?.message === 'string' && body.message) {
        return body.message;
      }
    } catch {
      // not JSON, use the fallback
    }
  }
  return errorMessage(err, fallback);
}
