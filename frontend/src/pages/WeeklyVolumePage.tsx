import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  BarChart3,
  Calendar,
  ChevronLeft,
  ChevronRight,
  RefreshCw,
} from 'lucide-react';
import { ApiError, api } from '../api/client';
import type { WeeklyVolumeResponse } from '../api/types';
import { BottomNav } from '../components/BottomNav';
import { ErrorBanner } from '../components/ErrorBanner';
import { ProfileSwitcher } from '../components/ProfileSwitcher';
import {
  formatVolume,
  formatWeekRange,
  parseIsoDateUtc,
  shiftIsoDate,
  toIsoDateUtc,
} from '../utils/format';

function getBrowserTimeZone(): string {
  try {
    const resolved = Intl.DateTimeFormat().resolvedOptions().timeZone;
    if (resolved && resolved.trim().length > 0) {
      return resolved.trim();
    }
  } catch {
    // Fallback to UTC in restricted environments
  }
  return 'UTC';
}

function snapToMonday(isoDate: string): string | null {
  const parsed = parseIsoDateUtc(isoDate);
  if (!parsed) {
    return null;
  }
  const day = parsed.getUTCDay(); // 0 = Sun, 1 = Mon, ... 6 = Sat
  const diffToMonday = day === 0 ? -6 : 1 - day;
  parsed.setUTCDate(parsed.getUTCDate() + diffToMonday);
  return toIsoDateUtc(parsed);
}

