import { useEffect, useState } from 'react';
import {
  Check,
  Loader2,
  Pencil,
  Plus,
  StickyNote,
  Trash2,
  TrendingUp,
  Trophy,
} from 'lucide-react';
import type {
  EquipmentType,
  LastSessionSetResponse,
  LogSetRequest,
  SessionSetDetailResponse,
} from '../api/types';
import {
  formatCompactSet,
  formatEquipmentLabel,
  formatLoggedSet,
  formatRelativeDate,
  formatWeight,
} from '../utils/format';
import type { PrBadgeMeta } from '../utils/prStorage';

export interface LoggerExercise {
  id: number;
  name: string;
  muscleGroup: string;
  equipmentType: EquipmentType;
  defaultNotes: string | null;
  lastPerformedAt: string | null;
  lastSessionSets: LastSessionSetResponse[];
  isOffDay: boolean;
  homeWorkoutDayId?: number | null;
  homeWorkoutDayName?: string;
  isArchived?: boolean;
}

interface ExerciseLoggerCardProps {
  exercise: LoggerExercise;
  loggedSets: SessionSetDetailResponse[];
  prMetadata: Record<number, PrBadgeMeta>;
  readOnly: boolean;
  deletingSetId: number | null;
  onLogSet: (payload: LogSetRequest) => Promise<boolean>;
  onDeleteSet: (setId: number) => Promise<void>;
  onEdit?: (options?: { focusNotes?: boolean }) => void;
  onViewHistory?: () => void;
}

const MAX_WEIGHT_LBS = 9999.99;
const MAX_REPS = 10_000;
const MAX_DURATION_SECONDS = 86_400;
const MAX_DURATION_MINUTES = 1_440;
const WHOLE_NUMBER_RE = /^\d+$/;
const PLAIN_DECIMAL_RE = /^(?:\d+(?:\.\d*)?|\.\d+)$/;
const WEIGHT_DECIMAL_RE = /^(?:\d+(?:\.\d{1,2})?|\.\d{1,2})$/;

function parseWholeNumber(raw: string): number | null {
  const trimmed = raw.trim();
  if (!WHOLE_NUMBER_RE.test(trimmed)) {
    return null;
  }
  const parsed = Number(trimmed);
  if (!Number.isSafeInteger(parsed)) {
    return null;
  }
  return parsed;
}

function parseWeightInput(
  raw: string,
  label: string,
): { value: number } | { error: string } {
  const trimmed = raw.trim();
  const parsed = Number(trimmed);
  if (!Number.isFinite(parsed) || parsed < 0) {
    return { error: `${label} must be 0 or greater.` };
  }
  if (!PLAIN_DECIMAL_RE.test(trimmed)) {
    return { error: `${label} must be a valid number.` };
  }
  if (parsed > MAX_WEIGHT_LBS) {
    return { error: `${label} must be 9999.99 lbs or less.` };
  }
  if (!WEIGHT_DECIMAL_RE.test(trimmed)) {
    return { error: `${label} can have at most 2 decimal places.` };
  }
  return { value: parsed };
}

type LogMode = 'reps' | 'time';

function inferLogMode(
  equipmentType: EquipmentType,
  loggedSets: SessionSetDetailResponse[],
  lastSessionSets: LastSessionSetResponse[],
): LogMode {
  if (equipmentType === 'CARDIO') {
    return 'time';
  }
  const source =
    loggedSets.length > 0
      ? loggedSets[loggedSets.length - 1]
      : lastSessionSets.length > 0
        ? lastSessionSets[0]
        : null;
  if (source && source.durationSeconds !== null && source.reps === null) {
    return 'time';
  }
  return 'reps';
}

