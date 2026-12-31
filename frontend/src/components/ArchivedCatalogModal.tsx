import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import {
  AlertTriangle,
  Archive,
  Check,
  Loader2,
  RotateCcw,
  StickyNote,
  X,
} from 'lucide-react';
import { ApiError, api } from '../api/client';
import type {
  ExerciseCatalogItemResponse,
  ExerciseResponse,
  WorkoutDayResponse,
} from '../api/types';
import { formatEquipmentLabel } from '../utils/format';
import { useEscapeKey } from '../utils/useEscapeKey';
import { ErrorBanner } from './ErrorBanner';

interface ArchivedCatalogModalProps {
  open: boolean;
  onClose: () => void;
  onDayReactivated: (day: WorkoutDayResponse) => void;
  onExerciseReactivated: (exercise: ExerciseResponse) => void;
}

export function ArchivedCatalogModal({
  open,
  onClose,
  onDayReactivated,
  onExerciseReactivated,
}: ArchivedCatalogModalProps) {
  const [loading, setLoading] = useState(false);
  const [hasLoaded, setHasLoaded] = useState(false);
  const [allDays, setAllDays] = useState<WorkoutDayResponse[]>([]);
  const [allExercises, setAllExercises] = useState<
    ExerciseCatalogItemResponse[]
  >([]);
  const [reactivatingKey, setReactivatingKey] = useState<string | null>(null);
  const [apiError, setApiError] = useState<ApiError | Error | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  const reqSeqRef = useRef(0);
  const bodyRef = useRef<HTMLDivElement | null>(null);

  const loadArchived = useCallback(
    async (options?: { preserveError?: boolean }) => {
      const reqId = ++reqSeqRef.current;
      setLoading(true);
      if (!options?.preserveError) {
        setApiError(null);
      }

      try {
        const [days, exercises] = await Promise.all([
          api.getWorkoutDays({ includeArchived: true }),
          api.listExercises({ includeArchived: true }),
        ]);
        if (reqId !== reqSeqRef.current) {
          return;
        }
        setAllDays(days);
        setAllExercises(exercises);
        setHasLoaded(true);
      } catch (err: unknown) {
        if (reqId !== reqSeqRef.current) {
          return;
        }
        setApiError(
          err instanceof Error
            ? err
            : new Error('Failed to load archived catalog.'),
        );
      } finally {
        if (reqId === reqSeqRef.current) {
          setLoading(false);
        }
      }
    },
    [],
  );

  useEffect(() => {
    if (!open) {
      reqSeqRef.current += 1;
      return;
    }
    setHasLoaded(false);
    setAllDays([]);
    setAllExercises([]);
    setStatusMessage(null);
    setApiError(null);
    setReactivatingKey(null);
    void loadArchived();
  }, [open, loadArchived]);

  useEffect(() => {
    if (apiError) {
      bodyRef.current?.scrollTo({ top: 0, behavior: 'smooth' });
    }
  }, [apiError]);

  const busy = reactivatingKey !== null;

  function handleClose() {
    if (busy) {
      return;
    }
    setApiError(null);
    setStatusMessage(null);
    onClose();
  }

  useEscapeKey(open && !busy, handleClose);

  const archivedDays = useMemo(
    () => allDays.filter((day) => !day.isActive),
    [allDays],
  );

  const archivedExercises = useMemo(
    () => allExercises.filter((exercise) => !exercise.isActive),
    [allExercises],
  );

  const activeChildCountByDayId = useMemo(() => {
    const counts = new Map<number, number>();
    for (const ex of allExercises) {
      if (ex.isActive) {
        counts.set(ex.workoutDayId, (counts.get(ex.workoutDayId) ?? 0) + 1);
      }
    }
    return counts;
  }, [allExercises]);

  if (!open) {
    return null;
  }

  async function handleReactivateDay(day: WorkoutDayResponse) {
    if (busy) {
      return;
    }
    setReactivatingKey(`day-${day.id}`);
    setApiError(null);
    setStatusMessage(null);

    try {
      const reactivated = await api.updateWorkoutDay(day.id, {
        isActive: true,
      });
      setAllDays((prev) =>
        prev.map((d) => (d.id === day.id ? reactivated : d)),
      );
      setAllExercises((prev) =>
        prev.map((ex) =>
          ex.workoutDayId === day.id
            ? {
                ...ex,
                workoutDayIsActive: true,
                workoutDayName: reactivated.name,
              }
            : ex,
        ),
      );
      setStatusMessage(`Reactivated "${reactivated.name}".`);
      onDayReactivated(reactivated);
    } catch (err: unknown) {
      setApiError(
        err instanceof Error
          ? err
          : new Error('Failed to reactivate workout day.'),
      );
      if (err instanceof ApiError && err.status === 409) {
        await loadArchived({ preserveError: true });
      }
    } finally {
      setReactivatingKey(null);
    }
  }

  async function handleReactivateExercise(
    exercise: ExerciseCatalogItemResponse,
  ) {
    if (busy) {
      return;
    }
    setReactivatingKey(`ex-${exercise.id}`);
    setApiError(null);
    setStatusMessage(null);

    try {
      const reactivated = await api.updateExercise(exercise.id, {
        isActive: true,
      });
      setAllExercises((prev) =>
        prev.map((ex) =>
          ex.id === exercise.id ? { ...ex, isActive: true } : ex,
        ),
      );
      setStatusMessage(`Reactivated "${reactivated.name}".`);
      onExerciseReactivated(reactivated);
    } catch (err: unknown) {
      setApiError(
        err instanceof Error
          ? err
          : new Error('Failed to reactivate exercise.'),
      );
      if (err instanceof ApiError && err.status === 409) {
        await loadArchived({ preserveError: true });
      }
    } finally {
      setReactivatingKey(null);
    }
  }

  const isEmpty =
    hasLoaded && archivedDays.length === 0 && archivedExercises.length === 0;

  return createPortal(
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Archived catalog"
      className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/80 backdrop-blur-sm sm:items-center"
    >
      <div className="flex max-h-[90dvh] w-full max-w-lg flex-col rounded-t-3xl border border-slate-800 bg-slate-900 shadow-2xl sm:rounded-3xl">
        {/* Modal Header */}
        <div className="flex shrink-0 items-center justify-between border-b border-slate-800 px-5 py-4">
          <div className="flex min-w-0 items-center gap-2.5 pr-2">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-amber-500/15 text-amber-400 ring-1 ring-amber-500/30">
              <Archive className="h-4 w-4" />
            </div>
            <div className="min-w-0">
              <h2 className="truncate text-base font-bold text-white">
                Archived Catalog
              </h2>
              <p className="truncate text-xs text-slate-400">
                Restore archived days and exercises with full history
              </p>
            </div>
          </div>
          <button
            type="button"
            disabled={busy}
            onClick={handleClose}
            aria-label="Close archived catalog"
            className="flex min-h-10 min-w-10 shrink-0 items-center justify-center rounded-xl bg-slate-800 text-slate-300 transition hover:bg-slate-700 disabled:opacity-50"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Modal Body */}
        <div ref={bodyRef} className="space-y-5 overflow-y-auto px-5 py-4">
          <ErrorBanner
            error={apiError}
            onRetry={() => void loadArchived()}
            onDismiss={() => setApiError(null)}
          />

          {statusMessage && (
            <div
              role="status"
              className="flex items-center gap-2 rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-3.5 py-2.5 text-xs font-medium text-emerald-200"
            >
              <Check className="h-4 w-4 shrink-0 text-emerald-400" />
              <span>{statusMessage}</span>
            </div>
          )}

          {loading ? (
            <div className="space-y-3 py-2">
              <div className="h-16 animate-pulse rounded-2xl bg-slate-800/70" />
              <div className="h-16 animate-pulse rounded-2xl bg-slate-800/70" />
              <div className="h-16 animate-pulse rounded-2xl bg-slate-800/70" />
            </div>
          ) : !hasLoaded ? null : isEmpty ? (
            <div className="rounded-2xl border border-slate-800 bg-slate-950/60 p-6 text-center">
              <div className="mx-auto flex h-11 w-11 items-center justify-center rounded-2xl bg-slate-800 text-slate-400">
                <Archive className="h-5 w-5" />
              </div>
              <h3 className="mt-3 text-sm font-semibold text-white">
                Nothing archived
              </h3>
              <p className="mt-1 text-xs text-slate-400">
                Archived workout days and exercises appear here so you can
                restore them anytime with all completed sets, history, and PRs
                intact.
              </p>
            </div>
          ) : (
            <>
              {/* Archived Workout Days Section */}
              <section
                aria-label="Archived workout days"
                className="space-y-2.5"
              >
                <div className="flex items-center justify-between">
                  <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                    Archived Workout Days ({archivedDays.length})
                  </h3>
                </div>

                {archivedDays.length === 0 ? (
                  <p className="rounded-xl border border-slate-800/80 bg-slate-950/40 px-3.5 py-2.5 text-xs text-slate-500">
                    No archived workout days.
                  </p>
                ) : (
                  <ul className="space-y-2">
                    {archivedDays.map((day) => {
                      const isThisBusy = reactivatingKey === `day-${day.id}`;
                      const restoreCount =
                        activeChildCountByDayId.get(day.id) ?? 0;

                      return (
                        <li
                          key={day.id}
                          className="flex items-center justify-between gap-3 rounded-2xl border border-slate-800 bg-slate-950/70 p-3.5"
                        >
                          <div className="min-w-0">
                            <div className="flex items-center gap-1.5">
                              <span className="rounded-md bg-slate-800 px-1.5 py-0.5 font-mono text-[11px] font-semibold text-slate-400">
                                #{day.rotationOrder}
                              </span>
                              <span className="truncate text-sm font-semibold text-white">
                                {day.name}
                              </span>
                            </div>
                            <p className="mt-1 text-xs text-slate-400">
                              {restoreCount > 0
                                ? `Restores ${restoreCount} ${restoreCount === 1 ? 'exercise' : 'exercises'}`
                                : 'No active exercises assigned'}
                            </p>
                          </div>

                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => void handleReactivateDay(day)}
                            aria-label={`Reactivate workout day ${day.name}`}
                            className="inline-flex min-h-10 shrink-0 items-center justify-center gap-1.5 rounded-xl bg-emerald-500 px-3.5 text-xs font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98] disabled:opacity-50"
                          >
                            {isThisBusy ? (
                              <>
                                <Loader2 className="h-3.5 w-3.5 animate-spin" />
                                Restoring…
                              </>
                            ) : (
                              <>
                                <RotateCcw className="h-3.5 w-3.5" />
                                Reactivate
                              </>
                            )}
                          </button>
                        </li>
                      );
                    })}
                  </ul>
                )}
              </section>

              {/* Archived Exercises Section */}
              <section aria-label="Archived exercises" className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                    Archived Exercises ({archivedExercises.length})
                  </h3>
                </div>

                {archivedExercises.length === 0 ? (
                  <p className="rounded-xl border border-slate-800/80 bg-slate-950/40 px-3.5 py-2.5 text-xs text-slate-500">
                    No individually archived exercises.
                  </p>
                ) : (
                  <ul className="space-y-2">
                    {archivedExercises.map((exercise) => {
                      const isThisBusy =
                        reactivatingKey === `ex-${exercise.id}`;
                      const parentArchived = !exercise.workoutDayIsActive;

                      return (
                        <li
                          key={exercise.id}
                          className="space-y-2.5 rounded-2xl border border-slate-800 bg-slate-950/70 p-3.5"
                        >
                          <div className="flex items-start justify-between gap-3">
                            <div className="min-w-0">
                              <h4 className="truncate text-sm font-semibold text-white">
                                {exercise.name}
                              </h4>
                              <div className="mt-1 flex flex-wrap items-center gap-1.5 text-xs text-slate-400">
                                <span>{exercise.workoutDayName}</span>
                                <span aria-hidden="true">·</span>
                                <span>{exercise.muscleGroup}</span>
                                <span className="rounded-md border border-slate-700/80 bg-slate-800/80 px-1.5 py-0.5 text-[10px] font-medium text-slate-300">
                                  {formatEquipmentLabel(exercise.equipmentType)}
                                </span>
                              </div>
                            </div>

                            <button
                              type="button"
                              disabled={busy || parentArchived}
                              onClick={() =>
                                void handleReactivateExercise(exercise)
                              }
                              aria-label={`Reactivate exercise ${exercise.name}`}
                              title={
                                parentArchived
                                  ? `Reactivate "${exercise.workoutDayName}" first`
                                  : `Reactivate ${exercise.name}`
                              }
                              className="inline-flex min-h-10 shrink-0 items-center justify-center gap-1.5 rounded-xl bg-emerald-500 px-3.5 text-xs font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98] disabled:cursor-not-allowed disabled:bg-slate-800 disabled:text-slate-500"
                            >
                              {isThisBusy ? (
                                <>
                                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                                  Restoring…
                                </>
                              ) : (
                                <>
                                  <RotateCcw className="h-3.5 w-3.5" />
                                  Reactivate
                                </>
                              )}
                            </button>
                          </div>

                          {exercise.defaultNotes && (
                            <p className="flex items-start gap-1.5 rounded-lg bg-slate-900/90 px-2.5 py-1.5 text-xs text-slate-300">
                              <StickyNote className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-400/80" />
                              <span>{exercise.defaultNotes}</span>
                            </p>
                          )}

                          {parentArchived && (
                            <div className="flex items-start gap-2 rounded-xl border border-amber-500/30 bg-amber-500/10 px-2.5 py-2 text-xs text-amber-200">
                              <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-400" />
                              <span>
                                Parent day &ldquo;{exercise.workoutDayName}
                                &rdquo; is archived — reactivate the day first.
                              </span>
                            </div>
                          )}
                        </li>
                      );
                    })}
                  </ul>
                )}
              </section>
            </>
          )}
        </div>

        {/* Footer */}
        <div className="shrink-0 border-t border-slate-800 px-5 py-3">
          <button
            type="button"
            disabled={busy}
            onClick={handleClose}
            className="min-h-11 w-full rounded-xl border border-slate-700 bg-slate-800 text-sm font-semibold text-slate-200 transition hover:bg-slate-700 disabled:opacity-50"
          >
            Done
          </button>
        </div>
      </div>
    </div>,
    document.body,
  );
}
