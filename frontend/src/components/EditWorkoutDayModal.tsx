import { useEffect, useRef, useState } from 'react';
import { Archive, Check, Loader2, X } from 'lucide-react';
import { ApiError, api } from '../api/client';
import type {
  UpdateWorkoutDayRequest,
  WorkoutDayResponse,
} from '../api/types';
import { useEscapeKey } from '../utils/useEscapeKey';
import {
  MAX_INT32,
  parsePositiveInt32,
  validatePositiveInt32,
} from '../utils/validation';
import { ErrorBanner } from './ErrorBanner';

interface EditWorkoutDayModalProps {
  open: boolean;
  workoutDay: WorkoutDayResponse | null;
  hasActiveSession?: boolean;
  onClose: () => void;
  onUpdated: (day: WorkoutDayResponse) => void;
  onArchived: (day: WorkoutDayResponse) => void;
}

export function EditWorkoutDayModal({
  open,
  workoutDay,
  hasActiveSession = false,
  onClose,
  onUpdated,
  onArchived,
}: EditWorkoutDayModalProps) {
  const [name, setName] = useState('');
  const [rotationOrder, setRotationOrder] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [archiving, setArchiving] = useState(false);
  const [confirmArchive, setConfirmArchive] = useState(false);
  const [apiError, setApiError] = useState<ApiError | Error | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const formRef = useRef<HTMLFormElement | null>(null);

  useEffect(() => {
    if (!open || !workoutDay) {
      return;
    }
    setName(workoutDay.name);
    setRotationOrder(String(workoutDay.rotationOrder));
    setConfirmArchive(false);
    setApiError(null);
    setFieldErrors({});
  }, [open, workoutDay]);

  useEffect(() => {
    if (apiError) {
      formRef.current?.scrollTo({ top: 0, behavior: 'smooth' });
    }
  }, [apiError]);

  const busy = submitting || archiving;

  function handleClose() {
    if (busy) {
      return;
    }
    setConfirmArchive(false);
    setApiError(null);
    setFieldErrors({});
    onClose();
  }

  useEscapeKey(open && Boolean(workoutDay) && !busy, handleClose);

  if (!open || !workoutDay) {
    return null;
  }

  const trimmedName = name.trim();
  const parsedOrder = parsePositiveInt32(rotationOrder);
  const hasChanges =
    trimmedName !== workoutDay.name ||
    parsedOrder !== workoutDay.rotationOrder;

  function clearFieldError(field: string) {
    if (fieldErrors[field]) {
      setFieldErrors((prev) => {
        const next = { ...prev };
        delete next[field];
        return next;
      });
    }
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (busy || !workoutDay) {
      return;
    }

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

    const payload: UpdateWorkoutDayRequest = {};
    if (trimmedName !== workoutDay.name) {
      payload.name = trimmedName;
    }
    if (orderResult.value !== workoutDay.rotationOrder) {
      payload.rotationOrder = orderResult.value;
    }

    if (Object.keys(payload).length === 0) {
      onClose();
      return;
    }

    setSubmitting(true);
    setFieldErrors({});
    setApiError(null);

    try {
      const updated = await api.updateWorkoutDay(workoutDay.id, payload);
      onUpdated(updated);
      onClose();
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        setApiError(err);
        if (err.errors) {
          setFieldErrors(err.errors);
        }
      } else {
        setApiError(
          err instanceof Error ? err : new Error('Failed to update workout day.'),
        );
      }
    } finally {
      setSubmitting(false);
    }
  }

  async function handleConfirmArchive() {
    if (busy || !workoutDay) {
      return;
    }

    setArchiving(true);
    setApiError(null);
    setFieldErrors({});

    try {
      const archived = await api.updateWorkoutDay(workoutDay.id, {
        isActive: false,
      });
      onArchived(archived);
      onClose();
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        setApiError(err);
        if (err.errors) {
          setFieldErrors(err.errors);
        }
      } else {
        setApiError(
          err instanceof Error
            ? err
            : new Error('Failed to archive workout day.'),
        );
      }
    } finally {
      setArchiving(false);
    }
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`Edit ${workoutDay.name}`}
      className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/80 backdrop-blur-sm sm:items-center"
    >
      <div className="flex max-h-[90dvh] w-full max-w-lg flex-col rounded-t-3xl border border-slate-800 bg-slate-900 shadow-2xl sm:rounded-3xl">
        <div className="flex items-center justify-between border-b border-slate-800 px-5 py-4">
          <div className="min-w-0 pr-2">
            <h2 className="truncate text-base font-bold text-white">
              Edit Workout Day
            </h2>
            <p className="truncate text-xs text-slate-400">
              Rename, reorder, or archive #{workoutDay.rotationOrder}{' '}
              {workoutDay.name}
            </p>
          </div>
          <button
            type="button"
            disabled={busy}
            onClick={handleClose}
            aria-label="Close modal"
            className="flex min-h-10 min-w-10 shrink-0 items-center justify-center rounded-xl bg-slate-800 text-slate-300 transition hover:bg-slate-700 disabled:opacity-50"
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
              htmlFor="edit-workout-day-name"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Day Name
            </label>
            <input
              id="edit-workout-day-name"
              type="text"
              maxLength={100}
              placeholder="e.g., Chest & Triceps"
              value={name}
              onChange={(e) => {
                setName(e.target.value);
                clearFieldError('name');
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
              htmlFor="edit-workout-day-order"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Rotation Order
            </label>
            <input
              id="edit-workout-day-order"
              type="number"
              inputMode="numeric"
              min={1}
              max={MAX_INT32}
              step={1}
              placeholder="1"
              value={rotationOrder}
              onChange={(e) => {
                setRotationOrder(e.target.value);
                clearFieldError('rotationOrder');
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

          <div className="flex gap-2.5 pt-1">
            <button
              type="button"
              disabled={busy}
              onClick={handleClose}
              className="min-h-12 flex-1 rounded-xl border border-slate-700 bg-slate-800 px-4 text-sm font-semibold text-slate-200 transition hover:bg-slate-700 disabled:opacity-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={busy || !hasChanges}
              className="flex min-h-12 flex-1 items-center justify-center gap-2 rounded-xl bg-emerald-500 px-4 text-sm font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98] disabled:opacity-50"
            >
              {submitting ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  Saving…
                </>
              ) : (
                <>
                  <Check className="h-4 w-4 stroke-[2.5]" />
                  Save Changes
                </>
              )}
            </button>
          </div>

          {/* Archive Safeguard Section */}
          <div className="border-t border-slate-800 pt-4">
            {!confirmArchive ? (
              <button
                type="button"
                disabled={busy}
                onClick={() => {
                  setConfirmArchive(true);
                  setApiError(null);
                }}
                className="flex min-h-11 w-full items-center justify-center gap-2 rounded-xl border border-rose-500/30 bg-rose-500/10 px-4 text-sm font-semibold text-rose-300 transition hover:bg-rose-500/20 active:scale-[0.99] disabled:opacity-50"
              >
                <Archive className="h-4 w-4" />
                Archive Workout Day
              </button>
            ) : (
              <div className="space-y-3 rounded-2xl border border-rose-500/40 bg-rose-950/35 p-3.5">
                <div className="space-y-1 text-xs">
                  <p className="font-semibold text-rose-200">
                    Archive &ldquo;{workoutDay.name}&rdquo;?
                  </p>
                  <p className="text-rose-100/80">
                    This hides the day and its machines from active rotation
                    views. All completed sessions, progression history, and PRs
                    are preserved.
                  </p>
                  {hasActiveSession && (
                    <p className="pt-1 font-medium text-amber-300">
                      Note: An active session is currently in progress for this
                      day. Finish or abandon it first before archiving.
                    </p>
                  )}
                </div>

                <div className="flex gap-2">
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => setConfirmArchive(false)}
                    className="min-h-10 flex-1 rounded-xl border border-slate-700 bg-slate-800 px-3 text-xs font-semibold text-slate-200 transition hover:bg-slate-700 disabled:opacity-50"
                  >
                    Keep Active
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => void handleConfirmArchive()}
                    className="flex min-h-10 flex-1 items-center justify-center gap-1.5 rounded-xl bg-rose-500 px-3 text-xs font-bold text-white transition hover:bg-rose-400 active:scale-[0.98] disabled:opacity-60"
                  >
                    {archiving ? (
                      <>
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                        Archiving…
                      </>
                    ) : (
                      <>
                        <Archive className="h-3.5 w-3.5" />
                        Confirm Archive
                      </>
                    )}
                  </button>
                </div>
              </div>
            )}
          </div>
        </form>
      </div>
    </div>
  );
}
