import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Activity,
  ChevronRight,
  Clock,
  Dumbbell,
  Play,
  RefreshCw,
  StickyNote,
} from 'lucide-react';
import { ApiError, api } from '../api/client';
import type {
  ExerciseLastSessionResponse,
  NextRotationResponse,
  WorkoutDayResponse,
} from '../api/types';
import { ErrorBanner } from '../components/ErrorBanner';
import {
  formatCompactSet,
  formatElapsedSince,
  formatEquipmentLabel,
  formatRelativeDate,
} from '../utils/format';

export function RotationHomePage() {
  const navigate = useNavigate();

  const [loading, setLoading] = useState(true);
  const [emptyCatalog, setEmptyCatalog] = useState(false);
  const [error, setError] = useState<ApiError | Error | null>(null);

  const [nextRotation, setNextRotation] = useState<NextRotationResponse | null>(
    null,
  );
  const [workoutDays, setWorkoutDays] = useState<WorkoutDayResponse[]>([]);

  const [selectedDay, setSelectedDay] = useState<WorkoutDayResponse | null>(
    null,
  );
  const [displayedExercises, setDisplayedExercises] = useState<
    ExerciseLastSessionResponse[]
  >([]);
  const [switchingDay, setSwitchingDay] = useState(false);
  const [startingSession, setStartingSession] = useState(false);
  const [nowMs, setNowMs] = useState<number>(() => Date.now());
  const dayPillRefs = useRef<Record<number, HTMLButtonElement | null>>({});

  const loadHome = useCallback(async (options?: { preserveError?: boolean }) => {
    setLoading(true);
    if (!options?.preserveError) {
      setError(null);
    }
    setEmptyCatalog(false);

    try {
      const [days, rotation] = await Promise.all([
        api.getWorkoutDays(),
        api.getNextRotation().catch((err: unknown) => {
          if (err instanceof ApiError && err.status === 404) {
            return null;
          }
          throw err;
        }),
      ]);

      setWorkoutDays(days);

      if (!rotation) {
        setNextRotation(null);
        setSelectedDay(null);
        setDisplayedExercises([]);
        setEmptyCatalog(true);
        return;
      }

      setNextRotation(rotation);
      setSelectedDay(rotation.workoutDay);
      setDisplayedExercises(rotation.exercises);
    } catch (err: unknown) {
      setError(
        err instanceof Error ? err : new Error('Failed to load rotation.'),
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadHome();
  }, [loadHome]);

  // Keep elapsed time ticking when an active session exists
  useEffect(() => {
    if (!nextRotation?.activeSession) {
      return;
    }
    const id = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, [nextRotation?.activeSession]);

  // Keep selected day pill scrolled into view on mobile
  useEffect(() => {
    if (!selectedDay) {
      return;
    }
    dayPillRefs.current[selectedDay.id]?.scrollIntoView({
      behavior: 'smooth',
      inline: 'center',
      block: 'nearest',
    });
  }, [selectedDay]);

  async function handleSelectDay(day: WorkoutDayResponse) {
    if (selectedDay?.id === day.id) {
      return;
    }

    setSelectedDay(day);
    setError(null);

    // Use cached rotation data when switching back to the recommended/active day
    if (nextRotation && day.id === nextRotation.workoutDay.id) {
      setDisplayedExercises(nextRotation.exercises);
      return;
    }

    setSwitchingDay(true);
    try {
      const lastSession = await api.getWorkoutDayLastSession(day.id);
      setDisplayedExercises(lastSession.exercises);
    } catch (err: unknown) {
      setError(
        err instanceof Error ? err : new Error('Failed to load workout day.'),
      );
    } finally {
      setSwitchingDay(false);
    }
  }

  async function handleStartWorkout() {
    if (!selectedDay || startingSession) {
      return;
    }

    setStartingSession(true);
    setError(null);

    try {
      const created = await api.startSession({ workoutDayId: selectedDay.id });
      navigate(`/session/${created.id}`);
    } catch (err: unknown) {
      if (err instanceof ApiError && err.status === 409) {
        setError(err);
        // Resync rotation so active-session banner appears immediately
        await loadHome({ preserveError: true });
      } else {
        setError(
          err instanceof Error ? err : new Error('Failed to start workout.'),
        );
      }
    } finally {
      setStartingSession(false);
    }
  }

  const activeSession = nextRotation?.activeSession ?? null;
  const recommendedDayId = nextRotation?.workoutDay.id ?? null;
  const isViewingRecommended =
    selectedDay !== null && selectedDay.id === recommendedDayId;

  return (
    <div className="min-h-dvh bg-slate-950 pb-28 text-slate-100">
      {/* Top Header */}
      <header className="sticky top-0 z-20 border-b border-slate-800/80 bg-slate-950/90 backdrop-blur-md">
        <div className="mx-auto flex max-w-lg items-center justify-between px-4 py-3.5">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-400 ring-1 ring-emerald-500/30">
              <Dumbbell className="h-5 w-5" />
            </div>
            <div>
              <h1 className="text-base font-bold tracking-tight text-white">
                Workout Tracker
              </h1>
              <p className="text-xs text-slate-400">Rotation &amp; Benchmarks</p>
            </div>
          </div>

          <button
            type="button"
            onClick={() => void loadHome()}
            disabled={loading}
            aria-label="Refresh rotation"
            className="flex min-h-10 min-w-10 items-center justify-center rounded-xl border border-slate-800 bg-slate-900 text-slate-300 transition hover:bg-slate-800 active:scale-95 disabled:opacity-50"
          >
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
          </button>
        </div>
      </header>

      <main className="mx-auto max-w-lg space-y-4 px-4 pt-4">
        <ErrorBanner
          error={error}
          onRetry={() => void loadHome()}
          onDismiss={() => setError(null)}
        />

        {loading && !nextRotation && !emptyCatalog ? (
          <div className="space-y-3 py-6">
            <div className="h-24 animate-pulse rounded-2xl bg-slate-900" />
            <div className="h-10 animate-pulse rounded-xl bg-slate-900" />
            <div className="h-28 animate-pulse rounded-2xl bg-slate-900" />
            <div className="h-28 animate-pulse rounded-2xl bg-slate-900" />
          </div>
        ) : emptyCatalog ? (
          <section className="rounded-2xl border border-slate-800 bg-slate-900/70 p-6 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-slate-800 text-slate-400">
              <Dumbbell className="h-6 w-6" />
            </div>
            <h2 className="mt-3 text-lg font-semibold text-white">
              No workout days yet
            </h2>
            <p className="mt-1.5 text-sm text-slate-400">
              Your rotation catalog is currently empty. Add workout days and
              exercises via the API (or Swagger UI) to start logging sessions.
            </p>
            <button
              type="button"
              onClick={() => void loadHome()}
              className="mt-4 inline-flex min-h-11 items-center gap-2 rounded-xl bg-slate-800 px-4 text-sm font-semibold text-slate-100 transition hover:bg-slate-700"
            >
              <RefreshCw className="h-4 w-4" />
              Check again
            </button>
          </section>
        ) : (
          <>
            {/* Active Session Resume Banner */}
            {activeSession && nextRotation && (
              <section className="rounded-2xl border border-emerald-500/40 bg-gradient-to-br from-emerald-950/80 to-slate-900 p-4 shadow-lg shadow-emerald-950/40">
                <div className="flex items-center justify-between gap-2">
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/20 px-2.5 py-1 text-xs font-semibold text-emerald-300">
                    <span className="h-2 w-2 animate-pulse rounded-full bg-emerald-400" />
                    Workout In Progress
                  </span>
                  <span className="inline-flex items-center gap-1 font-mono text-xs font-semibold text-emerald-200 tabular-nums">
                    <Clock className="h-3.5 w-3.5" />
                    {formatElapsedSince(activeSession.startedAt, nowMs)}
                  </span>
                </div>

                <h2 className="mt-2.5 text-lg font-bold text-white">
                  {nextRotation.workoutDay.name}
                </h2>
                {activeSession.notes && (
                  <p className="mt-1 text-xs text-slate-300">
                    {activeSession.notes}
                  </p>
                )}

                <button
                  type="button"
                  onClick={() => navigate(`/session/${activeSession.id}`)}
                  className="mt-3.5 flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-emerald-500 px-4 text-base font-bold text-slate-950 shadow-md shadow-emerald-500/20 transition hover:bg-emerald-400 active:scale-[0.98]"
                >
                  <Activity className="h-5 w-5" />
                  Resume Workout
                  <ChevronRight className="h-5 w-5" />
                </button>
              </section>
            )}

            {/* Day Switcher */}
            {workoutDays.length > 0 && (
              <section aria-label="Workout day rotation">
                <div className="mb-2 flex items-center justify-between">
                  <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                    Rotation Days
                  </span>
                  {selectedDay && !isViewingRecommended && !activeSession && (
                    <span className="text-xs text-amber-300">
                      Previewing off-rotation day
                    </span>
                  )}
                </div>

                <div className="-mx-4 flex gap-2 overflow-x-auto px-4 pb-1">
                  {workoutDays.map((day) => {
                    const isSelected = selectedDay?.id === day.id;
                    const isUpNext = day.id === recommendedDayId;
                    return (
                      <button
                        key={day.id}
                        ref={(el) => {
                          dayPillRefs.current[day.id] = el;
                        }}
                        type="button"
                        onClick={() => void handleSelectDay(day)}
                        className={`flex min-h-11 shrink-0 items-center gap-2 rounded-xl border px-3.5 py-2 text-sm font-semibold transition active:scale-[0.98] ${
                          isSelected
                            ? 'border-emerald-500/60 bg-emerald-500/15 text-emerald-200'
                            : 'border-slate-800 bg-slate-900/80 text-slate-300 hover:border-slate-700 hover:text-white'
                        }`}
                      >
                        <span className="text-xs opacity-65">
                          #{day.rotationOrder}
                        </span>
                        <span>{day.name}</span>
                        {isUpNext && (
                          <span className="rounded-md bg-emerald-500/20 px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wide text-emerald-300">
                            {activeSession ? 'Active' : 'Next'}
                          </span>
                        )}
                      </button>
                    );
                  })}
                </div>
              </section>
            )}

            {/* Selected Day Header */}
            {selectedDay && (
              <section className="space-y-3">
                <div className="flex items-baseline justify-between">
                  <div>
                    <p className="text-xs font-semibold uppercase tracking-wider text-emerald-400">
                      {activeSession && isViewingRecommended
                        ? 'Active Day'
                        : isViewingRecommended
                          ? 'Up Next in Rotation'
                          : `Day ${selectedDay.rotationOrder}`}
                    </p>
                    <h2 className="text-xl font-bold tracking-tight text-white">
                      {selectedDay.name}
                    </h2>
                  </div>
                  <span className="text-xs font-medium text-slate-400">
                    {displayedExercises.length}{' '}
                    {displayedExercises.length === 1 ? 'exercise' : 'exercises'}
                  </span>
                </div>

                {/* Exercise Benchmarks List */}
                {switchingDay ? (
                  <div className="space-y-3">
                    <div className="h-24 animate-pulse rounded-2xl bg-slate-900" />
                    <div className="h-24 animate-pulse rounded-2xl bg-slate-900" />
                  </div>
                ) : displayedExercises.length === 0 ? (
                  <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-5 text-center text-sm text-slate-400">
                    No active exercises assigned to this workout day yet. You
                    can still start the session and log off-day machines.
                  </div>
                ) : (
                  <ul className="space-y-3">
                    {displayedExercises.map((exercise) => (
                      <li
                        key={exercise.id}
                        className="rounded-2xl border border-slate-800/90 bg-slate-900/75 p-4"
                      >
                        <div className="flex items-start justify-between gap-2">
                          <div className="min-w-0">
                            <h3 className="text-base font-semibold leading-snug text-white">
                              {exercise.name}
                            </h3>
                            <p className="mt-0.5 text-xs text-slate-400">
                              {exercise.muscleGroup}
                            </p>
                          </div>
                          <span className="shrink-0 rounded-lg border border-slate-700/80 bg-slate-800/80 px-2 py-0.5 text-[11px] font-medium text-slate-300">
                            {formatEquipmentLabel(exercise.equipmentType)}
                          </span>
                        </div>

                        {exercise.defaultNotes && (
                          <div className="mt-2.5 flex items-start gap-1.5 rounded-xl bg-amber-500/10 px-2.5 py-2 text-xs text-amber-200/90 ring-1 ring-amber-500/20">
                            <StickyNote className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-400" />
                            <span>{exercise.defaultNotes}</span>
                          </div>
                        )}

                        <div className="mt-3 border-t border-slate-800/80 pt-2.5">
                          <div className="flex items-center justify-between text-[11px] text-slate-400">
                            <span className="font-semibold uppercase tracking-wider">
                              Last Time
                            </span>
                            <span>
                              {formatRelativeDate(exercise.lastPerformedAt)}
                            </span>
                          </div>

                          {exercise.sets.length > 0 ? (
                            <div className="mt-1.5 flex flex-wrap gap-1.5">
                              {exercise.sets.map((set) => (
                                <span
                                  key={set.setNumber}
                                  className="rounded-lg bg-slate-800/90 px-2.5 py-1 font-mono text-xs font-medium text-slate-200 tabular-nums"
                                >
                                  {formatCompactSet(set)}
                                </span>
                              ))}
                            </div>
                          ) : (
                            <p className="mt-1 text-xs italic text-slate-500">
                              No completed sets logged yet
                            </p>
                          )}
                        </div>
                      </li>
                    ))}
                  </ul>
                )}
              </section>
            )}
          </>
        )}
      </main>

      {/* Sticky Bottom CTA */}
      {!emptyCatalog && selectedDay && (
        <div className="fixed inset-x-0 bottom-0 z-20 border-t border-slate-800/90 bg-slate-950/95 px-4 py-3 backdrop-blur-md">
          <div className="mx-auto max-w-lg">
            {activeSession ? (
              <button
                type="button"
                onClick={() => navigate(`/session/${activeSession.id}`)}
                className="flex min-h-13 w-full items-center justify-center gap-2 rounded-2xl bg-emerald-500 px-5 text-base font-bold text-slate-950 shadow-lg shadow-emerald-500/20 transition hover:bg-emerald-400 active:scale-[0.98]"
              >
                <Activity className="h-5 w-5" />
                Resume {nextRotation?.workoutDay.name ?? 'Active Workout'}
              </button>
            ) : (
              <button
                type="button"
                disabled={startingSession}
                onClick={() => void handleStartWorkout()}
                className="flex min-h-13 w-full items-center justify-center gap-2 rounded-2xl bg-emerald-500 px-5 text-base font-bold text-slate-950 shadow-lg shadow-emerald-500/20 transition hover:bg-emerald-400 active:scale-[0.98] disabled:opacity-60"
              >
                <Play className="h-5 w-5 fill-current" />
                {startingSession
                  ? 'Starting…'
                  : `Start ${selectedDay.name}`}
              </button>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
