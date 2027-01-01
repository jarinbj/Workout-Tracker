import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  CheckCircle2,
  Clock,
  PlusCircle,
  User,
  XCircle,
} from 'lucide-react';
import { ApiError, api } from '../api/client';
import type {
  ExerciseCatalogItemResponse,
  ExerciseLastSessionResponse,
  ExerciseResponse,
  LogSetRequest,
  SessionDetailResponse,
  SessionSetDetailResponse,
  SessionSummaryResponse,
  WorkoutDayResponse,
} from '../api/types';
import {
  EditExerciseModal,
  type EditableExercise,
} from '../components/EditExerciseModal';
import { ErrorBanner } from '../components/ErrorBanner';
import {
  ExerciseLoggerCard,
  type LoggerExercise,
} from '../components/ExerciseLoggerCard';
import { OffDayExerciseModal } from '../components/OffDayExerciseModal';
import { RestTimerBar } from '../components/RestTimerBar';
import {
  SessionActionModal,
  type SessionModalMode,
} from '../components/SessionActionModal';
import { useUser } from '../context/UserContext';
import { formatElapsedSince } from '../utils/format';
import {
  clearPrMetadata,
  loadPrMetadata,
  savePrMetadata,
  type PrBadgeMeta,
} from '../utils/prStorage';

const EMPTY_LOGGED_SETS: SessionSetDetailResponse[] = [];