function getInitialValues(
  equipmentType: EquipmentType,
  loggedSets: SessionSetDetailResponse[],
  lastSessionSets: LastSessionSetResponse[],
) {
  const mode = inferLogMode(equipmentType, loggedSets, lastSessionSets);
  const source =
    loggedSets.length > 0
      ? loggedSets[loggedSets.length - 1]
      : lastSessionSets.length > 0
        ? lastSessionSets[0]
        : null;

  const weight =
    equipmentType !== 'CARDIO' &&
    source?.weightLbs !== null &&
    source?.weightLbs !== undefined &&
    (mode !== 'time' || source.weightLbs > 0)
      ? formatWeight(source.weightLbs)
      : '';

  if (mode === 'time') {
    const totalSec = source?.durationSeconds ?? 0;
    const mins = totalSec > 0 ? Math.floor(totalSec / 60) : '';
    const secs = totalSec > 0 ? totalSec % 60 : '';
    return {
      mode,
      weight,
      reps: '',
      minutes: mins === '' ? '' : String(mins),
      seconds: secs === '' ? '' : String(secs),
    };
  }

  return {
    mode,
    weight,
    reps:
      source?.reps !== null && source?.reps !== undefined
        ? String(source.reps)
        : '',
    minutes: '',
    seconds: '',
  };
}

