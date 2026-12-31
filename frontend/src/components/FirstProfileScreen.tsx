import { useState } from 'react';
import { Dumbbell, Loader2, UserPlus } from 'lucide-react';
import { ApiError } from '../api/client';
import { useUser } from '../context/UserContext';
import { ErrorBanner } from './ErrorBanner';

export function FirstProfileScreen() {
  const { createUser } = useUser();

  const [name, setName] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [apiError, setApiError] = useState<ApiError | Error | null>(null);
  const [fieldError, setFieldError] = useState<string | null>(null);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (submitting) {
      return;
    }

    const trimmed = name.trim();
    if (!trimmed) {
      setFieldError('Profile name is required.');
      setApiError(null);
      return;
    }
    if (trimmed.length > 80) {
      setFieldError('Profile name must be 80 characters or fewer.');
      setApiError(null);
      return;
    }

    setSubmitting(true);
    setFieldError(null);
    setApiError(null);

    try {
      await createUser(trimmed, { selectAfterCreate: true });
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        setApiError(err);
        if (err.errors?.name) {
          setFieldError(err.errors.name);
        }
      } else {
        setApiError(
          err instanceof Error ? err : new Error('Failed to create profile.'),
        );
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="flex min-h-dvh flex-col items-center justify-center bg-slate-950 px-4 py-8 text-slate-100">
      <div className="w-full max-w-md rounded-3xl border border-slate-800/90 bg-slate-900/85 p-6 shadow-2xl">
        <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-emerald-500/15 text-emerald-400 ring-1 ring-emerald-500/30">
          <Dumbbell className="h-7 w-7" />
        </div>

        <div className="mt-4 text-center">
          <h1 className="text-xl font-bold tracking-tight text-white">
            Create Your First Profile
          </h1>
          <p className="mt-1.5 text-sm text-slate-400">
            Each profile keeps its own workout rotation, machine settings,
            active sessions, and PR history.
          </p>
        </div>

        <form
          onSubmit={(e) => void handleSubmit(e)}
          noValidate
          className="mt-6 space-y-4"
        >
          <ErrorBanner error={apiError} onDismiss={() => setApiError(null)} />

          <div>
            <label
              htmlFor="first-profile-name"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Profile Name
            </label>
            <input
              id="first-profile-name"
              type="text"
              maxLength={80}
              autoComplete="given-name"
              autoFocus
              placeholder="e.g., Jarin"
              value={name}
              onChange={(e) => {
                setName(e.target.value);
                if (fieldError) {
                  setFieldError(null);
                }
              }}
              className={`min-h-12 w-full rounded-xl border bg-slate-950 px-3.5 text-base text-white placeholder:text-slate-500 focus:outline-none ${
                fieldError
                  ? 'border-rose-500 focus:border-rose-400'
                  : 'border-slate-700 focus:border-emerald-500'
              }`}
            />
            {fieldError ? (
              <p className="mt-1.5 text-xs font-medium text-rose-400">
                {fieldError}
              </p>
            ) : (
              <p className="mt-1.5 text-xs text-slate-500">
                You can add more household profiles or rename this later from
                the top menu.
              </p>
            )}
          </div>

          <button
            type="submit"
            disabled={submitting}
            className="flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-emerald-500 px-4 text-sm font-bold text-slate-950 shadow-lg shadow-emerald-500/20 transition hover:bg-emerald-400 active:scale-[0.98] disabled:opacity-60"
          >
            {submitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                Creating Profile…
              </>
            ) : (
              <>
                <UserPlus className="h-4 w-4 stroke-[2.5]" />
                Create Profile
              </>
            )}
          </button>
        </form>
      </div>
    </div>
  );
}