export function ActiveSessionPage() {
  const { sessionId: sessionIdParam } = useParams<{ sessionId: string }>();
  const navigate = useNavigate();
  const { currentUser } = useUser();

  const sessionId = Number(sessionIdParam);
  const validSessionId = Number.isInteger(sessionId) && sessionId > 0;

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<ApiError | Error | null>(null);
  const [session, setSession] = useState<SessionDetailResponse | null>(null);
  const [templateExercises, setTemplateExercises] = useState<
    ExerciseLastSessionResponse[]
  >([]);
  const [extraExercises, setExtraExercises] = useState<LoggerExercise[]>([]);
  const [prMetadata, setPrMetadata] = useState<Record<number, PrBadgeMeta>>({});

  const [deletingSetIds, setDeletingSetIds] = useState<Set<number>>(
    () => new Set(),
  );
  const [restTriggerCount, setRestTriggerCount] = useState(0);
  const [autoRestTimer, setAutoRestTimer] = useState(true);
  const [nowMs, setNowMs] = useState<number>(() => Date.now());

  // Off-day exercise picker state
  const [pickerOpen, setPickerOpen] = useState(false);
  const [catalogLoading, setCatalogLoading] = useState(false);
  const [catalogExercises, setCatalogExercises] = useState<
    ExerciseCatalogItemResponse[]
  >([]);

  // Mid-session Edit Exercise modal state
  const [editingExercise, setEditingExercise] =
    useState<EditableExercise | null>(null);
  const [editExerciseFocusNotes, setEditExerciseFocusNotes] = useState(false);
  const [workoutDays, setWorkoutDays] = useState<WorkoutDayResponse[]>([]);
  const [workoutDaysLoading, setWorkoutDaysLoading] = useState(false);
  const [exerciseDayOverrides, setExerciseDayOverrides] = useState<
    Record<number, number>
  >({});
  const [archivedExerciseIds, setArchivedExerciseIds] = useState<Set<number>>(
    () => new Set(),
  );

  // Complete / Abandon / Summary modal state
  const [modalMode, setModalMode] = useState<SessionModalMode>(null);
  const [modalSubmitting, setModalSubmitting] = useState(false);
  const [completedSummary, setCompletedSummary] =
    useState<SessionSummaryResponse | null>(null);

  const loadReqSeqRef = useRef(0);
  const loadedSessionIdRef = useRef<number | null>(null);
  const extraExercisesRef = useRef<LoggerExercise[]>([]);
  const prMetadataRef = useRef<Record<number, PrBadgeMeta>>({});
  const deletingSetIdsRef = useRef<Set<number>>(new Set());

  useEffect(() => {
    extraExercisesRef.current = extraExercises;
  }, [extraExercises]);

  const hydrateBenchmarksForOffDay = useCallback(
    async (
      exerciseId: number,
      homeWorkoutDayId: number,
      targetSessionId: number,
    ) => {
      try {
        const lastDay = await api.getWorkoutDayLastSession(homeWorkoutDayId);
        if (loadedSessionIdRef.current !== targetSessionId) {
          return;
        }
        const match = lastDay.exercises.find((e) => e.id === exerciseId);
        if (!match) {
          return;
        }
        setExtraExercises((prev) =>
          prev.map((item) =>
            item.id === exerciseId
              ? {
                  ...item,
                  defaultNotes: match.defaultNotes,
                  lastPerformedAt: match.lastPerformedAt,
                  lastSessionSets: match.sets,
                }
              : item,
          ),
        );
      } catch {
        // Non-blocking: off-day logging still works without last-session benchmarks
      }
    },
    [],
  );

  const loadSession = useCallback(async (options?: { preserveError?: boolean }) => {
    const reqId = ++loadReqSeqRef.current;
    const isSessionChange = loadedSessionIdRef.current !== sessionId;
    if (isSessionChange) {
      loadedSessionIdRef.current = validSessionId ? sessionId : null;
      extraExercisesRef.current = [];
      prMetadataRef.current = {};
      deletingSetIdsRef.current = new Set();
      setSession(null);
      setTemplateExercises([]);
      setExtraExercises([]);
      setPrMetadata({});
      setDeletingSetIds(new Set());
      setExerciseDayOverrides({});
      setArchivedExerciseIds(new Set());
      setRestTriggerCount(0);
      setPickerOpen(false);
      setEditingExercise(null);
      setEditExerciseFocusNotes(false);
      setModalMode(null);
      setCompletedSummary(null);
    }

    if (!validSessionId) {
      setLoading(false);
      setError(new Error('Invalid session ID in URL.'));
      return;
    }

    setLoading(true);
    if (!options?.preserveError) {
      setError(null);
    }

    try {
      const detail = await api.getSessionDetail(sessionId);
      if (reqId !== loadReqSeqRef.current) {
        return;
      }
      setSession(detail);
      setExerciseDayOverrides({});
      setArchivedExerciseIds(new Set());
      if (detail.status !== 'IN_PROGRESS') {
        clearPrMetadata(sessionId);
        prMetadataRef.current = {};
        setPrMetadata({});
      } else {
        const loadedPr = loadPrMetadata(sessionId);
        prMetadataRef.current = loadedPr;
        setPrMetadata(loadedPr);
      }

      // Load template day's exercises + last-session benchmarks
      let templateList: ExerciseLastSessionResponse[] = [];
      try {
        const dayLast = await api.getWorkoutDayLastSession(detail.workoutDayId);
        if (reqId !== loadReqSeqRef.current) {
          return;
        }
        templateList = dayLast.exercises;
      } catch {
        if (reqId !== loadReqSeqRef.current) {
          return;
        }
        // Fallback if the historical workout day was later deactivated
        templateList = [];
      }
      setTemplateExercises(templateList);

      // Reconstruct any off-day exercises already logged in this session (reload recovery)
      const templateIds = new Set(templateList.map((e) => e.id));
      const seenOffDay = new Map<number, LoggerExercise>();
      for (const s of detail.sets) {
        if (!templateIds.has(s.exerciseId) && !seenOffDay.has(s.exerciseId)) {
          seenOffDay.set(s.exerciseId, {
            id: s.exerciseId,
            name: s.exerciseName,
            muscleGroup: s.muscleGroup,
            equipmentType: s.equipmentType,
            defaultNotes: null,
            lastPerformedAt: null,
            lastSessionSets: [],
            isOffDay: true,
          });
        }
      }

      const preservedExtras = isSessionChange
        ? []
        : extraExercisesRef.current.filter((ex) => !templateIds.has(ex.id));

      const offDayExerciseIds = new Set<number>(seenOffDay.keys());
      for (const ex of preservedExtras) {
        offDayExerciseIds.add(ex.id);
      }

      if (offDayExerciseIds.size > 0) {
        const initialExtras = Array.from(seenOffDay.values());
        setExtraExercises((prev) => {
          if (isSessionChange) {
            return initialExtras;
          }
          const prevById = new Map(prev.map((ex) => [ex.id, ex]));
          const merged = new Map<number, LoggerExercise>();
          for (const ex of initialExtras) {
            const existing = prevById.get(ex.id);
            merged.set(
              ex.id,
              existing
                ? {
                    ...existing,
                    name: ex.name,
                    muscleGroup: ex.muscleGroup,
                    equipmentType: ex.equipmentType,
                    isOffDay: true,
                  }
                : ex,
            );
          }
          for (const ex of prev) {
            if (!templateIds.has(ex.id) && !merged.has(ex.id)) {
              merged.set(ex.id, ex);
            }
          }
          return Array.from(merged.values());
        });

        // Enrich reloaded/resynced off-day exercises with defaultNotes & last-session benchmarks
        try {
          const catalog = await api.listExercises();
          if (reqId !== loadReqSeqRef.current) {
            return;
          }
          setCatalogExercises(catalog);
          const catalogById = new Map(catalog.map((c) => [c.id, c]));

          // Compute unique home workout days synchronously (no side effects inside setState)
          const daysToFetch = new Set<number>();
          for (const exerciseId of offDayExerciseIds) {
            const cat = catalogById.get(exerciseId);
            if (cat) {
              daysToFetch.add(cat.workoutDayId);
            }
          }

          setExtraExercises((prev) =>
            prev.map((ex) => {
              const cat = catalogById.get(ex.id);
              if (!cat) {
                return {
                  ...ex,
                  isArchived: true,
                };
              }
              return {
                ...ex,
                name: cat.name,
                muscleGroup: cat.muscleGroup,
                equipmentType: cat.equipmentType,
                defaultNotes: cat.defaultNotes,
                homeWorkoutDayId: cat.workoutDayId,
                homeWorkoutDayName: cat.workoutDayName,
                isArchived: false,
              };
            }),
          );

          await Promise.all(
            Array.from(daysToFetch).map(async (dayId) => {
              try {
                const dayData = await api.getWorkoutDayLastSession(dayId);
                if (reqId !== loadReqSeqRef.current) {
                  return;
                }
                const byId = new Map(dayData.exercises.map((e) => [e.id, e]));
                setExtraExercises((prev) =>
                  prev.map((ex) => {
                    const match = byId.get(ex.id);
                    return match
                      ? {
                          ...ex,
                          defaultNotes: match.defaultNotes,
                          lastPerformedAt: match.lastPerformedAt,
                          lastSessionSets: match.sets,
                        }
                      : ex;
                  }),
                );
              } catch {
                // Ignore non-critical benchmark enrichment error
              }
            }),
          );
        } catch {
          // Ignore non-critical catalog enrichment error
        }
      } else {
        setExtraExercises([]);
      }
    } catch (err: unknown) {
      if (reqId !== loadReqSeqRef.current) {
        return;
      }
      setError(
        err instanceof Error ? err : new Error('Failed to load session.'),
      );
    } finally {
      if (reqId === loadReqSeqRef.current) {
        setLoading(false);
      }
    }
  }, [sessionId, validSessionId]);

  useEffect(() => {
    void loadSession();
  }, [loadSession]);

  // Live session elapsed timer
  useEffect(() => {
    if (!session || session.status !== 'IN_PROGRESS') {
      return;
    }
    const id = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, [session]);

  const loggerExercises: LoggerExercise[] = useMemo(() => {
    const primary: LoggerExercise[] = templateExercises.map((ex) => ({
      id: ex.id,
      name: ex.name,
      muscleGroup: ex.muscleGroup,
      equipmentType: ex.equipmentType,
      defaultNotes: ex.defaultNotes,
      lastPerformedAt: ex.lastPerformedAt,
      lastSessionSets: ex.sets,
      isOffDay: false,
      homeWorkoutDayId:
        exerciseDayOverrides[ex.id] ?? session?.workoutDayId ?? null,
      isArchived: archivedExerciseIds.has(ex.id),
    }));
    const primaryIds = new Set(primary.map((e) => e.id));
    const extras = extraExercises
      .filter((e) => !primaryIds.has(e.id))
      .map((ex) => ({
        ...ex,
        homeWorkoutDayId:
          exerciseDayOverrides[ex.id] ?? ex.homeWorkoutDayId ?? null,
        isArchived: ex.isArchived || archivedExerciseIds.has(ex.id),
      }));
    return [...primary, ...extras];
  }, [
    templateExercises,
    extraExercises,
    exerciseDayOverrides,
    archivedExerciseIds,
    session?.workoutDayId,
  ]);

  const muscleGroupSuggestions = useMemo(() => {
    const merged = new Set<string>();
    for (const ex of catalogExercises) {
      merged.add(ex.muscleGroup);
    }
    for (const ex of loggerExercises) {
      merged.add(ex.muscleGroup);
    }
    return Array.from(merged).sort((a, b) => a.localeCompare(b));
  }, [catalogExercises, loggerExercises]);

  const existingExerciseIds = useMemo(
    () => new Set(loggerExercises.map((e) => e.id)),
    [loggerExercises],
  );

  const setsByExercise = useMemo(() => {
    const map = new Map<number, SessionSetDetailResponse[]>();
    if (!session) {
      return map;
    }
    for (const set of session.sets) {
      const list = map.get(set.exerciseId) ?? [];
      list.push(set);
      map.set(set.exerciseId, list);
    }
    return map;
  }, [session]);

  async function handleOpenOffDayPicker() {
    setPickerOpen(true);
    const shouldShowSpinner = catalogExercises.length === 0;
    if (shouldShowSpinner) {
      setCatalogLoading(true);
    }
    try {
      const list = await api.listExercises();
      setCatalogExercises(list);
    } catch (err: unknown) {
      if (shouldShowSpinner) {
        setError(
          err instanceof Error
            ? err
            : new Error('Failed to load exercise catalog.'),
        );
        setPickerOpen(false);
      }
    } finally {
      if (shouldShowSpinner) {
        setCatalogLoading(false);
      }
    }
  }

  function handleAddOffDayExercise(ex: ExerciseCatalogItemResponse) {
    if (existingExerciseIds.has(ex.id)) {
      return;
    }
    setExtraExercises((prev) => [
      ...prev,
      {
        id: ex.id,
        name: ex.name,
        muscleGroup: ex.muscleGroup,
        equipmentType: ex.equipmentType,
        defaultNotes: ex.defaultNotes,
        lastPerformedAt: null,
        lastSessionSets: [],
        isOffDay: true,
        homeWorkoutDayId: ex.workoutDayId,
        homeWorkoutDayName: ex.workoutDayName,
      },
    ]);
    void hydrateBenchmarksForOffDay(ex.id, ex.workoutDayId, sessionId);
  }

  function handleOpenEditExercise(
    exercise: LoggerExercise,
    options?: { focusNotes?: boolean },
  ) {
    setEditingExercise({
      id: exercise.id,
      workoutDayId: exercise.homeWorkoutDayId ?? null,
      name: exercise.name,
      muscleGroup: exercise.muscleGroup,
      equipmentType: exercise.equipmentType,
      defaultNotes: exercise.defaultNotes,
    });
    setEditExerciseFocusNotes(Boolean(options?.focusNotes));

    if (workoutDays.length === 0 && !workoutDaysLoading) {
      setWorkoutDaysLoading(true);
      void api
        .getWorkoutDays()
        .then((days) => setWorkoutDays(days))
        .catch(() => {
          // Non-blocking: editing notes/details still works without day dropdown
        })
        .finally(() => setWorkoutDaysLoading(false));
    }

    if (catalogExercises.length === 0) {
      void api
        .listExercises()
        .then((items) => setCatalogExercises(items))
        .catch(() => {
          // Non-blocking: muscle group suggestions remain optional
        });
    }
  }

  function handleExerciseUpdated(updated: ExerciseResponse) {
    const newDayName = workoutDays.find(
      (d) => d.id === updated.workoutDayId,
    )?.name;

    // Update in-place so ExerciseLoggerCard state (unsaved inputs) & RestTimerBar never reset
    setExerciseDayOverrides((prev) => ({
      ...prev,
      [updated.id]: updated.workoutDayId,
    }));

    setTemplateExercises((prev) =>
      prev.map((ex) =>
        ex.id === updated.id
          ? {
              ...ex,
              name: updated.name,
              muscleGroup: updated.muscleGroup,
              equipmentType: updated.equipmentType,
              defaultNotes: updated.defaultNotes,
            }
          : ex,
      ),
    );

    setExtraExercises((prev) =>
      prev.map((ex) =>
        ex.id === updated.id
          ? {
              ...ex,
              name: updated.name,
              muscleGroup: updated.muscleGroup,
              equipmentType: updated.equipmentType,
              defaultNotes: updated.defaultNotes,
              homeWorkoutDayId: updated.workoutDayId,
              homeWorkoutDayName: newDayName ?? ex.homeWorkoutDayName,
            }
          : ex,
      ),
    );

    setCatalogExercises((prev) =>
      prev.map((item) =>
        item.id === updated.id
          ? {
              ...item,
              workoutDayId: updated.workoutDayId,
              workoutDayName: newDayName ?? item.workoutDayName,
              name: updated.name,
              muscleGroup: updated.muscleGroup,
              equipmentType: updated.equipmentType,
              defaultNotes: updated.defaultNotes,
              isActive: updated.isActive,
            }
          : item,
      ),
    );

    setSession((prev) =>
      prev
        ? {
            ...prev,
            sets: prev.sets.map((s) =>
              s.exerciseId === updated.id
                ? {
                    ...s,
                    exerciseName: updated.name,
                    muscleGroup: updated.muscleGroup,
                    equipmentType: updated.equipmentType,
                  }
                : s,
            ),
          }
        : prev,
    );
  }

  function handleExerciseArchived(archived: ExerciseResponse) {
    // Immediately hide from Off-Day Exercise Picker
    setCatalogExercises((prev) => prev.filter((item) => item.id !== archived.id));

    const hasLoggedSets = (setsByExercise.get(archived.id)?.length ?? 0) > 0;
    if (hasLoggedSets) {
      // Keep card mounted in read-only mode so logged sets remain visible/undoable
      setArchivedExerciseIds((prev) => {
        const next = new Set(prev);
        next.add(archived.id);
        return next;
      });
    } else {
      // Remove card cleanly without unmounting sibling cards or RestTimerBar
      setTemplateExercises((prev) => prev.filter((ex) => ex.id !== archived.id));
      setExtraExercises((prev) => prev.filter((ex) => ex.id !== archived.id));
    }
  }

  async function handleLogSet(
    exercise: LoggerExercise,
    payload: LogSetRequest,
  ): Promise<boolean> {
    if (!session) {
      return false;
    }
    setError(null);

    try {
      const saved = await api.logSet(session.id, payload);
      const newSetDetail: SessionSetDetailResponse = {
        id: saved.id,
        exerciseId: saved.exerciseId,
        exerciseName: exercise.name,
        muscleGroup: exercise.muscleGroup,
        equipmentType: exercise.equipmentType,
        setNumber: saved.setNumber,
        weightLbs: saved.weightLbs,
        reps: saved.reps,
        durationSeconds: saved.durationSeconds,
        loggedAt: saved.loggedAt,
      };

      setSession((prev) =>
        prev ? { ...prev, sets: [...prev.sets, newSetDetail] } : prev,
      );

      if (loadedSessionIdRef.current === session.id) {
        const updatedPr: Record<number, PrBadgeMeta> = {
          ...prMetadataRef.current,
          [saved.id]: {
            isPersonalRecord: saved.isPersonalRecord,
            estimated1Rm: saved.estimated1Rm,
          },
        };
        prMetadataRef.current = updatedPr;
        setPrMetadata(updatedPr);
        savePrMetadata(session.id, updatedPr);
      }

      setRestTriggerCount((c) => c + 1);
      return true;
    } catch (err: unknown) {
      if (err instanceof ApiError && err.status === 409) {
        setError(err);
        await loadSession({ preserveError: true });
      } else {
        setError(err instanceof Error ? err : new Error('Failed to log set.'));
      }
      return false;
    }
  }

  async function handleDeleteSet(setId: number) {
    if (!session || deletingSetIdsRef.current.has(setId)) {
      return;
    }
    const targetSessionId = session.id;
    const activeDeleteSet = deletingSetIdsRef.current;
    activeDeleteSet.add(setId);
    setDeletingSetIds((prev) => {
      const next = new Set(prev);
      next.add(setId);
      return next;
    });
    setError(null);

    try {
      await api.deleteSet(targetSessionId, setId);
      if (loadedSessionIdRef.current !== targetSessionId) {
        return;
      }
      setSession((prev) =>
        prev
          ? { ...prev, sets: prev.sets.filter((s) => s.id !== setId) }
          : prev,
      );
      if (setId in prMetadataRef.current) {
        const nextPr = { ...prMetadataRef.current };
        delete nextPr[setId];
        prMetadataRef.current = nextPr;
        setPrMetadata(nextPr);
        savePrMetadata(targetSessionId, nextPr);
      }
    } catch (err: unknown) {
      if (loadedSessionIdRef.current !== targetSessionId) {
        return;
      }
      if (err instanceof ApiError && (err.status === 409 || err.status === 404)) {
        setError(err);
        await loadSession({ preserveError: true });
      } else {
        setError(
          err instanceof Error ? err : new Error('Failed to undo set.'),
        );
      }
    } finally {
      activeDeleteSet.delete(setId);
      if (deletingSetIdsRef.current !== activeDeleteSet) {
        return;
      }
      setDeletingSetIds((prev) => {
        if (!prev.has(setId)) {
          return prev;
        }
        const next = new Set(prev);
        next.delete(setId);
        return next;
      });
    }
  }

  async function handleConfirmComplete(notes: string) {
    if (!session) {
      return;
    }
    setModalSubmitting(true);
    setError(null);
    try {
      const summary = await api.completeSession(session.id, { notes });
      clearPrMetadata(session.id);
      prMetadataRef.current = {};
      setCompletedSummary(summary);
      setSession((prev) =>
        prev
          ? {
              ...prev,
              status: summary.status,
              completedAt: summary.completedAt,
              notes: summary.notes,
            }
          : prev,
      );
      setModalMode('summary');
    } catch (err: unknown) {
      setModalMode(null);
      if (err instanceof ApiError && err.status === 409) {
        setError(err);
        await loadSession({ preserveError: true });
      } else {
        setError(
          err instanceof Error ? err : new Error('Failed to complete session.'),
        );
      }
    } finally {
      setModalSubmitting(false);
    }
  }

  async function handleConfirmAbandon(notes: string) {
    if (!session) {
      return;
    }
    setModalSubmitting(true);
    setError(null);
    try {
      await api.abandonSession(session.id, { notes });
      clearPrMetadata(session.id);
      prMetadataRef.current = {};
      navigate('/', { replace: true });
    } catch (err: unknown) {
      setModalMode(null);
      if (err instanceof ApiError && err.status === 409) {
        setError(err);
        await loadSession({ preserveError: true });
      } else {
        setError(
          err instanceof Error ? err : new Error('Failed to abandon session.'),
        );
      }
    } finally {
      setModalSubmitting(false);
    }
  }

  const isInProgress = session?.status === 'IN_PROGRESS';

  return (
    <div className="min-h-dvh bg-slate-950 pb-12 text-slate-100">
      {/* Sticky Session Header */}
      <header className="sticky top-0 z-20 border-b border-slate-800/90 bg-slate-950/95 backdrop-blur-md">
        <div className="mx-auto flex max-w-lg items-center justify-between gap-2 px-3 py-3">
          <div className="flex min-w-0 items-center gap-2">
            <button
              type="button"
              onClick={() => navigate('/')}
              aria-label="Back"
              className="flex min-h-10 min-w-10 shrink-0 items-center justify-center rounded-xl border border-slate-800 bg-slate-900 text-slate-200 transition hover:bg-slate-800 active:scale-95"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>

            <div className="min-w-0">
              <h1 className="truncate text-sm font-bold text-white">
                {session?.workoutDayName ?? 'Active Session'}
              </h1>
              {session ? (
                <div className="mt-0.5 flex min-w-0 items-center gap-1.5 text-xs text-slate-400">
                  {isInProgress ? (
                    <span className="inline-flex shrink-0 items-center gap-1 font-mono font-semibold text-emerald-400 tabular-nums">
                      <Clock className="h-3 w-3" />
                      {formatElapsedSince(session.startedAt, nowMs)}
                    </span>
                  ) : (
                    <span className="shrink-0 font-semibold uppercase text-amber-300">
                      {session.status}
                    </span>
                  )}
                  <span className="shrink-0">·</span>
                  <span className="shrink-0">
                    {session.sets.length}{' '}
                    {session.sets.length === 1 ? 'set' : 'sets'}
                  </span>
                  {currentUser && (
                    <>
                      <span className="shrink-0">·</span>
                      <span
                        className="inline-flex min-w-0 items-center gap-1 text-slate-300"
                        title={`Active profile: ${currentUser.name}`}
                      >
                        <User className="h-3 w-3 shrink-0 text-emerald-400/80" />
                        <span className="truncate">{currentUser.name}</span>
                      </span>
                    </>
                  )}
                </div>
              ) : (
                currentUser && (
                  <div className="mt-0.5 inline-flex max-w-full items-center gap-1 text-xs text-slate-400">
                    <User className="h-3 w-3 shrink-0 text-emerald-400/80" />
                    <span className="truncate">{currentUser.name}</span>
                  </div>
                )
              )}
            </div>
          </div>

          {isInProgress && (
            <div className="flex shrink-0 items-center gap-1.5">
              <button
                type="button"
                onClick={() => setModalMode('abandon')}
                aria-label="Abandon workout"
                className="flex min-h-10 min-w-10 items-center justify-center rounded-xl border border-rose-500/30 bg-rose-500/10 text-rose-300 transition hover:bg-rose-500/20 active:scale-95"
              >
                <XCircle className="h-5 w-5" />
              </button>
              <button
                type="button"
                onClick={() => setModalMode('complete')}
                className="inline-flex min-h-10 items-center gap-1.5 rounded-xl bg-emerald-500 px-3.5 text-sm font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-95"
              >
                <CheckCircle2 className="h-4 w-4" />
                Finish
              </button>
            </div>
          )}
        </div>
      </header>

      <main className="mx-auto max-w-lg space-y-4 px-4 pt-4">
        <ErrorBanner
          error={error}
          onRetry={() => void loadSession()}
          onDismiss={() => setError(null)}
        />

        {loading ? (
          <div className="space-y-3 py-4">
            <div className="h-24 animate-pulse rounded-2xl bg-slate-900" />
            <div className="h-56 animate-pulse rounded-2xl bg-slate-900" />
            <div className="h-56 animate-pulse rounded-2xl bg-slate-900" />
          </div>
        ) : !session ? (
          <section className="rounded-2xl border border-slate-800 bg-slate-900/70 p-6 text-center">
            <h2 className="text-base font-bold text-white">
              Session not found
            </h2>
            <p className="mt-1 text-sm text-slate-400">
              This workout session could not be loaded.
            </p>
            <button
              type="button"
              onClick={() => navigate('/')}
              className="mt-4 min-h-11 rounded-xl bg-emerald-500 px-4 text-sm font-bold text-slate-950"
            >
              Back to Rotation Home
            </button>
          </section>
        ) : (
          <>
            {/* Read-only banner if user reloads a finished session */}
            {!isInProgress && (
              <section className="flex items-center justify-between gap-3 rounded-2xl border border-amber-500/40 bg-amber-950/40 p-3.5 text-sm text-amber-100">
                <div>
                  <p className="font-semibold">
                    Session is {session.status.toLowerCase()}
                  </p>
                  <p className="text-xs text-amber-200/80">
                    Viewing logged sets in read-only mode.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => navigate('/')}
                  className="min-h-10 shrink-0 rounded-xl bg-amber-400/20 px-3 text-xs font-bold text-amber-200 hover:bg-amber-400/30"
                >
                  Home
                </button>
              </section>
            )}

            {/* Lightweight Rest Timer */}
            {isInProgress && (
              <RestTimerBar
                triggerCount={restTriggerCount}
                autoStart={autoRestTimer}
                onToggleAutoStart={() => setAutoRestTimer((prev) => !prev)}
              />
            )}

            {/* Exercise Logger Cards */}
            {loggerExercises.length === 0 ? (
              <section className="rounded-2xl border border-slate-800 bg-slate-900/60 p-6 text-center text-sm text-slate-400">
                No exercises assigned to {session.workoutDayName} yet. Use the
                button below to add any exercise from your catalog.
              </section>
            ) : (
              <div className="space-y-4">
                {loggerExercises.map((exercise) => (
                  <ExerciseLoggerCard
                    key={exercise.id}
                    exercise={exercise}
                    loggedSets={
                      setsByExercise.get(exercise.id) ?? EMPTY_LOGGED_SETS
                    }
                    prMetadata={prMetadata}
                    readOnly={!isInProgress}
                    deletingSetIds={deletingSetIds}
                    onLogSet={(payload) => handleLogSet(exercise, payload)}
                    onDeleteSet={handleDeleteSet}
                    onEdit={(opts) => handleOpenEditExercise(exercise, opts)}
                    onViewHistory={() =>
                      navigate(
                        `/history?exerciseId=${exercise.id}&fromSession=${session.id}`,
                      )
                    }
                  />
                ))}
              </div>
            )}

            {/* Off-Day Exercise Picker Button */}
            {isInProgress && (
              <button
                type="button"
                onClick={() => void handleOpenOffDayPicker()}
                className="flex min-h-13 w-full items-center justify-center gap-2 rounded-2xl border border-dashed border-slate-700 bg-slate-900/60 px-4 text-sm font-semibold text-slate-200 transition hover:border-emerald-500/60 hover:text-emerald-300 active:scale-[0.99]"
              >
                <PlusCircle className="h-5 w-5" />
                Add Off-Day Exercise
              </button>
            )}
          </>
        )}
      </main>

      {/* Modals */}
      <OffDayExerciseModal
        open={pickerOpen}
        loading={catalogLoading}
        exercises={catalogExercises}
        existingExerciseIds={existingExerciseIds}
        onClose={() => setPickerOpen(false)}
        onSelect={handleAddOffDayExercise}
      />

      <EditExerciseModal
        open={editingExercise !== null}
        exercise={editingExercise}
        workoutDays={workoutDays}
        workoutDaysLoading={workoutDaysLoading}
        muscleGroupSuggestions={muscleGroupSuggestions}
        focusNotes={editExerciseFocusNotes}
        onClose={() => {
          setEditingExercise(null);
          setEditExerciseFocusNotes(false);
        }}
        onUpdated={handleExerciseUpdated}
        onArchived={handleExerciseArchived}
      />

      <SessionActionModal
        mode={modalMode}
        workoutDayName={session?.workoutDayName ?? ''}
        initialNotes={session?.notes ?? ''}
        totalLoggedSets={session?.sets.length ?? 0}
        submitting={modalSubmitting}
        summary={completedSummary}
        onClose={() => setModalMode(null)}
        onConfirmComplete={handleConfirmComplete}
        onConfirmAbandon={handleConfirmAbandon}
        onDoneSummary={() => navigate('/', { replace: true })}
      />
    </div>
  );
}
