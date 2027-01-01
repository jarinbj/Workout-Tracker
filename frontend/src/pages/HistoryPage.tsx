import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft,
  ChevronDown,
  Dumbbell,
  RefreshCw,
  Search,
  StickyNote,
  TrendingDown,
  TrendingUp,
  X,
} from 'lucide-react';
import { ApiError, api } from '../api/client';
import type {
  ExerciseCatalogItemResponse,
  ExerciseHistoryEntryResponse,
  ExerciseHistoryResponse,
} from '../api/types';
import { BottomNav } from '../components/BottomNav';
import { ErrorBanner } from '../components/ErrorBanner';
import { ProfileSwitcher } from '../components/ProfileSwitcher';
import {
  formatDuration,
  formatDurationDelta,
  formatEquipmentLabel,
  formatRelativeDate,
  formatSessionDate,
  formatVolume,
  formatVolumeDelta,
  formatWeight,
  formatWeightDelta,
} from '../utils/format';

function DeltaBadge({
  label,
  rawDelta,
}: {
  label: string;
  rawDelta: number;
}) {
  const tone =
    rawDelta > 0
      ? 'border-emerald-500/30 bg-emerald-500/15 text-emerald-300'
      : rawDelta < 0
        ? 'border-rose-500/30 bg-rose-500/15 text-rose-300'
        : 'border-slate-700/80 bg-slate-800/80 text-slate-300';

  return (
    <span
      className={`inline-flex items-center gap-0.5 rounded-md border px-1.5 py-0.5 font-mono text-[11px] font-semibold tabular-nums ${tone}`}
    >
      {rawDelta > 0 && <TrendingUp className="h-3 w-3" />}
      {rawDelta < 0 && <TrendingDown className="h-3 w-3" />}
      {label}
    </span>
  );
}

