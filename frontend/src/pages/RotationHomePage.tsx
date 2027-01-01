import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Activity,
  Archive,
  ChevronRight,
  Clock,
  Dumbbell,
  Pencil,
  Play,
  Plus,
  RefreshCw,
  StickyNote,
  TrendingUp,
} from 'lucide-react';
import { ApiError, api } from '../api/client';
import type {
  ExerciseLastSessionResponse,
  ExerciseResponse,
  NextRotationResponse,
  WorkoutDayResponse,
} from '../api/types';
import { AddExerciseModal } from '../components/AddExerciseModal';
import { AddWorkoutDayModal } from '../components/AddWorkoutDayModal';
import { ArchivedCatalogModal } from '../components/ArchivedCatalogModal';
import { BottomNav } from '../components/BottomNav';
import {
  EditExerciseModal,
  type EditableExercise,
} from '../components/EditExerciseModal';
import { EditWorkoutDayModal } from '../components/EditWorkoutDayModal';
import { ErrorBanner } from '../components/ErrorBanner';
import { ProfileSwitcher } from '../components/ProfileSwitcher';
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
  const [dayLoadFailed, setDayLoadFailed] = useState(false);
  const [startingSession, setStartingSession] = useState(false);
  const [nowMs, setNowMs] = useState<number>(() => Date.now());
  const dayPillRefs = useRef<Record<number, HTMLButtonElement | null>>({});
  const homeReqSeqRef = useRef(0);
  const daySwitchReqSeqRef = useRef(0);

  // Quick Catalog Management modals
  const [addDayOpen, setAddDayOpen] = useState(false);
  const [addExerciseOpen, setAddExerciseOpen] = useState(false);
  const [editDayOpen, setEditDayOpen] = useState(false);
  const [archivedOpen, setArchivedOpen] = useState(false);
  const [editingExercise, setEditingExercise] =
    useState<EditableExercise | null>(null);
  const [editExerciseFocusNotes, setEditExerciseFocusNotes] = useState(false);
  const [catalogMuscleGroups, setCatalogMuscleGroups] = useState<string[]>([]);

  const loadHome = useCallback(
    async (options?: { preserveError?: boolean; targetDayId?: number }) => {
      const homeReqId = ++homeReqSeqRef.current;
      const daySeqId = ++daySwitchReqSeqRef.current;
      setLoading(true);
      setSwitchingDay(false);
      setDayLoadFailed(false);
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

        if (homeReqId !== homeReqSeqRef.current) {
          return;
        }

        setWorkoutDays(days);

        if (!rotation) {
          setNextRotation(null);
          if (daySeqId === daySwitchReqSeqRef.current) {
            setSelectedDay(null);
            setDisplayedExercises([]);
            setDayLoadFailed(false);
          }
          setEmptyCatalog(true);
          return;
        }

        setNextRotation(rotation);

        if (daySeqId !== daySwitchReqSeqRef.current) {
          return;
        }

        const targetDay =
          options?.targetDayId !== undefined
            ? days.find((d) => d.id === options.targetDayId) ?? null
            : null;

        if (targetDay && targetDay.id !== rotation.workoutDay.id) {
          setSelectedDay(targetDay);
          setDisplayedExercises([]);
          setDayLoadFailed(false);
          setSwitchingDay(true);
          try {
            const dayLast = await api.getWorkoutDayLastSession(targetDay.id);
            if (daySeqId !== daySwitchReqSeqRef.current) {
              return;
            }
            setDisplayedExercises(dayLast.exercises);
          } catch (err: unknown) {
            if (daySeqId !== daySwitchReqSeqRef.current) {
              return;
            }
            setDisplayedExercises([]);
            setDayLoadFailed(true);
            setError(
              err instanceof Error
                ? err
                : new Error('Failed to load workout day.'),
            );
          } finally {
            if (daySeqId === daySwitchReqSeqRef.current) {
              setSwitchingDay(false);
            }
          }
        } else {
          setSelectedDay(rotation.workoutDay);
          setDisplayedExercises(rotation.exercises);
          setDayLoadFailed(false);
        }
      } catch (err: unknown) {
        if (homeReqId !== homeReqSeqRef.current) {
          return;
        }
        setError(
          err instanceof Error ? err : new Error('Failed to load rotation.'),
        );
      } finally {
        if (homeReqId === homeReqSeqRef.current) {
          setLoading(false);
        }
      }
    },
    [],
  );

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
    if (selectedDay?.id === day.id && !dayLoadFailed) {
      return;
    }

    const reqId = ++daySwitchReqSeqRef.current;
    setSelectedDay(day);
    setDayLoadFailed(false);
    setError(null);

    // Use cached rotation data when switching back to the recommended/active day
    if (nextRotation && day.id === nextRotation.workoutDay.id) {
      setSwitchingDay(false);
      setDisplayedExercises(nextRotation.exercises);
      return;
    }

    setDisplayedExercises([]);
    setSwitchingDay(true);
    try {
      const lastSession = await api.getWorkoutDayLastSession(day.id);
      if (reqId !== daySwitchReqSeqRef.current) {
        return;
      }
      setDisplayedExercises(lastSession.exercises);
    } catch (err: unknown) {
      if (reqId !== daySwitchReqSeqRef.current) {
        return;
      }
      setDisplayedExercises([]);
      setDayLoadFailed(true);
      setError(
        err instanceof Error ? err : new Error('Failed to load workout day.'),
      );
    } finally {
      if (reqId === daySwitchReqSeqRef.current) {
        setSwitchingDay(false);
      }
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

  async function loadMuscleGroupSuggestions() {
    try {
      const items = await api.listExercises();
      const unique = Array.from(
        new Set(items.map((item) => item.muscleGroup)),
      ).sort((a, b) => a.localeCompare(b));
      setCatalogMuscleGroups(unique);
    } catch {
      // Non-blocking: user can still type any muscle group freely
    }
  }

  async function handleOpenAddExercise() {
    setAddExerciseOpen(true);
    await loadMuscleGroupSuggestions();
  }

  function handleOpenEditExercise(
    exercise: ExerciseLastSessionResponse,
    focusNotes = false,
  ) {
    setEditingExercise({
      id: exercise.id,
      workoutDayId: selectedDay?.id ?? null,
      name: exercise.name,
      muscleGroup: exercise.muscleGroup,
      equipmentType: exercise.equipmentType,
      defaultNotes: exercise.defaultNotes,
    });
    setEditExerciseFocusNotes(focusNotes);
    void loadMuscleGroupSuggestions();
  }

  function handleWorkoutDayCreated(created: WorkoutDayResponse) {
    void loadHome({ targetDayId: created.id });
  }

  function handleWorkoutDayUpdated(updated: WorkoutDayResponse) {
    void loadHome({ targetDayId: updated.id });
  }

  function handleWorkoutDayArchived() {
    // Reload without targetDayId so UI gracefully falls back to the next active day
    // or displays the empty-catalog state if the last active day was archived.
    void loadHome();
  }

  function handleExerciseCreated(created: ExerciseResponse) {
    void loadHome({ targetDayId: created.workoutDayId });
  }

  function handleExerciseUpdated() {
    // Stay on the currently viewed day while refreshing benchmarks & rotation cache
    void loadHome({ targetDayId: selectedDay?.id });
  }

  function handleExerciseArchived() {
    void loadHome({ targetDayId: selectedDay?.id });
  }

  function handleWorkoutDayReactivated(reactivated: WorkoutDayResponse) {
    void loadHome({ targetDayId: selectedDay?.id ?? reactivated.id });
  }

  function handleExerciseReactivated(reactivated: ExerciseResponse) {
    void loadHome({ targetDayId: selectedDay?.id ?? reactivated.workoutDayId });
  }

  const suggestedRotationOrder = useMemo(() => {
    if (workoutDays.length === 0) {
      return 1;
    }
    return Math.max(...workoutDays.map((d) => d.rotationOrder)) + 1;
  }, [workoutDays]);

  const muscleGroupSuggestions = useMemo(() => {
    const merged = new Set(catalogMuscleGroups);
    for (const ex of displayedExercises) {
      merged.add(ex.muscleGroup);
    }
    return Array.from(merged).sort((a, b) => a.localeCompare(b));
  }, [catalogMuscleGroups, displayedExercises]);

  const activeSession = nextRotation?.activeSession ?? null;
  const recommendedDayId = nextRotation?.workoutDay.id ?? null;
  const isViewingRecommended =
    selectedDay !== null && selectedDay.id === recommendedDayId;

  return (
    <div className="min-h-dvh bg-slate-950 pb-40 text-slate-100">
      {/* Top Header */}
      <header className="sticky top-0 z-20 border-b border-slate-800/80 bg-slate-950/90 backdrop-blur-md">
        <div className="mx-auto flex max-w-lg items-center justify-between gap-2 px-4 py-3.5">
          <div className="flex min-w-0 items-center gap-2.5">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-400 ring-1 ring-emerald-500/30">
              <Dumbbell className="h-5 w-5" />
            </div>
            <div className="min-w-0">
              <h1 className="truncate text-base font-bold tracking-tight text-white">
                Workout Tracker
              </h1>
              <p className="truncate text-xs text-slate-400">
                Rotation &amp; Benchmarks
              </p>
            </div>
          </div>

          <div className="flex shrink-0 items-center gap-2">
            <ProfileSwitcher />
            <button
              type="button"
              onClick={() => void loadHome()}
              disabled={loading}
              aria-label="Refresh rotation"
              className="flex min-h-11 min-w-11 items-center justify-center rounded-xl border border-slate-800 bg-slate-900 text-slate-300 transition hover:bg-slate-800 active:scale-95 disabled:opacity-50"
            >
              <RefreshCw
                className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`}
              />
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-lg space-y-4 px-4 pt-4">
        <ErrorBanner
          error={error}
          onRetry={() => {
            if (dayLoadFailed && selectedDay) {
              void handleSelectDay(selectedDay);
            } else {
              void loadHome();
            }
          }}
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
              Your rotation catalog is currently empty. Add your first workout
              day to start building your rotation and logging sessions.
            </p>
            <div className="mt-4 flex flex-wrap items-center justify-center gap-2.5">
              <button
                type="button"
                onClick={() => setAddDayOpen(true)}
                className="inline-flex min-h-11 items-center gap-1.5 rounded-xl bg-emerald-500 px-4 text-sm font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98]"
              >
                <Plus className="h-4 w-4 stroke-[2.5]" />
                Add Workout Day
              </button>
              <button
                type="button"
                onClick={() => setArchivedOpen(true)}
                className="inline-flex min-h-11 items-center gap-1.5 rounded-xl border border-amber-500/40 bg-amber-500/10 px-4 text-sm font-semibold text-amber-200 transition hover:bg-amber-500/20 active:scale-[0.98]"
              >
                <Archive className="h-4 w-4" />
                Archived
              </button>
              <button
                type="button"
                onClick={() => void loadHome()}
                className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-slate-800 px-4 text-sm font-semibold text-slate-100 transition hover:bg-slate-700"
              >
                <RefreshCw className="h-4 w-4" />
                Refresh
              </button>
            </div>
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
                <div className="mb-2 flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                      Rotation Days
                    </span>
                    {selectedDay && !isViewingRecommended && !activeSession && (
                      <span className="text-[11px] text-amber-300">
                        Previewing
                      </span>
                    )}
                  </div>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => setArchivedOpen(true)}
                      className="inline-flex min-h-8 items-center gap-1 rounded-lg border border-slate-700/80 bg-slate-900 px-2.5 text-xs font-semibold text-slate-300 transition hover:border-amber-500/50 hover:bg-slate-800 hover:text-amber-200 active:scale-95"
                    >
                      <Archive className="h-3.5 w-3.5" />
                      Archived
                    </button>
                    <button
                      type="button"
                      onClick={() => setAddDayOpen(true)}
                      className="inline-flex min-h-8 items-center gap-1 rounded-lg border border-slate-700/80 bg-slate-900 px-2.5 text-xs font-semibold text-emerald-300 transition hover:border-emerald-500/50 hover:bg-slate-800 active:scale-95"
                    >
                      <Plus className="h-3.5 w-3.5" />
                      Day
                    </button>
                  </div>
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
                <div className="flex items-end justify-between gap-2">
                  <div className="min-w-0">
                    <p className="text-xs font-semibold uppercase tracking-wider text-emerald-400">
                      {activeSession && isViewingRecommended
                        ? 'Active Day'
                        : isViewingRecommended
                          ? 'Up Next in Rotation'
                          : `Day ${selectedDay.rotationOrder}`}
                    </p>
                    <h2 className="truncate text-xl font-bold tracking-tight text-white">
                      {selectedDay.name}
                    </h2>
                  </div>
                  <div className="flex shrink-0 items-center gap-1.5">
                    {!switchingDay && !dayLoadFailed && (
                      <span className="text-xs font-medium text-slate-400">
                        {displayedExercises.length}{' '}
                        {displayedExercises.length === 1
                          ? 'exercise'
                          : 'exercises'}
                      </span>
                    )}
                    <button
                      type="button"
                      onClick={() => setEditDayOpen(true)}
                      aria-label={`Edit ${selectedDay.name}`}
                      title="Edit or archive workout day"
                      className="flex h-8 w-8 items-center justify-center rounded-lg border border-slate-700/80 bg-slate-900 text-slate-300 transition hover:border-emerald-500/50 hover:bg-slate-800 hover:text-emerald-300 active:scale-95"
                    >
                      <Pencil className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => void handleOpenAddExercise()}
                      className="inline-flex min-h-8 items-center gap-1 rounded-lg border border-slate-700/80 bg-slate-900 px-2.5 text-xs font-semibold text-emerald-300 transition hover:border-emerald-500/50 hover:bg-slate-800 active:scale-95"
                    >
                      <Plus className="h-3.5 w-3.5" />
                      Exercise
                    </button>
                  </div>
                </div>

                {/* Exercise Benchmarks List */}
                {switchingDay ? (
                  <div className="space-y-3">
                    <div className="h-24 animate-pulse rounded-2xl bg-slate-900" />
                    <div className="h-24 animate-pulse rounded-2xl bg-slate-900" />
                  </div>
                ) : dayLoadFailed ? (
                  <div className="rounded-2xl border border-rose-500/30 bg-slate-900/60 p-5 text-center text-sm text-slate-300">
                    <p className="font-semibold text-white">
                      Could not load exercises for {selectedDay.name}
                    </p>
                    <p className="mt-1 text-xs text-slate-400">
                      Tap Retry or select the day pill again to reload its
                      benchmarks.
                    </p>
                    <button
                      type="button"
                      onClick={() => void handleSelectDay(selectedDay)}
                      className="mt-3 inline-flex min-h-10 items-center gap-1.5 rounded-xl bg-emerald-500/15 px-4 text-xs font-bold text-emerald-300 ring-1 ring-emerald-500/30 transition hover:bg-emerald-500/25 active:scale-95"
                    >
                      <RefreshCw className="h-3.5 w-3.5" />
                      Retry {selectedDay.name}
                    </button>
                  </div>
                ) : displayedExercises.length === 0 ? (
                  <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-5 text-center text-sm text-slate-400">
                    <p>
                      No active exercises assigned to this workout day yet. Add
                      a machine or start the session and log off-day machines.
                    </p>
                    <button
                      type="button"
                      onClick={() => void handleOpenAddExercise()}
                      className="mt-3 inline-flex min-h-10 items-center gap-1.5 rounded-xl bg-emerald-500/15 px-3.5 text-xs font-bold text-emerald-300 ring-1 ring-emerald-500/30 transition hover:bg-emerald-500/25 active:scale-95"
                    >
                      <Plus className="h-4 w-4" />
                      Add Exercise to {selectedDay.name}
                    </button>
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
                          <div className="flex shrink-0 items-center gap-1.5">
                            <button
                              type="button"
                              onClick={() => handleOpenEditExercise(exercise)}
                              aria-label={`Edit ${exercise.name}`}
                              title="Edit exercise or pin settings"
                              className="flex h-8 w-8 items-center justify-center rounded-lg border border-slate-700/80 bg-slate-800/80 text-slate-300 transition hover:border-emerald-500/50 hover:text-emerald-300 active:scale-95"
                            >
                              <Pencil className="h-3.5 w-3.5" />
                            </button>
                            <button
                              type="button"
                              onClick={() =>
                                navigate(`/history?exerciseId=${exercise.id}`)
                              }
                              aria-label={`View progression history for ${exercise.name}`}
                              title="View progression history"
                              className="flex h-8 w-8 items-center justify-center rounded-lg border border-slate-700/80 bg-slate-800/80 text-slate-300 transition hover:border-emerald-500/50 hover:text-emerald-300 active:scale-95"
                            >
                              <TrendingUp className="h-4 w-4" />
                            </button>
                            <span className="rounded-lg border border-slate-700/80 bg-slate-800/80 px-2 py-0.5 text-[11px] font-medium text-slate-300">
                              {formatEquipmentLabel(exercise.equipmentType)}
                            </span>
                          </div>
                        </div>

                        {exercise.defaultNotes && (
                          <button
                            type="button"
                            onClick={() =>
                              handleOpenEditExercise(exercise, true)
                            }
                            aria-label={`Edit machine notes for ${exercise.name}`}
                            className="mt-2.5 flex w-full items-start justify-between gap-2 rounded-xl bg-amber-500/10 px-2.5 py-2 text-left text-xs text-amber-200/90 ring-1 ring-amber-500/20 transition hover:bg-amber-500/15 hover:ring-amber-400/40 active:scale-[0.99]"
                          >
                            <span className="flex items-start gap-1.5">
                              <StickyNote className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-400" />
                              <span>{exercise.defaultNotes}</span>
                            </span>
                            <Pencil className="mt-0.5 h-3 w-3 shrink-0 text-amber-400/70" />
                          </button>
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

      {/* Sticky Bottom CTA (sits cleanly above BottomNav) */}
      {!emptyCatalog && selectedDay && (
        <div className="fixed inset-x-0 bottom-16 z-20 border-t border-slate-800/90 bg-slate-950/95 px-4 py-2.5 backdrop-blur-md">
          <div className="mx-auto max-w-lg">
            {activeSession ? (
              <button
                type="button"
                onClick={() => navigate(`/session/${activeSession.id}`)}
                className="flex min-h-12 w-full items-center justify-center gap-2 rounded-2xl bg-emerald-500 px-5 text-base font-bold text-slate-950 shadow-lg shadow-emerald-500/20 transition hover:bg-emerald-400 active:scale-[0.98]"
              >
                <Activity className="h-5 w-5" />
                Resume {nextRotation?.workoutDay.name ?? 'Active Workout'}
              </button>
            ) : (
              <button
                type="button"
                disabled={startingSession}
                onClick={() => void handleStartWorkout()}
                className="flex min-h-12 w-full items-center justify-center gap-2 rounded-2xl bg-emerald-500 px-5 text-base font-bold text-slate-950 shadow-lg shadow-emerald-500/20 transition hover:bg-emerald-400 active:scale-[0.98] disabled:opacity-60"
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

      {/* Quick Catalog Management Modals */}
      <AddWorkoutDayModal
        open={addDayOpen}
        suggestedOrder={suggestedRotationOrder}
        onClose={() => setAddDayOpen(false)}
        onCreated={handleWorkoutDayCreated}
      />

      <AddExerciseModal
        open={addExerciseOpen}
        workoutDays={workoutDays}
        defaultWorkoutDayId={selectedDay?.id ?? null}
        muscleGroupSuggestions={muscleGroupSuggestions}
        onClose={() => setAddExerciseOpen(false)}
        onCreated={handleExerciseCreated}
      />

      <EditWorkoutDayModal
        open={editDayOpen}
        workoutDay={selectedDay}
        hasActiveSession={Boolean(
          activeSession &&
            nextRotation &&
            selectedDay &&
            nextRotation.workoutDay.id === selectedDay.id,
        )}
        onClose={() => setEditDayOpen(false)}
        onUpdated={handleWorkoutDayUpdated}
        onArchived={handleWorkoutDayArchived}
      />

      <EditExerciseModal
        open={editingExercise !== null}
        exercise={editingExercise}
        workoutDays={workoutDays}
        muscleGroupSuggestions={muscleGroupSuggestions}
        focusNotes={editExerciseFocusNotes}
        onClose={() => {
          setEditingExercise(null);
          setEditExerciseFocusNotes(false);
        }}
        onUpdated={handleExerciseUpdated}
        onArchived={handleExerciseArchived}
      />

      <ArchivedCatalogModal
        open={archivedOpen}
        onClose={() => setArchivedOpen(false)}
        onDayReactivated={handleWorkoutDayReactivated}
        onExerciseReactivated={handleExerciseReactivated}
      />

      <BottomNav />
    </div>
  );
}
