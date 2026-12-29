import { AlertTriangle, RefreshCw, X } from 'lucide-react';
import { ApiError } from '../api/client';

interface ErrorBannerProps {
  error: ApiError | Error | string | null;
  onRetry?: () => void;
  retryLabel?: string;
  onDismiss?: () => void;
}

export function ErrorBanner({
  error,
  onRetry,
  retryLabel = 'Resync',
  onDismiss,
}: ErrorBannerProps) {
  if (!error) {
    return null;
  }

  const isApiError = error instanceof ApiError;
  const title = isApiError ? error.title : 'Something went wrong';
  const detail =
    typeof error === 'string'
      ? error
      : isApiError
        ? error.detail
        : error.message;
  const fieldErrors = isApiError ? error.errors : undefined;

  return (
    <div
      role="alert"
      className="rounded-xl border border-rose-500/40 bg-rose-950/60 p-3.5 text-sm text-rose-100 shadow-sm"
    >
      <div className="flex items-start gap-2.5">
        <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-rose-400" />
        <div className="min-w-0 flex-1">
          <p className="font-semibold text-rose-200">{title}</p>
          {detail && detail !== title && (
            <p className="mt-0.5 text-rose-100/90">{detail}</p>
          )}
          {fieldErrors && Object.keys(fieldErrors).length > 0 && (
            <ul className="mt-1.5 list-disc space-y-0.5 pl-4 text-xs text-rose-200/90">
              {Object.entries(fieldErrors).map(([field, msg]) => (
                <li key={field}>
                  <span className="font-medium">{field}:</span> {msg}
                </li>
              ))}
            </ul>
          )}
          {onRetry && (
            <button
              type="button"
              onClick={onRetry}
              className="mt-2.5 inline-flex min-h-9 items-center gap-1.5 rounded-lg bg-rose-500/20 px-3 py-1.5 text-xs font-semibold text-rose-100 transition hover:bg-rose-500/30 active:scale-[0.98]"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              {retryLabel}
            </button>
          )}
        </div>
        {onDismiss && (
          <button
            type="button"
            onClick={onDismiss}
            aria-label="Dismiss error"
            className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-rose-300 transition hover:bg-rose-500/20 hover:text-rose-100"
          >
            <X className="h-4 w-4" />
          </button>
        )}
      </div>
    </div>
  );
}