export function HistoryPage() {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  const paramExerciseId = searchParams.get('exerciseId');
  const fromSessionParam = searchParams.get('fromSession');
  const parsedFromSession = fromSessionParam ? Number(fromSessionParam) : null;
  const fromSessionId =
    parsedFromSession !== null &&
    Number.isInteger(parsedFromSession) &&
    parsedFromSession > 0
      ? parsedFromSession
      : null;

  const [catalogLoading, setCatalogLoading] = useState(true);
  const [catalogLoaded, setCatalogLoaded] = useState(false);
  const [catalog, setCatalog] = useState<ExerciseCatalogItemResponse[]>([]);
  const [selectedId, setSelectedId] = useState<number | null>(() => {
    if (!paramExerciseId) {
      return null;
    }
    const n = Number(paramExerciseId);
    return Number.isInteger(n) && n > 0 ? n : null;
  });

  const [historyLoading, setHistoryLoading] = useState(false);
  const [history, setHistory] = useState<ExerciseHistoryResponse | null>(null);
  const [catalogError, setCatalogError] = useState<ApiError | Error | null>(
    null,
  );
  const [historyError, setHistoryError] = useState<ApiError | Error | null>(
    null,
  );

  const [selectorOpen, setSelectorOpen] = useState(false);
  const [query, setQuery] = useState('');
  const catalogReqSeqRef = useRef(0);
  const historyReqSeqRef = useRef(0);

  const loadCatalog = useCallback(async () => {
    const reqId = ++catalogReqSeqRef.current;
    setCatalogLoading(true);
    setCatalogError(null);
    try {
      const items = await api.listExercises();
      if (reqId !== catalogReqSeqRef.current) {
        return;
      }
      setCatalog(items);
      setCatalogLoaded(true);
      setSelectedId((prev) => {
        if (prev !== null) {
          return prev;
        }
        return items.length > 0 ? items[0].id : null;
      });
    } catch (err: unknown) {
      if (reqId !== catalogReqSeqRef.current) {
        return;
      }
      setCatalogError(
        err instanceof Error
          ? err
          : new Error('Failed to load exercise catalog.'),
      );
    } finally {
      if (reqId === catalogReqSeqRef.current) {
        setCatalogLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    void loadCatalog();
  }, [loadCatalog]);

  // Sync URL query param only when ?exerciseId= itself changes
  useEffect(() => {
    if (!paramExerciseId) {
      return;
    }
    const n = Number(paramExerciseId);
    if (Number.isInteger(n) && n > 0) {
      setSelectedId((prev) => (prev === n ? prev : n));
    }
  }, [paramExerciseId]);

  const loadHistory = useCallback(async (exerciseId: number) => {
    const reqId = ++historyReqSeqRef.current;
    setHistoryLoading(true);
    setHistoryError(null);
    try {
      const data = await api.getExerciseHistory(exerciseId);
      if (reqId !== historyReqSeqRef.current) {
        return;
      }
      setHistory(data);
    } catch (err: unknown) {
      if (reqId !== historyReqSeqRef.current) {
        return;
      }
      setHistory(null);
      setHistoryError(
        err instanceof Error
          ? err
          : new Error('Failed to load exercise history.'),
      );
    } finally {
      if (reqId === historyReqSeqRef.current) {
        setHistoryLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (selectedId === null) {
      setHistory(null);
      return;
    }
    void loadHistory(selectedId);
  }, [selectedId, loadHistory]);

  function handleSelectExercise(exerciseId: number) {
    setSelectedId(exerciseId);
    setSelectorOpen(false);
    setQuery('');
    const nextParams = new URLSearchParams(searchParams);
    nextParams.set('exerciseId', String(exerciseId));
    setSearchParams(nextParams, { replace: true });
  }

  const selectedCatalogItem = useMemo(
    () => catalog.find((item) => item.id === selectedId) ?? null,
    [catalog, selectedId],
  );

  const groupedCatalog = useMemo(() => {
    const q = query.trim().toLowerCase();
    const filtered = q
      ? catalog.filter(
          (ex) =>
            ex.name.toLowerCase().includes(q) ||
            ex.muscleGroup.toLowerCase().includes(q) ||
            ex.workoutDayName.toLowerCase().includes(q),
        )
      : catalog;

    const map = new Map<string, ExerciseCatalogItemResponse[]>();
    for (const ex of filtered) {
      const list = map.get(ex.workoutDayName) ?? [];
      list.push(ex);
      map.set(ex.workoutDayName, list);
    }
    return Array.from(map.entries());
  }, [catalog, query]);

  // Backend returns chronological ASC with LAG() deltas; display newest-first
  // while keeping each session's chronological delta intact.
  const entriesNewestFirst: ExerciseHistoryEntryResponse[] = useMemo(() => {
    if (!history) {
      return [];
    }
    return [...history.history].reverse();
  }, [history]);

  const bestTopWeight = useMemo(() => {
    if (!history) {
      return null;
    }
    let max: number | null = null;
    for (const entry of history.history) {
      if (entry.topWeightLbs !== null && (max === null || entry.topWeightLbs > max)) {
        max = entry.topWeightLbs;
      }
    }
    return max;
  }, [history]);

  const bestTopDuration = useMemo(() => {
    if (!history) {
      return null;
    }
    let max: number | null = null;
    for (const entry of history.history) {
      if (
        entry.topDurationSeconds !== null &&
        (max === null || entry.topDurationSeconds > max)
      ) {
        max = entry.topDurationSeconds;
      }
    }
    return max;
  }, [history]);

  const hasAnyWeightedVolume = useMemo(() => {
    if (!history) {
      return false;
    }
    return history.history.some((entry) => entry.totalVolumeLbs > 0);
  }, [history]);

  const isRefreshing = catalogLoading || historyLoading;
  const activeError = catalogError ?? historyError;

  function handleRefresh() {
    if (!catalogLoaded || catalog.length === 0 || selectedId === null) {
      void loadCatalog();
    }
    if (selectedId !== null) {
      void loadHistory(selectedId);
    }
  }

  return (
    <div className="min-h-dvh bg-slate-950 pb-24 text-slate-100">
      {/* Sticky Header */}
      <header className="sticky top-0 z-20 border-b border-slate-800/80 bg-slate-950/90 backdrop-blur-md">
        <div className="mx-auto flex max-w-lg items-center justify-between gap-2 px-4 py-3.5">
          <div className="flex min-w-0 items-center gap-2.5">
            {fromSessionId !== null ? (
              <button
                type="button"
                onClick={() => navigate(`/session/${fromSessionId}`)}
                aria-label="Back to active workout"
                className="flex min-h-10 min-w-10 shrink-0 items-center justify-center rounded-xl border border-emerald-500/40 bg-emerald-500/15 text-emerald-300 transition hover:bg-emerald-500/25 active:scale-95"
              >
                <ArrowLeft className="h-5 w-5" />
              </button>
            ) : (
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-400 ring-1 ring-emerald-500/30">
                <TrendingUp className="h-5 w-5" />
              </div>
            )}
            <div className="min-w-0">
              <h1 className="truncate text-base font-bold tracking-tight text-white">
                Progression History
              </h1>
              <p className="truncate text-xs text-slate-400">
                {fromSessionId !== null
                  ? 'Tap back arrow to return to workout'
                  : 'Cross-day machine trends'}
              </p>
            </div>
          </div>

          <div className="flex shrink-0 items-center gap-2">
            <ProfileSwitcher />
            <button
              type="button"
              onClick={handleRefresh}
              disabled={isRefreshing}
              aria-label="Refresh history"
              className="flex min-h-11 min-w-11 shrink-0 items-center justify-center rounded-xl border border-slate-800 bg-slate-900 text-slate-300 transition hover:bg-slate-800 active:scale-95 disabled:opacity-50"
            >
              <RefreshCw
                className={`h-4 w-4 ${isRefreshing ? 'animate-spin' : ''}`}
              />
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-lg space-y-4 px-4 pt-4">
        <ErrorBanner
          error={activeError}
          onRetry={handleRefresh}
          onDismiss={() => {
            if (catalogError) {
              setCatalogError(null);
            } else {
              setHistoryError(null);
            }
          }}
        />

        {catalogLoading && !catalogLoaded ? (
          <div className="space-y-3 py-4">
            <div className="h-14 animate-pulse rounded-2xl bg-slate-900" />
            <div className="h-28 animate-pulse rounded-2xl bg-slate-900" />
            <div className="h-28 animate-pulse rounded-2xl bg-slate-900" />
          </div>
        ) : !catalogLoaded && catalog.length === 0 ? (
          <section className="rounded-2xl border border-rose-500/30 bg-slate-900/70 p-6 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-rose-500/15 text-rose-300">
              <Dumbbell className="h-6 w-6" />
            </div>
            <h2 className="mt-3 text-lg font-semibold text-white">
              Could not load exercises
            </h2>
            <p className="mt-1.5 text-sm text-slate-400">
              Unable to load your exercise catalog right now. Try again to view
              progression history.
            </p>
            <button
              type="button"
              onClick={handleRefresh}
              className="mt-4 inline-flex min-h-11 items-center gap-2 rounded-xl bg-emerald-500 px-4 text-sm font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98]"
            >
              <RefreshCw className="h-4 w-4" />
              Retry
            </button>
          </section>
        ) : catalog.length === 0 ? (
          <section className="rounded-2xl border border-slate-800 bg-slate-900/70 p-6 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-slate-800 text-slate-400">
              <Dumbbell className="h-6 w-6" />
            </div>
            <h2 className="mt-3 text-lg font-semibold text-white">
              No exercises yet
            </h2>
            <p className="mt-1.5 text-sm text-slate-400">
              Add workout days and machines from the Today tab to start tracking
              progression history.
            </p>
            <button
              type="button"
              onClick={() => navigate('/')}
              className="mt-4 inline-flex min-h-11 items-center gap-2 rounded-xl bg-emerald-500 px-4 text-sm font-bold text-slate-950 transition hover:bg-emerald-400"
            >
              Go to Today
            </button>
          </section>
        ) : (
          <>
            {/* Exercise Selector Trigger */}
            <section aria-label="Exercise selector">
              <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400">
                Select Exercise
              </label>
              <button
                type="button"
                onClick={() => setSelectorOpen(true)}
                className="flex min-h-13 w-full items-center justify-between gap-3 rounded-2xl border border-slate-700/90 bg-slate-900 px-4 py-3 text-left transition hover:border-emerald-500/50 active:scale-[0.99]"
              >
                <div className="min-w-0">
                  <p className="truncate text-sm font-bold text-white">
                    {selectedCatalogItem?.name ??
                      history?.name ??
                      'Choose an exercise'}
                  </p>
                  <p className="mt-0.5 truncate text-xs text-slate-400">
                    {selectedCatalogItem
                      ? `${selectedCatalogItem.muscleGroup} · ${selectedCatalogItem.workoutDayName}`
                      : history
                        ? history.muscleGroup
                        : ''}
                  </p>
                </div>
                <ChevronDown className="h-5 w-5 shrink-0 text-slate-400" />
              </button>
            </section>

            {/* Exercise History Detail */}
            {historyLoading ? (
              <div className="space-y-3">
                <div className="h-24 animate-pulse rounded-2xl bg-slate-900" />
                <div className="h-28 animate-pulse rounded-2xl bg-slate-900" />
                <div className="h-28 animate-pulse rounded-2xl bg-slate-900" />
              </div>
            ) : history ? (
              <>
                {/* Exercise Summary Header */}
                <section className="rounded-2xl border border-slate-800/90 bg-slate-900/80 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <h2 className="text-lg font-bold leading-snug text-white">
                        {history.name}
                      </h2>
                      <p className="mt-0.5 text-xs text-slate-400">
                        {history.muscleGroup}
                        {selectedCatalogItem
                          ? ` · Home: ${selectedCatalogItem.workoutDayName}`
                          : ''}
                      </p>
                    </div>
                    <span className="shrink-0 rounded-lg border border-slate-700/80 bg-slate-800/80 px-2 py-0.5 text-[11px] font-medium text-slate-300">
                      {formatEquipmentLabel(history.equipmentType)}
                    </span>
                  </div>

                  {history.defaultNotes && (
                    <div className="mt-2.5 flex items-start gap-1.5 rounded-xl bg-amber-500/10 px-2.5 py-2 text-xs text-amber-200/90 ring-1 ring-amber-500/20">
                      <StickyNote className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-400" />
                      <span>{history.defaultNotes}</span>
                    </div>
                  )}

                  {entriesNewestFirst.length > 0 && (
                    <div className="mt-3 grid grid-cols-3 gap-2 border-t border-slate-800/80 pt-3 text-center">
                      <div className="rounded-xl bg-slate-950/70 px-2 py-2">
                        <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                          Sessions
                        </p>
                        <p className="mt-0.5 font-mono text-base font-bold text-white tabular-nums">
                          {entriesNewestFirst.length}
                        </p>
                      </div>
                      <div className="rounded-xl bg-slate-950/70 px-2 py-2">
                        {bestTopDuration !== null && !hasAnyWeightedVolume ? (
                          <>
                            <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                              Best Time
                            </p>
                            <p className="mt-0.5 font-mono text-base font-bold text-emerald-300 tabular-nums">
                              {formatDuration(bestTopDuration)}
                            </p>
                            {bestTopWeight !== null && bestTopWeight > 0 && (
                              <p className="mt-0.5 font-mono text-[10px] text-slate-400 tabular-nums">
                                {history.equipmentType === 'BODYWEIGHT'
                                  ? '+'
                                  : ''}
                                {formatWeight(bestTopWeight)} lb top
                              </p>
                            )}
                          </>
                        ) : (
                          <>
                            <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                              Best Top
                            </p>
                            <p className="mt-0.5 font-mono text-base font-bold text-emerald-300 tabular-nums">
                              {bestTopWeight !== null
                                ? `${formatWeight(bestTopWeight)} lb`
                                : '—'}
                            </p>
                            {bestTopDuration !== null && (
                              <p className="mt-0.5 font-mono text-[10px] text-slate-400 tabular-nums">
                                {formatDuration(bestTopDuration)} best
                              </p>
                            )}
                          </>
                        )}
                      </div>
                      <div className="rounded-xl bg-slate-950/70 px-2 py-2">
                        <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                          Last Logged
                        </p>
                        <p className="mt-0.5 truncate text-xs font-semibold text-slate-200">
                          {formatRelativeDate(
                            entriesNewestFirst[0].completedAt,
                          )}
                        </p>
                      </div>
                    </div>
                  )}
                </section>

                {/* Session Entries */}
                {entriesNewestFirst.length === 0 ? (
                  <section className="rounded-2xl border border-slate-800 bg-slate-900/60 p-6 text-center">
                    <p className="text-sm font-semibold text-slate-200">
                      No completed history yet
                    </p>
                    <p className="mt-1 text-xs text-slate-400">
                      Complete a workout with {history.name} to start tracking
                      session-over-session progression.
                    </p>
                  </section>
                ) : (
                  <section aria-label="Completed sessions" className="space-y-3">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                        Sessions (Newest First)
                      </span>
                      <span className="shrink-0 text-xs text-slate-500">
                        vs. prior comparable
                      </span>
                    </div>

                    <ul className="space-y-3">
                      {entriesNewestFirst.map((entry) => {
                        const hasDuration = entry.topDurationSeconds !== null;
                        const isWeighted = entry.topWeightLbs !== null;
                        const hasPositiveWeight =
                          entry.topWeightLbs !== null && entry.topWeightLbs > 0;
                        const hasVolume = entry.totalVolumeLbs > 0;
                        const weightDeltaText = formatWeightDelta(
                          entry.topWeightDeltaLbs,
                        );
                        const volumeDeltaText = formatVolumeDelta(
                          entry.volumeDeltaLbs,
                        );
                        const durationDeltaText = formatDurationDelta(
                          entry.topDurationDeltaSeconds,
                        );
                        const isBaseline =
                          entry.topWeightDeltaLbs === null &&
                          entry.volumeDeltaLbs === null &&
                          entry.topDurationDeltaSeconds === null;
                        const isOffDayLog =
                          selectedCatalogItem !== null &&
                          entry.workoutDayName !==
                            selectedCatalogItem.workoutDayName;

                        return (
                          <li
                            key={entry.sessionId}
                            className="rounded-2xl border border-slate-800/90 bg-slate-900/75 p-4"
                          >
                            <div className="flex items-start justify-between gap-2">
                              <div>
                                <p className="text-sm font-bold text-white">
                                  {formatSessionDate(entry.completedAt)}
                                </p>
                                <p className="text-xs text-slate-400">
                                  {formatRelativeDate(entry.completedAt)}
                                </p>
                              </div>

                              <div className="flex flex-wrap items-center justify-end gap-1.5">
                                <span
                                  className={`rounded-lg border px-2 py-0.5 text-[11px] font-semibold ${
                                    isOffDayLog
                                      ? 'border-violet-500/40 bg-violet-500/15 text-violet-200'
                                      : 'border-slate-700/80 bg-slate-800/80 text-slate-300'
                                  }`}
                                >
                                  {entry.workoutDayName}
                                </span>
                                {isBaseline && (
                                  <span className="rounded-lg border border-slate-700/80 bg-slate-800/60 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-slate-400">
                                    Baseline
                                  </span>
                                )}
                              </div>
                            </div>

                            {hasDuration ? (
                              <div className="mt-3 space-y-2.5 border-t border-slate-800/80 pt-3">
                                <div className="grid grid-cols-3 gap-2">
                                  <div>
                                    <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                                      Sets
                                    </p>
                                    <p className="mt-0.5 font-mono text-sm font-bold text-white tabular-nums">
                                      {entry.setCount}
                                    </p>
                                  </div>

                                  <div>
                                    <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                                      Best Time
                                    </p>
                                    <p className="mt-0.5 font-mono text-sm font-bold text-white tabular-nums">
                                      {formatDuration(entry.topDurationSeconds)}
                                    </p>
                                    {durationDeltaText !== null &&
                                      entry.topDurationDeltaSeconds !== null && (
                                        <div className="mt-1">
                                          <DeltaBadge
                                            label={durationDeltaText}
                                            rawDelta={
                                              entry.topDurationDeltaSeconds
                                            }
                                          />
                                        </div>
                                      )}
                                  </div>

                                  <div>
                                    <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                                      Total Time
                                    </p>
                                    <p className="mt-0.5 font-mono text-sm font-bold text-white tabular-nums">
                                      {formatDuration(
                                        entry.totalDurationSeconds,
                                      )}
                                    </p>
                                  </div>
                                </div>

                                {(hasPositiveWeight || hasVolume) && (
                                  <div className="flex flex-wrap gap-6 border-t border-slate-800/60 pt-2.5">
                                    {hasPositiveWeight && (
                                      <div>
                                        <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                                          Top Weight
                                        </p>
                                        <div className="mt-0.5 flex items-center gap-1.5">
                                          <span className="font-mono text-sm font-bold text-white tabular-nums">
                                            {formatWeight(entry.topWeightLbs)}{' '}
                                            lb
                                          </span>
                                          {weightDeltaText !== null &&
                                            entry.topWeightDeltaLbs !== null && (
                                              <DeltaBadge
                                                label={weightDeltaText}
                                                rawDelta={
                                                  entry.topWeightDeltaLbs
                                                }
                                              />
                                            )}
                                        </div>
                                      </div>
                                    )}

                                    {hasVolume && (
                                      <div>
                                        <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                                          Volume
                                        </p>
                                        <div className="mt-0.5 flex items-center gap-1.5">
                                          <span className="font-mono text-sm font-bold text-white tabular-nums">
                                            {formatVolume(entry.totalVolumeLbs)}{' '}
                                            lb
                                          </span>
                                          {volumeDeltaText !== null &&
                                            entry.volumeDeltaLbs !== null && (
                                              <DeltaBadge
                                                label={volumeDeltaText}
                                                rawDelta={entry.volumeDeltaLbs}
                                              />
                                            )}
                                        </div>
                                      </div>
                                    )}
                                  </div>
                                )}
                              </div>
                            ) : isWeighted ? (
                              <div className="mt-3 grid grid-cols-3 gap-2 border-t border-slate-800/80 pt-3">
                                <div>
                                  <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                                    Sets
                                  </p>
                                  <p className="mt-0.5 font-mono text-sm font-bold text-white tabular-nums">
                                    {entry.setCount}
                                  </p>
                                </div>

                                <div>
                                  <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                                    Top Weight
                                  </p>
                                  <p className="mt-0.5 font-mono text-sm font-bold text-white tabular-nums">
                                    {formatWeight(entry.topWeightLbs)} lb
                                  </p>
                                  {weightDeltaText !== null &&
                                    entry.topWeightDeltaLbs !== null && (
                                      <div className="mt-1">
                                        <DeltaBadge
                                          label={weightDeltaText}
                                          rawDelta={entry.topWeightDeltaLbs}
                                        />
                                      </div>
                                    )}
                                </div>

                                <div>
                                  <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                                    Volume
                                  </p>
                                  <p className="mt-0.5 font-mono text-sm font-bold text-white tabular-nums">
                                    {formatVolume(entry.totalVolumeLbs)} lb
                                  </p>
                                  {volumeDeltaText !== null &&
                                    entry.volumeDeltaLbs !== null && (
                                      <div className="mt-1">
                                        <DeltaBadge
                                          label={volumeDeltaText}
                                          rawDelta={entry.volumeDeltaLbs}
                                        />
                                      </div>
                                    )}
                                </div>
                              </div>
                            ) : (
                              <div className="mt-3 flex items-center justify-between border-t border-slate-800/80 pt-3 text-xs">
                                <span className="font-mono text-sm font-bold text-white tabular-nums">
                                  {entry.setCount}{' '}
                                  {entry.setCount === 1 ? 'set' : 'sets'}{' '}
                                  logged
                                </span>
                                <span className="text-slate-400">
                                  Unweighted / bodyweight
                                </span>
                              </div>
                            )}
                          </li>
                        );
                      })}
                    </ul>
                  </section>
                )}
              </>
            ) : null}
          </>
        )}
      </main>

      {/* Searchable Exercise Selector Sheet */}
      {selectorOpen && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Choose exercise"
          className="fixed inset-0 z-40 flex items-end justify-center bg-slate-950/80 backdrop-blur-sm sm:items-center"
        >
          <div className="flex max-h-[85dvh] w-full max-w-lg flex-col rounded-t-3xl border border-slate-800 bg-slate-900 shadow-2xl sm:rounded-3xl">
            <div className="flex items-center justify-between border-b border-slate-800 px-4 py-3.5">
              <div>
                <h2 className="text-base font-bold text-white">
                  Choose Exercise
                </h2>
                <p className="text-xs text-slate-400">
                  {catalog.length} active{' '}
                  {catalog.length === 1 ? 'exercise' : 'exercises'}
                </p>
              </div>
              <button
                type="button"
                onClick={() => {
                  setSelectorOpen(false);
                  setQuery('');
                }}
                aria-label="Close exercise selector"
                className="flex min-h-10 min-w-10 items-center justify-center rounded-xl bg-slate-800 text-slate-300 transition hover:bg-slate-700"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="border-b border-slate-800/80 px-4 py-3">
              <div className="relative">
                <Search className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  type="search"
                  placeholder="Search machine, muscle, or day…"
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                  className="min-h-11 w-full rounded-xl border border-slate-700 bg-slate-950 pr-3 pl-10 text-sm text-white placeholder:text-slate-500 focus:border-emerald-500 focus:outline-none"
                />
              </div>
            </div>

            <div className="flex-1 overflow-y-auto px-4 py-3">
              {groupedCatalog.length === 0 ? (
                <p className="py-10 text-center text-sm text-slate-400">
                  No matching exercises found.
                </p>
              ) : (
                <div className="space-y-4">
                  {groupedCatalog.map(([dayName, items]) => (
                    <div key={dayName}>
                      <h3 className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-400">
                        {dayName}
                      </h3>
                      <ul className="space-y-1.5">
                        {items.map((ex) => {
                          const isCurrent = ex.id === selectedId;
                          return (
                            <li key={ex.id}>
                              <button
                                type="button"
                                onClick={() => handleSelectExercise(ex.id)}
                                className={`flex min-h-12 w-full items-center justify-between gap-3 rounded-xl border px-3.5 py-2.5 text-left transition active:scale-[0.99] ${
                                  isCurrent
                                    ? 'border-emerald-500/60 bg-emerald-500/15 text-emerald-100'
                                    : 'border-slate-800 bg-slate-950/70 text-slate-100 hover:border-slate-700 hover:bg-slate-800/70'
                                }`}
                              >
                                <div className="min-w-0">
                                  <p className="truncate text-sm font-semibold">
                                    {ex.name}
                                  </p>
                                  <p className="text-xs text-slate-400">
                                    {ex.muscleGroup} ·{' '}
                                    {formatEquipmentLabel(ex.equipmentType)}
                                  </p>
                                </div>
                                {isCurrent && (
                                  <span className="shrink-0 rounded-md bg-emerald-500/20 px-2 py-0.5 text-[11px] font-bold text-emerald-300">
                                    Viewing
                                  </span>
                                )}
                              </button>
                            </li>
                          );
                        })}
                      </ul>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      <BottomNav />
    </div>
  );
}