export function WeeklyVolumePage() {
  const browserTimeZone = useMemo(() => getBrowserTimeZone(), []);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<ApiError | Error | null>(null);
  const [data, setData] = useState<WeeklyVolumeResponse | null>(null);

  // Undefined on first load so the backend resolves the canonical local Monday
  const [selectedWeekStart, setSelectedWeekStart] = useState<
    string | undefined
  >(undefined);
  const [currentWeekStart, setCurrentWeekStart] = useState<string | null>(null);
  const [hideZeroSets, setHideZeroSets] = useState(false);
  const requestSeqRef = useRef(0);
  const dateInputRef = useRef<HTMLInputElement | null>(null);

  const loadVolume = useCallback(
    async (weekStart: string | undefined, minSets: number) => {
      const reqId = ++requestSeqRef.current;
      setLoading(true);
      setError(null);
      try {
        const res = await api.getWeeklyVolume({
          weekStart,
          minSets,
          timeZone: browserTimeZone,
        });
        if (reqId !== requestSeqRef.current) {
          return;
        }
        setData(res);
        if (weekStart === undefined) {
          setCurrentWeekStart(res.weekStart);
        }
      } catch (err: unknown) {
        if (reqId !== requestSeqRef.current) {
          return;
        }
        setError(
          err instanceof Error
            ? err
            : new Error('Failed to load weekly volume.'),
        );
      } finally {
        if (reqId === requestSeqRef.current) {
          setLoading(false);
        }
      }
    },
    [browserTimeZone],
  );

  useEffect(() => {
    void loadVolume(selectedWeekStart, hideZeroSets ? 1 : 0);
  }, [selectedWeekStart, hideZeroSets, loadVolume]);

  const activeWeekStart = selectedWeekStart ?? data?.weekStart ?? null;
  const isCurrentWeek =
    activeWeekStart !== null &&
    currentWeekStart !== null &&
    activeWeekStart === currentWeekStart;
  const canGoNext =
    activeWeekStart !== null &&
    currentWeekStart !== null &&
    activeWeekStart < currentWeekStart;

  const totals = useMemo(() => {
    if (!data) {
      return { totalSets: 0, totalVolume: 0, trainedGroups: 0, maxSets: 1 };
    }
    let totalSets = 0;
    let totalVolume = 0;
    let trainedGroups = 0;
    let maxSets = 0;
    for (const group of data.muscleGroups) {
      totalSets += group.totalSets;
      totalVolume += group.totalVolumeLbs;
      if (group.totalSets > 0) {
        trainedGroups += 1;
      }
      if (group.totalSets > maxSets) {
        maxSets = group.totalSets;
      }
    }
    return {
      totalSets,
      totalVolume,
      trainedGroups,
      maxSets: Math.max(maxSets, 1),
    };
  }, [data]);

  function handlePrevWeek() {
    if (!activeWeekStart) {
      return;
    }
    setSelectedWeekStart(shiftIsoDate(activeWeekStart, -7));
  }

  function handleNextWeek() {
    if (!activeWeekStart || !canGoNext) {
      return;
    }
    const next = shiftIsoDate(activeWeekStart, 7);
    if (currentWeekStart && next > currentWeekStart) {
      setSelectedWeekStart(currentWeekStart);
    } else {
      setSelectedWeekStart(next);
    }
  }

  function handlePickDate(rawDate: string) {
    if (!rawDate) {
      return;
    }
    const monday = snapToMonday(rawDate);
    if (!monday) {
      return;
    }
    if (currentWeekStart && monday > currentWeekStart) {
      setSelectedWeekStart(currentWeekStart);
    } else {
      setSelectedWeekStart(monday);
    }
  }

  return (
    <div className="min-h-dvh bg-slate-950 pb-24 text-slate-100">
      {/* Sticky Header */}
      <header className="sticky top-0 z-20 border-b border-slate-800/80 bg-slate-950/90 backdrop-blur-md">
        <div className="mx-auto flex max-w-lg items-center justify-between gap-2 px-4 py-3.5">
          <div className="flex min-w-0 items-center gap-2.5">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-400 ring-1 ring-emerald-500/30">
              <BarChart3 className="h-5 w-5" />
            </div>
            <div className="min-w-0">
              <h1 className="truncate text-base font-bold tracking-tight text-white">
                Weekly Volume
              </h1>
              <p className="truncate text-xs text-slate-400">
                Sets &amp; tonnage per muscle group
              </p>
            </div>
          </div>

          <div className="flex shrink-0 items-center gap-2">
            <ProfileSwitcher />
            <button
              type="button"
              onClick={() =>
                void loadVolume(selectedWeekStart, hideZeroSets ? 1 : 0)
              }
              disabled={loading}
              aria-label="Refresh weekly volume"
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
          onRetry={() =>
            void loadVolume(selectedWeekStart, hideZeroSets ? 1 : 0)
          }
          onDismiss={() => setError(null)}
        />

        {/* Week Navigation Card */}
        <section
          aria-label="Week selector"
          className="rounded-2xl border border-slate-800/90 bg-slate-900/80 p-3.5"
        >
          <div className="flex items-center justify-between gap-2">
            <button
              type="button"
              onClick={handlePrevWeek}
              disabled={!activeWeekStart || loading}
              aria-label="Previous week"
              className="flex min-h-11 min-w-11 shrink-0 items-center justify-center rounded-xl border border-slate-800 bg-slate-950 text-slate-200 transition hover:bg-slate-800 active:scale-95 disabled:opacity-40"
            >
              <ChevronLeft className="h-5 w-5" />
            </button>

            <div className="min-w-0 text-center">
              <p className="truncate text-sm font-bold text-white">
                {activeWeekStart
                  ? formatWeekRange(activeWeekStart)
                  : 'Loading week…'}
              </p>
              <p className="mt-0.5 text-[11px] text-slate-400">
                {isCurrentWeek
                  ? 'Current Week (Mon–Sun)'
                  : activeWeekStart
                    ? `Mon ${activeWeekStart}`
                    : ''}
              </p>
            </div>

            <button
              type="button"
              onClick={handleNextWeek}
              disabled={!canGoNext || loading}
              aria-label="Next week"
              className="flex min-h-11 min-w-11 shrink-0 items-center justify-center rounded-xl border border-slate-800 bg-slate-950 text-slate-200 transition hover:bg-slate-800 active:scale-95 disabled:opacity-40"
            >
              <ChevronRight className="h-5 w-5" />
            </button>
          </div>

          <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-800/80 pt-3">
            <label
              onClick={() => {
                try {
                  dateInputRef.current?.showPicker?.();
                } catch {
                  // Fallback to native input click behavior
                }
              }}
              className="relative inline-flex min-h-9 cursor-pointer items-center gap-1.5 rounded-lg border border-slate-700/80 bg-slate-950 px-2.5 text-xs font-medium text-slate-300 transition hover:border-slate-600"
            >
              <Calendar className="h-3.5 w-3.5 text-emerald-400" />
              <span>Pick week</span>
              <input
                ref={dateInputRef}
                type="date"
                aria-label="Jump to week containing date"
                value={activeWeekStart ?? ''}
                max={
                  currentWeekStart
                    ? shiftIsoDate(currentWeekStart, 6)
                    : undefined
                }
                onChange={(e) => handlePickDate(e.target.value)}
                className="absolute inset-0 cursor-pointer opacity-0"
              />
            </label>

            <div className="flex items-center gap-2">
              {!isCurrentWeek && currentWeekStart && (
                <button
                  type="button"
                  onClick={() => setSelectedWeekStart(currentWeekStart)}
                  className="min-h-9 rounded-lg border border-emerald-500/40 bg-emerald-500/15 px-2.5 text-xs font-semibold text-emerald-300 transition hover:bg-emerald-500/25 active:scale-95"
                >
                  This Week
                </button>
              )}

              <button
                type="button"
                onClick={() => setHideZeroSets((prev) => !prev)}
                aria-pressed={hideZeroSets}
                className={`min-h-9 rounded-lg border px-2.5 text-xs font-semibold transition active:scale-95 ${
                  hideZeroSets
                    ? 'border-emerald-500/50 bg-emerald-500/15 text-emerald-200'
                    : 'border-slate-700/80 bg-slate-950 text-slate-300 hover:border-slate-600'
                }`}
              >
                {hideZeroSets ? 'Trained Only' : 'All Groups'}
              </button>
            </div>
          </div>
        </section>

        {/* Weekly Summary Strip */}
        {loading && !data ? (
          <div className="space-y-3">
            <div className="h-20 animate-pulse rounded-2xl bg-slate-900" />
            <div className="h-20 animate-pulse rounded-2xl bg-slate-900" />
            <div className="h-20 animate-pulse rounded-2xl bg-slate-900" />
          </div>
        ) : data ? (
          <>
            <section className="grid grid-cols-3 gap-2.5 text-center">
              <div className="rounded-2xl border border-slate-800/90 bg-slate-900/75 px-3 py-3">
                <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                  Total Sets
                </p>
                <p className="mt-1 font-mono text-xl font-bold text-white tabular-nums">
                  {totals.totalSets}
                </p>
              </div>
              <div className="rounded-2xl border border-slate-800/90 bg-slate-900/75 px-3 py-3">
                <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                  Volume
                </p>
                <p className="mt-1 font-mono text-lg font-bold text-emerald-300 tabular-nums">
                  {formatVolume(totals.totalVolume)}
                  <span className="ml-0.5 text-xs font-medium text-emerald-400/80">
                    lb
                  </span>
                </p>
              </div>
              <div className="rounded-2xl border border-slate-800/90 bg-slate-900/75 px-3 py-3">
                <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                  Trained
                </p>
                <p className="mt-1 font-mono text-xl font-bold text-white tabular-nums">
                  {totals.trainedGroups}
                  {!hideZeroSets && data.muscleGroups.length > 0 && (
                    <span className="text-sm font-normal text-slate-400">
                      /{data.muscleGroups.length}
                    </span>
                  )}
                </p>
              </div>
            </section>

            {/* Muscle Group Breakdown */}
            {data.muscleGroups.length === 0 ? (
              <section className="rounded-2xl border border-slate-800 bg-slate-900/60 p-6 text-center">
                <p className="text-sm font-semibold text-slate-200">
                  {hideZeroSets
                    ? 'No sets logged this week'
                    : 'No active muscle groups yet'}
                </p>
                <p className="mt-1 text-xs text-slate-400">
                  {hideZeroSets
                    ? 'Switch to All Groups or navigate to another week to see past volume.'
                    : 'Add exercises to your rotation catalog to track weekly muscle volume.'}
                </p>
                {hideZeroSets && (
                  <button
                    type="button"
                    onClick={() => setHideZeroSets(false)}
                    className="mt-3.5 inline-flex min-h-10 items-center rounded-xl bg-slate-800 px-3.5 text-xs font-semibold text-slate-200 hover:bg-slate-700"
                  >
                    Show All Groups
                  </button>
                )}
              </section>
            ) : (
              <section aria-label="Muscle group volume" className="space-y-2.5">
                <ul className="space-y-2.5">
                  {data.muscleGroups.map((group) => {
                    const isZero = group.totalSets === 0;
                    const barPercent = isZero
                      ? 0
                      : Math.max(
                          6,
                          Math.round((group.totalSets / totals.maxSets) * 100),
                        );

                    return (
                      <li
                        key={group.muscleGroup}
                        className={`rounded-2xl border p-4 transition ${
                          isZero
                            ? 'border-slate-800/60 bg-slate-900/40'
                            : 'border-slate-800/90 bg-slate-900/80'
                        }`}
                      >
                        <div className="flex items-baseline justify-between gap-2">
                          <h2
                            className={`text-sm font-bold ${
                              isZero ? 'text-slate-400' : 'text-white'
                            }`}
                          >
                            {group.muscleGroup}
                          </h2>
                          <div className="flex items-baseline gap-2.5 font-mono tabular-nums">
                            <span
                              className={`text-sm font-bold ${
                                isZero ? 'text-slate-500' : 'text-emerald-300'
                              }`}
                            >
                              {group.totalSets}{' '}
                              <span className="font-sans text-xs font-medium text-slate-400">
                                {group.totalSets === 1 ? 'set' : 'sets'}
                              </span>
                            </span>
                            <span
                              className={`text-xs ${
                                isZero ? 'text-slate-600' : 'text-slate-300'
                              }`}
                            >
                              {formatVolume(group.totalVolumeLbs)} lb
                            </span>
                          </div>
                        </div>

                        <div className="mt-2.5 h-2 w-full overflow-hidden rounded-full bg-slate-800/90">
                          <div
                            className={`h-full rounded-full transition-all duration-300 ${
                              isZero ? 'bg-slate-700' : 'bg-emerald-500'
                            }`}
                            style={{ width: `${barPercent}%` }}
                          />
                        </div>
                      </li>
                    );
                  })}
                </ul>
              </section>
            )}
          </>
        ) : null}
      </main>

      <BottomNav />
    </div>
  );
}
