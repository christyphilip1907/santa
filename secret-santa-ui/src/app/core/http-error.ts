import { HttpErrorResponse } from '@angular/common/http';
import { ApiError } from './models';

/** Extracts the {"message": "..."} returned by the backend, with sensible fallbacks. */
export function errorMessage(err: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (err instanceof HttpErrorResponse) {
    const body = err.error as Partial<ApiError> | string | null;
    if (body && typeof body === 'object' && typeof body.message === 'string' && body.message) {
      return body.message;
    }
    if (err.status === 0) {
      return 'Cannot reach the server. Is the backend running?';
    }
  }
  return fallback;
}
