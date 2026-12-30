import { useEffect, useRef, useState } from 'react';
import { Archive, Check, Loader2, X } from 'lucide-react';
import { ApiError, api } from '../api/client';
import type {
  EquipmentType,
  ExerciseResponse,
  UpdateExerciseRequest,
  WorkoutDayResponse,
} from '../api/types';
import { EQUIPMENT_TYPES, formatEquipmentLabel } from '../utils/format';
import { useEscapeKey } from '../utils/useEscapeKey';
import { ErrorBanner } from './ErrorBanner';

export interface EditableExercise {
  id: number;
  workoutDayId: number | null;
  name: string;
  muscleGroup: string;
  equipmentType: EquipmentType;
  defaultNotes: string | null;
}

interface EditExerciseModalProps {
  open: boolean;
  exercise: EditableExercise | null;
  workoutDays: WorkoutDayResponse[];
  workoutDaysLoading?: boolean;
  muscleGroupSuggestions: string[];
  focusNotes?: boolean;
  onClose: () => void;
  onUpdated: (exercise: ExerciseResponse) => void;
  onArchived: (exercise: ExerciseResponse) => void;
}

export function EditExerciseModal({
  open,
  exercise,
  workoutDays,
  workoutDaysLoading = false,
  muscleGroupSuggestions,
  focusNotes = false,
  onClose,
  onUpdated,
  onArchived,
}: EditExerciseModalProps) {
  const [workoutDayId, setWorkoutDayId] = useState<string>('');
  const [name, setName] = useState('');
  const [muscleGroup, setMuscleGroup] = useState('');
  const [equipmentType, setEquipmentType] = useState<EquipmentType>('MACHINE');
  const [defaultNotes, setDefaultNotes] = useState('');

  const [submitting, setSubmitting] = useState(false);
  const [archiving, setArchiving] = useState(false);
  const [confirmArchive, setConfirmArchive] = useState(false);
  const [apiError, setApiError] = useState<ApiError | Error | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const notesRef = useRef<HTMLTextAreaElement | null>(null);
  const formRef = useRef<HTMLFormElement | null>(null);

  useEffect(() => {
    if (!open || !exercise) {
      return;
    }
    setWorkoutDayId(
      exercise.workoutDayId !== null ? String(exercise.workoutDayId) : '',
    );
    setName(exercise.name);
    setMuscleGroup(exercise.muscleGroup);
    setEquipmentType(exercise.equipmentType);
    setDefaultNotes(exercise.defaultNotes ?? '');
    setConfirmArchive(false);
    setApiError(null);
    setFieldErrors({});
  }, [open, exercise]);

  useEffect(() => {
    if (!open || !exercise || !focusNotes) {
      return;
    }
    const timer = window.setTimeout(() => {
      const el = notesRef.current;
      if (el) {
        el.focus();
        const len = el.value.length;
        el.setSelectionRange(len, len);
      }
    }, 30);
    return () => window.clearTimeout(timer);
  }, [open, exercise, focusNotes]);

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

  useEscapeKey(open && Boolean(exercise) && !busy, handleClose);

  if (!open || !exercise) {
    return null;
  }

  const trimmedName = name.trim();
  const trimmedMuscle = muscleGroup.trim();
  const trimmedNotes = defaultNotes.trim();
  const initialNotes = (exercise.defaultNotes ?? '').trim();
  const parsedDayId = workoutDayId.trim() === '' ? null : Number(workoutDayId);

  const dayChanged =
    parsedDayId !== null &&
    Number.isInteger(parsedDayId) &&
    parsedDayId > 0 &&
    parsedDayId !== exercise.workoutDayId;

  const hasChanges =
    dayChanged ||
    trimmedName !== exercise.name ||
    trimmedMuscle !== exercise.muscleGroup ||
    equipmentType !== exercise.equipmentType ||
    trimmedNotes !== initialNotes;

  const currentDayInList =
    exercise.workoutDayId !== null &&
    workoutDays.some((d) => d.id === exercise.workoutDayId);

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
    if (busy || !exercise) {
      return;
    }

    const localErrors: Record<string, string> = {};

    if (!trimmedName) {
      localErrors.name = 'Exercise name is required.';
    } else if (trimmedName.length > 120) {
      localErrors.name = 'Name must be 120 characters or fewer.';
    }

    if (!trimmedMuscle) {
      localErrors.muscleGroup = 'Muscle group is required.';
    } else if (trimmedMuscle.length > 60) {
      localErrors.muscleGroup = 'Muscle group must be 60 characters or fewer.';
    }

    if (
      workoutDayId.trim() !== '' &&
      (parsedDayId === null || !Number.isInteger(parsedDayId) || parsedDayId <= 0)
    ) {
      localErrors.workoutDayId = 'Select a valid workout day.';
    }

    if (Object.keys(localErrors).length > 0) {
      setFieldErrors(localErrors);
      setApiError(null);
      return;
    }

    const payload: UpdateExerciseRequest = {};
    if (dayChanged && parsedDayId !== null) {
      payload.workoutDayId = parsedDayId;
    }
    if (trimmedName !== exercise.name) {
      payload.name = trimmedName;
    }
    if (trimmedMuscle !== exercise.muscleGroup) {
      payload.muscleGroup = trimmedMuscle;
    }
    if (equipmentType !== exercise.equipmentType) {
      payload.equipmentType = equipmentType;
    }
    if (trimmedNotes !== initialNotes) {
      // Sending "" explicitly clears default_notes to NULL on the backend
      payload.defaultNotes = trimmedNotes;
    }

    if (Object.keys(payload).length === 0) {
      onClose();
      return;
    }

    setSubmitting(true);
    setFieldErrors({});
    setApiError(null);

    try {
      const updated = await api.updateExercise(exercise.id, payload);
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
          err instanceof Error ? err : new Error('Failed to update exercise.'),
        );
      }
    } finally {
      setSubmitting(false);
    }
  }

  async function handleConfirmArchive() {
    if (busy || !exercise) {
      return;
    }

    setArchiving(true);
    setApiError(null);
    setFieldErrors({});

    try {
      const archived = await api.updateExercise(exercise.id, {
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
          err instanceof Error ? err : new Error('Failed to archive exercise.'),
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
      aria-label={`Edit ${exercise.name}`}
      className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/80 backdrop-blur-sm sm:items-center"
    >
      <div className="flex max-h-[90dvh] w-full max-w-lg flex-col rounded-t-3xl border border-slate-800 bg-slate-900 shadow-2xl sm:rounded-3xl">
        <div className="flex items-center justify-between border-b border-slate-800 px-5 py-4">
          <div className="min-w-0 pr-2">
            <h2 className="truncate text-base font-bold text-white">
              Edit Exercise
            </h2>
            <p className="truncate text-xs text-slate-400">
              Update pin settings, details, or archive {exercise.name}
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

          {/* Machine Settings / Notes placed prominently for quick gym pin edits */}
          <div>
            <div className="mb-1.5 flex items-center justify-between gap-2">
              <label
                htmlFor="edit-exercise-default-notes"
                className="block text-xs font-semibold uppercase tracking-wider text-amber-300"
              >
                Machine Settings / Pin Notes
              </label>
              {defaultNotes.length > 0 && (
                <button
                  type="button"
                  onClick={() => {
                    setDefaultNotes('');
                    clearFieldError('defaultNotes');
                  }}
                  className="text-xs font-semibold text-slate-400 transition hover:text-rose-300"
                >
                  Clear notes
                </button>
              )}
            </div>
            <textarea
              ref={notesRef}
              id="edit-exercise-default-notes"
              rows={2}
              placeholder="e.g., Seat pin 4, back pad 2, rope attachment"
              value={defaultNotes}
              onChange={(e) => {
                setDefaultNotes(e.target.value);
                clearFieldError('defaultNotes');
              }}
              className="w-full rounded-xl border border-amber-500/40 bg-slate-950 p-3 text-sm text-white placeholder:text-slate-500 focus:border-amber-400 focus:outline-none"
            />
            <p className="mt-1 text-[11px] text-slate-400">
              Leave blank to clear saved machine settings.
            </p>
          </div>

          <div>
            <label
              htmlFor="edit-exercise-name"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Exercise / Machine Name
            </label>
            <input
              id="edit-exercise-name"
              type="text"
              maxLength={120}
              placeholder="e.g., Cable Face Pull"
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
              htmlFor="edit-exercise-muscle-group"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Muscle Group
            </label>
            <input
              id="edit-exercise-muscle-group"
              type="text"
              list="edit-muscle-group-suggestions"
              maxLength={60}
              placeholder="e.g., Chest, Back, Quads, Shoulders"
              value={muscleGroup}
              onChange={(e) => {
                setMuscleGroup(e.target.value);
                clearFieldError('muscleGroup');
              }}
              className={`min-h-12 w-full rounded-xl border bg-slate-950 px-3.5 text-sm text-white placeholder:text-slate-500 focus:outline-none ${
                fieldErrors.muscleGroup
                  ? 'border-rose-500 focus:border-rose-400'
                  : 'border-slate-700 focus:border-emerald-500'
              }`}
            />
            <datalist id="edit-muscle-group-suggestions">
              {muscleGroupSuggestions.map((mg) => (
                <option key={mg} value={mg} />
              ))}
            </datalist>
            {fieldErrors.muscleGroup && (
              <p className="mt-1 text-xs font-medium text-rose-400">
                {fieldErrors.muscleGroup}
              </p>
            )}
          </div>

          <div>
            <span className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400">
              Equipment Type
            </span>
            <div className="grid grid-cols-3 gap-1.5">
              {EQUIPMENT_TYPES.map((type) => {
                const selected = equipmentType === type;
                return (
                  <button
                    key={type}
                    type="button"
                    onClick={() => {
                      setEquipmentType(type);
                      clearFieldError('equipmentType');
                    }}
                    className={`min-h-10 rounded-xl border px-2 text-xs font-semibold transition active:scale-95 ${
                      selected
                        ? 'border-emerald-500/60 bg-emerald-500/15 text-emerald-200'
                        : 'border-slate-800 bg-slate-950 text-slate-300 hover:border-slate-700'
                    }`}
                  >
                    {formatEquipmentLabel(type)}
                  </button>
                );
              })}
            </div>
            {fieldErrors.equipmentType && (
              <p className="mt-1 text-xs font-medium text-rose-400">
                {fieldErrors.equipmentType}
              </p>
            )}
          </div>

          {(workoutDays.length > 0 || workoutDaysLoading) && (
            <div>
              <label
                htmlFor="edit-exercise-workout-day"
                className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
              >
                Primary Workout Day
              </label>
              <select
                id="edit-exercise-workout-day"
                disabled={workoutDaysLoading && workoutDays.length === 0}
                value={workoutDayId}
                onChange={(e) => {
                  setWorkoutDayId(e.target.value);
                  clearFieldError('workoutDayId');
                }}
                className={`min-h-12 w-full rounded-xl border bg-slate-950 px-3.5 text-sm text-white focus:outline-none disabled:opacity-60 ${
                  fieldErrors.workoutDayId
                    ? 'border-rose-500 focus:border-rose-400'
                    : 'border-slate-700 focus:border-emerald-500'
                }`}
              >
                {workoutDays.length === 0 ? (
                  <option value={workoutDayId}>Loading workout days…</option>
                ) : (
                  <>
                    {!currentDayInList && (
                      <option value={workoutDayId}>
                        Keep current primary day
                      </option>
                    )}
                    {workoutDays.map((day) => (
                      <option key={day.id} value={day.id}>
                        #{day.rotationOrder} · {day.name}
                      </option>
                    ))}
                  </>
                )}
              </select>
              {fieldErrors.workoutDayId && (
                <p className="mt-1 text-xs font-medium text-rose-400">
                  {fieldErrors.workoutDayId}
                </p>
              )}
            </div>
          )}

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
                Archive Exercise
              </button>
            ) : (
              <div className="space-y-3 rounded-2xl border border-rose-500/40 bg-rose-950/35 p-3.5">
                <div className="space-y-1 text-xs">
                  <p className="font-semibold text-rose-200">
                    Archive &ldquo;{exercise.name}&rdquo;?
                  </p>
                  <p className="text-rose-100/80">
                    This hides the machine from active workout lists. All past
                    logged sets, progression history, and PRs are preserved.
                  </p>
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