export function ExerciseLoggerCard({
  exercise,
  loggedSets,
  prMetadata,
  readOnly,
  deletingSetId,
  onLogSet,
  onDeleteSet,
  onEdit,
  onViewHistory,
}: ExerciseLoggerCardProps) {
  const initial = getInitialValues(
    exercise.equipmentType,
    loggedSets,
    exercise.lastSessionSets,
  );

  const [logMode, setLogMode] = useState<LogMode>(initial.mode);
  const [weight, setWeight] = useState(initial.weight);
  const [reps, setReps] = useState(initial.reps);
  const [minutes, setMinutes] = useState(initial.minutes);
  const [seconds, setSeconds] = useState(initial.seconds);
  const [hasEdited, setHasEdited] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [validationError, setValidationError] = useState<string | null>(null);

  // Sync pre-filled inputs and mode from latest logged set or hydrated last-session benchmark
  // as long as the user hasn't typed custom edits or toggled mode manually yet
  const latestSetId =
    loggedSets.length > 0 ? loggedSets[loggedSets.length - 1].id : null;
  const benchmarkCount = exercise.lastSessionSets.length;

  useEffect(() => {
    setValidationError(null);
  }, [exercise.equipmentType]);

  useEffect(() => {
    if (hasEdited) {
      return;
    }
    const next = getInitialValues(
      exercise.equipmentType,
      loggedSets,
      exercise.lastSessionSets,
    );
    const hasSource =
      loggedSets.length > 0 || exercise.lastSessionSets.length > 0;
    if (exercise.equipmentType === 'CARDIO' || hasSource) {
      setLogMode(next.mode);
    }
    setWeight(next.weight);
    setReps(next.reps);
    setMinutes(next.minutes);
    setSeconds(next.seconds);
  }, [
    exercise.equipmentType,
    latestSetId,
    benchmarkCount,
    hasEdited,
    loggedSets,
    exercise.lastSessionSets,
  ]);

  const activeMode: LogMode =
    exercise.equipmentType === 'CARDIO' ? 'time' : logMode;

  function handleModeChange(nextMode: LogMode) {
    if (nextMode === activeMode) {
      return;
    }
    setLogMode(nextMode);
    setHasEdited(true);
    setValidationError(null);
  }

  function adjustWeight(delta: number) {
    setHasEdited(true);
    setValidationError(null);
    const current = weight.trim() === '' ? 0 : Number(weight);
    const safeCurrent = Number.isFinite(current) ? current : 0;
    const next = Math.min(
      MAX_WEIGHT_LBS,
      Math.max(0, Math.round((safeCurrent + delta) * 100) / 100),
    );
    setWeight(formatWeight(next));
  }

  function adjustReps(delta: number) {
    setHasEdited(true);
    setValidationError(null);
    const current = parseWholeNumber(reps) ?? 0;
    const next = Math.min(MAX_REPS, Math.max(1, current + delta));
    setReps(String(next));
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (submitting || readOnly || exercise.isArchived) {
      return;
    }

    setValidationError(null);

    let payload: LogSetRequest;

    if (activeMode === 'time') {
      const m = minutes.trim() === '' ? 0 : parseWholeNumber(minutes);
      const s = seconds.trim() === '' ? 0 : parseWholeNumber(seconds);
      if (m === null || s === null || s > 59) {
        setValidationError('Enter valid whole minutes and seconds (0–59).');
        return;
      }
      if (m > MAX_DURATION_MINUTES || m * 60 + s > MAX_DURATION_SECONDS) {
        setValidationError('Duration must be 24 hours (86,400 seconds) or less.');
        return;
      }
      const totalSeconds = m * 60 + s;
      if (totalSeconds <= 0) {
        setValidationError('Duration must be greater than 0 seconds.');
        return;
      }
      let parsedWeight: number | null = null;
      if (exercise.equipmentType !== 'CARDIO' && weight.trim() !== '') {
        const weightLabel =
          exercise.equipmentType === 'BODYWEIGHT' ? 'Added weight' : 'Weight';
        const weightResult = parseWeightInput(weight, weightLabel);
        if ('error' in weightResult) {
          setValidationError(weightResult.error);
          return;
        }
        parsedWeight = weightResult.value;
      }
      payload = {
        exerciseId: exercise.id,
        weightLbs: parsedWeight,
        reps: null,
        durationSeconds: totalSeconds,
      };
    } else if (exercise.equipmentType === 'BODYWEIGHT') {
      const parsedReps = parseWholeNumber(reps);
      if (parsedReps === null || parsedReps <= 0) {
        setValidationError('Enter a whole number of reps greater than 0.');
        return;
      }
      if (parsedReps > MAX_REPS) {
        setValidationError('Reps must be 10,000 or less.');
        return;
      }
      let parsedWeight: number | null = null;
      if (weight.trim() !== '') {
        const weightResult = parseWeightInput(weight, 'Added weight');
        if ('error' in weightResult) {
          setValidationError(weightResult.error);
          return;
        }
        parsedWeight = weightResult.value;
      }
      payload = {
        exerciseId: exercise.id,
        weightLbs: parsedWeight,
        reps: parsedReps,
        durationSeconds: null,
      };
    } else {
      if (weight.trim() === '') {
        setValidationError('Enter weight in lbs.');
        return;
      }
      const weightResult = parseWeightInput(weight, 'Weight');
      if ('error' in weightResult) {
        setValidationError(weightResult.error);
        return;
      }
      const parsedReps = parseWholeNumber(reps);
      if (parsedReps === null || parsedReps <= 0) {
        setValidationError('Enter a whole number of reps greater than 0.');
        return;
      }
      if (parsedReps > MAX_REPS) {
        setValidationError('Reps must be 10,000 or less.');
        return;
      }
      payload = {
        exerciseId: exercise.id,
        weightLbs: weightResult.value,
        reps: parsedReps,
        durationSeconds: null,
      };
    }

    setSubmitting(true);
    try {
      const ok = await onLogSet(payload);
      if (ok) {
        // Allow next set to stay prefilled cleanly from the just-logged set
        setHasEdited(false);
      }
    } finally {
      setSubmitting(false);
    }
  }

  const nextSetDisplayNumber =
    loggedSets.length > 0
      ? Math.max(...loggedSets.map((s) => s.setNumber)) + 1
      : 1;
  const canEdit = Boolean(onEdit && !readOnly && !exercise.isArchived);
  const effectiveReadOnly = readOnly || Boolean(exercise.isArchived);

  return (
    <article className="rounded-2xl border border-slate-800/90 bg-slate-900/80 p-4 shadow-sm">
      {/* Header */}
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-1.5">
            <h3 className="text-base font-bold leading-snug text-white">
              {exercise.name}
            </h3>
            {exercise.isOffDay && (
              <span className="rounded-md bg-violet-500/20 px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wide text-violet-300 ring-1 ring-violet-500/30">
                Off-Day
              </span>
            )}
            {exercise.isArchived && (
              <span className="rounded-md bg-rose-500/20 px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wide text-rose-300 ring-1 ring-rose-500/30">
                Archived
              </span>
            )}
          </div>
          <p className="mt-0.5 text-xs text-slate-400">
            {exercise.muscleGroup}
            {exercise.isOffDay && exercise.homeWorkoutDayName
              ? ` · ${exercise.homeWorkoutDayName}`
              : ''}
          </p>
        </div>

        <div className="flex shrink-0 items-center gap-1.5">
          {loggedSets.length > 0 && (
            <span className="inline-flex items-center gap-1 rounded-lg bg-emerald-500/15 px-2 py-0.5 text-xs font-semibold text-emerald-300 ring-1 ring-emerald-500/30">
              <Check className="h-3 w-3" />
              {loggedSets.length}
            </span>
          )}
          {canEdit && (
            <button
              type="button"
              onClick={() => onEdit?.()}
              aria-label={`Edit ${exercise.name}`}
              title="Edit exercise or pin settings"
              className="flex h-8 w-8 items-center justify-center rounded-lg border border-slate-700/80 bg-slate-800/80 text-slate-300 transition hover:border-emerald-500/50 hover:text-emerald-300 active:scale-95"
            >
              <Pencil className="h-3.5 w-3.5" />
            </button>
          )}
          {onViewHistory && !exercise.isArchived && (
            <button
              type="button"
              onClick={onViewHistory}
              aria-label={`View progression history for ${exercise.name}`}
              title="View progression history"
              className="flex h-8 w-8 items-center justify-center rounded-lg border border-slate-700/80 bg-slate-800/80 text-slate-300 transition hover:border-emerald-500/50 hover:text-emerald-300 active:scale-95"
            >
              <TrendingUp className="h-4 w-4" />
            </button>
          )}
          <span className="rounded-lg border border-slate-700/80 bg-slate-800/80 px-2 py-0.5 text-[11px] font-medium text-slate-300">
            {formatEquipmentLabel(exercise.equipmentType)}
          </span>
        </div>
      </div>

      {/* Default Machine Notes */}
      {exercise.defaultNotes &&
        (canEdit ? (
          <button
            type="button"
            onClick={() => onEdit?.({ focusNotes: true })}
            aria-label={`Edit machine notes for ${exercise.name}`}
            className="mt-2.5 flex w-full items-start justify-between gap-2 rounded-xl bg-amber-500/10 px-2.5 py-2 text-left text-xs text-amber-200/90 ring-1 ring-amber-500/20 transition hover:bg-amber-500/15 hover:ring-amber-400/40 active:scale-[0.99]"
          >
            <span className="flex items-start gap-1.5">
              <StickyNote className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-400" />
              <span>{exercise.defaultNotes}</span>
            </span>
            <Pencil className="mt-0.5 h-3 w-3 shrink-0 text-amber-400/70" />
          </button>
        ) : (
          <div className="mt-2.5 flex items-start gap-1.5 rounded-xl bg-amber-500/10 px-2.5 py-2 text-xs text-amber-200/90 ring-1 ring-amber-500/20">
            <StickyNote className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-400" />
            <span>{exercise.defaultNotes}</span>
          </div>
        ))}

      {/* Pinned Last-Session Benchmark */}
      <div className="mt-3 rounded-xl bg-slate-950/70 px-3 py-2 ring-1 ring-slate-800/80">
        <div className="flex items-center justify-between text-[11px] text-slate-400">
          <span className="font-semibold uppercase tracking-wider">
            Last Session
          </span>
          <span>{formatRelativeDate(exercise.lastPerformedAt)}</span>
        </div>
        {exercise.lastSessionSets.length > 0 ? (
          <div className="mt-1.5 flex flex-wrap gap-1.5">
            {exercise.lastSessionSets.map((set) => (
              <span
                key={set.setNumber}
                className="rounded-md bg-slate-800/90 px-2 py-0.5 font-mono text-xs text-slate-200 tabular-nums"
              >
                {formatCompactSet(set)}
              </span>
            ))}
          </div>
        ) : (
          <p className="mt-1 text-xs italic text-slate-500">
            No previous completed sets
          </p>
        )}
      </div>

      {/* Logged Sets in This Session */}
      {loggedSets.length > 0 && (
        <div className="mt-3 space-y-1.5">
          {loggedSets.map((set) => {
            const pr = prMetadata[set.id];
            const isDeleting = deletingSetId === set.id;
            return (
              <div
                key={set.id}
                className={`flex items-center justify-between gap-2 rounded-xl border px-3 py-2 ${
                  pr?.isPersonalRecord
                    ? 'border-amber-400/50 bg-amber-500/10'
                    : 'border-slate-800 bg-slate-950/50'
                }`}
              >
                <div className="flex min-w-0 flex-wrap items-center gap-2">
                  <span className="w-11 shrink-0 text-xs font-semibold text-slate-400">
                    Set {set.setNumber}
                  </span>
                  <span className="font-mono text-sm font-bold text-white tabular-nums">
                    {formatLoggedSet(set)}
                  </span>

                  {pr?.isPersonalRecord ? (
                    <span className="inline-flex items-center gap-1 rounded-full bg-amber-400/20 px-2 py-0.5 text-[11px] font-bold text-amber-300 ring-1 ring-amber-400/40">
                      <Trophy className="h-3 w-3" />
                      PR
                      {pr.estimated1Rm !== null
                        ? ` · e1RM ${formatWeight(pr.estimated1Rm)}`
                        : ''}
                    </span>
                  ) : pr && pr.estimated1Rm !== null ? (
                    <span className="text-[11px] text-slate-400">
                      e1RM {formatWeight(pr.estimated1Rm)}
                    </span>
                  ) : null}
                </div>

                {!readOnly && (
                  <button
                    type="button"
                    disabled={isDeleting}
                    onClick={() => void onDeleteSet(set.id)}
                    aria-label={`Undo set ${set.setNumber} for ${exercise.name}`}
                    className="flex min-h-9 min-w-9 shrink-0 items-center justify-center rounded-lg text-slate-400 transition hover:bg-rose-500/15 hover:text-rose-300 active:scale-95 disabled:opacity-50"
                  >
                    {isDeleting ? (
                      <Loader2 className="h-4 w-4 animate-spin" />
                    ) : (
                      <Trash2 className="h-4 w-4" />
                    )}
                  </button>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* Archived Notice */}
      {exercise.isArchived && !readOnly && (
        <p className="mt-3 rounded-xl border border-rose-500/25 bg-rose-950/30 px-3 py-2 text-xs text-rose-200/90">
          Archived — new sets cannot be logged here, while sets already logged
          remain saved.
        </p>
      )}

      {/* Smart Set Logger Form */}
      {!effectiveReadOnly && (
        <form
          onSubmit={(e) => void handleSubmit(e)}
          noValidate
          className="mt-3.5 space-y-2.5"
        >
          {exercise.equipmentType !== 'CARDIO' && (
            <div className="flex items-center justify-between gap-2">
              <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                Log By
              </span>
              <div
                role="group"
                aria-label={`Set mode for ${exercise.name}`}
                className="inline-flex rounded-lg border border-slate-700/80 bg-slate-950 p-0.5"
              >
                <button
                  type="button"
                  aria-pressed={activeMode === 'reps'}
                  onClick={() => handleModeChange('reps')}
                  className={`min-h-8 rounded-md px-3 text-xs font-semibold transition ${
                    activeMode === 'reps'
                      ? 'bg-emerald-500/20 text-emerald-300 ring-1 ring-emerald-500/40'
                      : 'text-slate-400 hover:text-slate-200'
                  }`}
                >
                  Reps
                </button>
                <button
                  type="button"
                  aria-pressed={activeMode === 'time'}
                  onClick={() => handleModeChange('time')}
                  className={`min-h-8 rounded-md px-3 text-xs font-semibold transition ${
                    activeMode === 'time'
                      ? 'bg-emerald-500/20 text-emerald-300 ring-1 ring-emerald-500/40'
                      : 'text-slate-400 hover:text-slate-200'
                  }`}
                >
                  Time
                </button>
              </div>
            </div>
          )}

          {exercise.equipmentType === 'CARDIO' ? (
            <div className="grid grid-cols-2 gap-2.5">
              <div>
                <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  Minutes
                </label>
                <input
                  type="number"
                  inputMode="numeric"
                  min={0}
                  max={MAX_DURATION_MINUTES}
                  step={1}
                  placeholder="20"
                  value={minutes}
                  onChange={(e) => {
                    setHasEdited(true);
                    setValidationError(null);
                    setMinutes(e.target.value);
                  }}
                  className="min-h-12 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 text-center font-mono text-lg font-bold text-white placeholder:text-slate-600 focus:border-emerald-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  Seconds
                </label>
                <input
                  type="number"
                  inputMode="numeric"
                  min={0}
                  max={59}
                  step={1}
                  placeholder="00"
                  value={seconds}
                  onChange={(e) => {
                    setHasEdited(true);
                    setValidationError(null);
                    setSeconds(e.target.value);
                  }}
                  className="min-h-12 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 text-center font-mono text-lg font-bold text-white placeholder:text-slate-600 focus:border-emerald-500 focus:outline-none"
                />
              </div>
            </div>
          ) : activeMode === 'time' ? (
            <div className="grid grid-cols-3 gap-2">
              <div>
                <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  Min
                </label>
                <input
                  type="number"
                  inputMode="numeric"
                  min={0}
                  max={MAX_DURATION_MINUTES}
                  step={1}
                  placeholder="1"
                  aria-label="Minutes"
                  value={minutes}
                  onChange={(e) => {
                    setHasEdited(true);
                    setValidationError(null);
                    setMinutes(e.target.value);
                  }}
                  className="min-h-12 w-full rounded-xl border border-slate-700 bg-slate-950 px-2 text-center font-mono text-lg font-bold text-white placeholder:text-slate-600 focus:border-emerald-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  Sec
                </label>
                <input
                  type="number"
                  inputMode="numeric"
                  min={0}
                  max={59}
                  step={1}
                  placeholder="00"
                  aria-label="Seconds"
                  value={seconds}
                  onChange={(e) => {
                    setHasEdited(true);
                    setValidationError(null);
                    setSeconds(e.target.value);
                  }}
                  className="min-h-12 w-full rounded-xl border border-slate-700 bg-slate-950 px-2 text-center font-mono text-lg font-bold text-white placeholder:text-slate-600 focus:border-emerald-500 focus:outline-none"
                />
              </div>
              <div>
                <label className="mb-1 block truncate text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  {exercise.equipmentType === 'BODYWEIGHT'
                    ? '+ Wt (opt)'
                    : 'Wt (opt)'}
                </label>
                <input
                  type="number"
                  inputMode="decimal"
                  min={0}
                  max={MAX_WEIGHT_LBS}
                  step="any"
                  placeholder={
                    exercise.equipmentType === 'BODYWEIGHT' ? 'BW' : 'Opt'
                  }
                  aria-label={
                    exercise.equipmentType === 'BODYWEIGHT'
                      ? 'Added weight in lbs (optional)'
                      : 'Weight in lbs (optional)'
                  }
                  value={weight}
                  onChange={(e) => {
                    setHasEdited(true);
                    setValidationError(null);
                    setWeight(e.target.value);
                  }}
                  className="min-h-12 w-full rounded-xl border border-slate-700 bg-slate-950 px-2 text-center font-mono text-lg font-bold text-white placeholder:text-slate-600 focus:border-emerald-500 focus:outline-none"
                />
              </div>
            </div>
          ) : exercise.equipmentType === 'BODYWEIGHT' ? (
            <div className="grid grid-cols-2 gap-2.5">
              <div>
                <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  Reps
                </label>
                <div className="flex items-center gap-1">
                  <button
                    type="button"
                    onClick={() => adjustReps(-1)}
                    aria-label="Decrease reps"
                    className="flex min-h-12 w-10 shrink-0 items-center justify-center rounded-xl border border-slate-700 bg-slate-800 text-base font-bold text-slate-200 active:scale-95"
                  >
                    −
                  </button>
                  <input
                    type="number"
                    inputMode="numeric"
                    min={1}
                    max={MAX_REPS}
                    step={1}
                    placeholder="10"
                    value={reps}
                    onChange={(e) => {
                      setHasEdited(true);
                      setValidationError(null);
                      setReps(e.target.value);
                    }}
                    className="min-h-12 min-w-0 flex-1 rounded-xl border border-slate-700 bg-slate-950 px-2 text-center font-mono text-lg font-bold text-white placeholder:text-slate-600 focus:border-emerald-500 focus:outline-none"
                  />
                  <button
                    type="button"
                    onClick={() => adjustReps(1)}
                    aria-label="Increase reps"
                    className="flex min-h-12 w-10 shrink-0 items-center justify-center rounded-xl border border-slate-700 bg-slate-800 text-base font-bold text-slate-200 active:scale-95"
                  >
                    +
                  </button>
                </div>
              </div>
              <div>
                <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  + Weight (opt)
                </label>
                <input
                  type="number"
                  inputMode="decimal"
                  min={0}
                  max={MAX_WEIGHT_LBS}
                  step="any"
                  placeholder="BW"
                  value={weight}
                  onChange={(e) => {
                    setHasEdited(true);
                    setValidationError(null);
                    setWeight(e.target.value);
                  }}
                  className="min-h-12 w-full rounded-xl border border-slate-700 bg-slate-950 px-3 text-center font-mono text-lg font-bold text-white placeholder:text-slate-600 focus:border-emerald-500 focus:outline-none"
                />
              </div>
            </div>
          ) : (
            <div className="grid grid-cols-2 gap-2.5">
              <div>
                <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  Weight (lbs)
                </label>
                <div className="flex items-center gap-1">
                  <button
                    type="button"
                    onClick={() => adjustWeight(-5)}
                    aria-label="Decrease weight by 5 lbs"
                    className="flex min-h-12 w-9 shrink-0 items-center justify-center rounded-xl border border-slate-700 bg-slate-800 text-xs font-bold text-slate-200 active:scale-95"
                  >
                    -5
                  </button>
                  <input
                    type="number"
                    inputMode="decimal"
                    min={0}
                    max={MAX_WEIGHT_LBS}
                    step="any"
                    placeholder="0"
                    value={weight}
                    onChange={(e) => {
                      setHasEdited(true);
                      setValidationError(null);
                      setWeight(e.target.value);
                    }}
                    className="min-h-12 min-w-0 flex-1 rounded-xl border border-slate-700 bg-slate-950 px-1.5 text-center font-mono text-lg font-bold text-white placeholder:text-slate-600 focus:border-emerald-500 focus:outline-none"
                  />
                  <button
                    type="button"
                    onClick={() => adjustWeight(5)}
                    aria-label="Increase weight by 5 lbs"
                    className="flex min-h-12 w-9 shrink-0 items-center justify-center rounded-xl border border-slate-700 bg-slate-800 text-xs font-bold text-slate-200 active:scale-95"
                  >
                    +5
                  </button>
                </div>
              </div>

              <div>
                <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  Reps
                </label>
                <div className="flex items-center gap-1">
                  <button
                    type="button"
                    onClick={() => adjustReps(-1)}
                    aria-label="Decrease reps"
                    className="flex min-h-12 w-9 shrink-0 items-center justify-center rounded-xl border border-slate-700 bg-slate-800 text-base font-bold text-slate-200 active:scale-95"
                  >
                    −
                  </button>
                  <input
                    type="number"
                    inputMode="numeric"
                    min={1}
                    max={MAX_REPS}
                    step={1}
                    placeholder="10"
                    value={reps}
                    onChange={(e) => {
                      setHasEdited(true);
                      setValidationError(null);
                      setReps(e.target.value);
                    }}
                    className="min-h-12 min-w-0 flex-1 rounded-xl border border-slate-700 bg-slate-950 px-1.5 text-center font-mono text-lg font-bold text-white placeholder:text-slate-600 focus:border-emerald-500 focus:outline-none"
                  />
                  <button
                    type="button"
                    onClick={() => adjustReps(1)}
                    aria-label="Increase reps"
                    className="flex min-h-12 w-9 shrink-0 items-center justify-center rounded-xl border border-slate-700 bg-slate-800 text-base font-bold text-slate-200 active:scale-95"
                  >
                    +
                  </button>
                </div>
              </div>
            </div>
          )}

          {validationError && (
            <p className="text-xs font-medium text-rose-400">
              {validationError}
            </p>
          )}

          <button
            type="submit"
            disabled={submitting}
            className="flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-emerald-500/95 px-4 text-sm font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98] disabled:opacity-60"
          >
            {submitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                Logging Set…
              </>
            ) : (
              <>
                <Plus className="h-4 w-4 stroke-[2.5]" />
                Log Set {nextSetDisplayNumber}
              </>
            )}
          </button>
        </form>
      )}
    </article>
  );
}
