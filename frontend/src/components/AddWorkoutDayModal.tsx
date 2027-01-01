import { useEffect, useRef, useState } from 'react';
import { Loader2, Plus, X } from 'lucide-react';
import { ApiError, api } from '../api/client';
import type { WorkoutDayResponse } from '../api/types';
import { useEscapeKey } from '../utils/useEscapeKey';
import { MAX_INT32, validatePositiveInt32 } from '../utils/validation';
import { ErrorBanner } from './ErrorBanner';

interface AddWorkoutDayModalProps {
  open: boolean;
  suggestedOrder: number;
  onClose: () => void;
  onCreated: (day: WorkoutDayResponse) => void;
}

export function AddWorkoutDayModal({
  open,
  suggestedOrder,
  onClose,
  onCreated,
}: AddWorkoutDayModalProps) {
  const [name, setName] = useState('');
  const [rotationOrder, setRotationOrder] = useState(String(suggestedOrder));
  const [submitting, setSubmitting] = useState(false);
  const [apiError, setApiError] = useState<ApiError | Error | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const formRef = useRef<HTMLFormElement | null>(null);
  const orderEditedRef = useRef(false);

  useEffect(() => {
    if (!open) {
      orderEditedRef.current = false;
      return;
    }

    setApiError(null);
    setFieldErrors({});
    if (!orderEditedRef.current) {
      setRotationOrder(String(Math.max(1, suggestedOrder)));
    }

    let cancelled = false;
    void api
      .getWorkoutDays({ includeArchived: true })
      .then((allDays) => {
        if (cancelled || orderEditedRef.current) {
          return;
        }
        const maxOrder =
          allDays.length === 0
            ? 0
            : Math.max(...allDays.map((d) => d.rotationOrder));
        setRotationOrder(String(maxOrder + 1));
      })
      .catch(() => {
        // Non-blocking: keep active-day fallback suggestion
      });

    return () => {
      cancelled = true;
    };
  }, [open, suggestedOrder]);

  useEffect(() => {
    if (apiError) {
      formRef.current?.scrollTo({ top: 0, behavior: 'smooth' });
    }
  }, [apiError]);

  function handleClose() {
    if (submitting) {
      return;
    }
    setName('');
    setApiError(null);
    setFieldErrors({});
    onClose();
  }

  useEscapeKey(open && !submitting, handleClose);

  if (!open) {
    return null;
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (submitting) {
      return;
    }

    const trimmedName = name.trim();
    const orderResult = validatePositiveInt32(rotationOrder, 'Rotation order');
    const localErrors: Record<string, string> = {};

    if (!trimmedName) {
      localErrors.name = 'Workout day name is required.';
    } else if (trimmedName.length > 100) {
      localErrors.name = 'Name must be 100 characters or fewer.';
    }

    if ('error' in orderResult) {
      localErrors.rotationOrder = orderResult.error;
    }

    if (Object.keys(localErrors).length > 0 || 'error' in orderResult) {
      setFieldErrors(localErrors);
      setApiError(null);
      return;
    }

    setSubmitting(true);
    setFieldErrors({});
    setApiError(null);

    try {
      const created = await api.createWorkoutDay({
        name: trimmedName,
        rotationOrder: orderResult.value,
      });
      setName('');
      onCreated(created);
      onClose();
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        setApiError(err);
        if (err.errors) {
          setFieldErrors(err.errors);
        }
      } else {
        setApiError(
          err instanceof Error ? err : new Error('Failed to create workout day.'),
        );
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Add workout day"
      className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/80 backdrop-blur-sm sm:items-center"
    >
      <div className="flex max-h-[90dvh] w-full max-w-lg flex-col rounded-t-3xl border border-slate-800 bg-slate-900 shadow-2xl sm:rounded-3xl">
        <div className="flex items-center justify-between border-b border-slate-800 px-5 py-4">
          <div>
            <h2 className="text-base font-bold text-white">Add Workout Day</h2>
            <p className="text-xs text-slate-400">
              Add a new day to your sequential gym rotation
            </p>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={handleClose}
            aria-label="Close modal"
            className="flex min-h-10 min-w-10 items-center justify-center rounded-xl bg-slate-800 text-slate-300 transition hover:bg-slate-700 disabled:opacity-50"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form
          ref={formRef}
          onSubmit={(e) => void handleSubmit(e)}
          noValidate
          className="space-y-4 overflow-y-auto px-5 py-4"
        >
          <ErrorBanner error={apiError} onDismiss={() => setApiError(null)} />

          <div>
            <label
              htmlFor="workout-day-name"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Day Name
            </label>
            <input
              id="workout-day-name"
              type="text"
              maxLength={100}
              placeholder="e.g., Arms & Forearms"
              value={name}
              onChange={(e) => {
                setName(e.target.value);
                if (fieldErrors.name) {
                  setFieldErrors((prev) => {
                    const next = { ...prev };
                    delete next.name;
                    return next;
                  });
                }
              }}
              className={`min-h-12 w-full rounded-xl border bg-slate-950 px-3.5 text-sm text-white placeholder:text-slate-500 focus:outline-none ${
                fieldErrors.name
                  ? 'border-rose-500 focus:border-rose-400'
                  : 'border-slate-700 focus:border-emerald-500'
              }`}
            />
            {fieldErrors.name && (
              <p className="mt-1 text-xs font-medium text-rose-400">
                {fieldErrors.name}
              </p>
            )}
          </div>

          <div>
            <label
              htmlFor="workout-day-order"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Rotation Order
            </label>
            <input
              id="workout-day-order"
              type="number"
              inputMode="numeric"
              min={1}
              max={MAX_INT32}
              step={1}
              placeholder="1"
              value={rotationOrder}
              onChange={(e) => {
                orderEditedRef.current = true;
                setRotationOrder(e.target.value);
                if (fieldErrors.rotationOrder) {
                  setFieldErrors((prev) => {
                    const next = { ...prev };
                    delete next.rotationOrder;
                    return next;
                  });
                }
              }}
              className={`min-h-12 w-full rounded-xl border bg-slate-950 px-3.5 font-mono text-sm font-semibold text-white placeholder:text-slate-500 focus:outline-none ${
                fieldErrors.rotationOrder
                  ? 'border-rose-500 focus:border-rose-400'
                  : 'border-slate-700 focus:border-emerald-500'
              }`}
            />
            {fieldErrors.rotationOrder ? (
              <p className="mt-1 text-xs font-medium text-rose-400">
                {fieldErrors.rotationOrder}
              </p>
            ) : (
              <p className="mt-1 text-xs text-slate-400">
                Unique positive number determining rotation sequence.
              </p>
            )}
          </div>

          <div className="flex gap-2.5 pt-2">
            <button
              type="button"
              disabled={submitting}
              onClick={handleClose}
              className="min-h-12 flex-1 rounded-xl border border-slate-700 bg-slate-800 px-4 text-sm font-semibold text-slate-200 transition hover:bg-slate-700 disabled:opacity-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="flex min-h-12 flex-1 items-center justify-center gap-2 rounded-xl bg-emerald-500 px-4 text-sm font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98] disabled:opacity-60"
            >
              {submitting ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  Saving…
                </>
              ) : (
                <>
                  <Plus className="h-4 w-4 stroke-[2.5]" />
                  Add Day
                </>
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
