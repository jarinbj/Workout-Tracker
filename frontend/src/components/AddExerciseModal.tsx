import { useEffect, useRef, useState } from 'react';
import { Loader2, Plus, X } from 'lucide-react';
import { ApiError, api } from '../api/client';
import type {
  EquipmentType,
  ExerciseResponse,
  WorkoutDayResponse,
} from '../api/types';
import { EQUIPMENT_TYPES, formatEquipmentLabel } from '../utils/format';
import { useEscapeKey } from '../utils/useEscapeKey';
import { ErrorBanner } from './ErrorBanner';

interface AddExerciseModalProps {
  open: boolean;
  workoutDays: WorkoutDayResponse[];
  defaultWorkoutDayId: number | null;
  muscleGroupSuggestions: string[];
  onClose: () => void;
  onCreated: (exercise: ExerciseResponse) => void;
}

export function AddExerciseModal({
  open,
  workoutDays,
  defaultWorkoutDayId,
  muscleGroupSuggestions,
  onClose,
  onCreated,
}: AddExerciseModalProps) {
  const [workoutDayId, setWorkoutDayId] = useState<string>('');
  const [name, setName] = useState('');
  const [muscleGroup, setMuscleGroup] = useState('');
  const [equipmentType, setEquipmentType] = useState<EquipmentType>('MACHINE');
  const [defaultNotes, setDefaultNotes] = useState('');

  const [submitting, setSubmitting] = useState(false);
  const [apiError, setApiError] = useState<ApiError | Error | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const formRef = useRef<HTMLFormElement | null>(null);

  useEffect(() => {
    if (!open) {
      return;
    }
    const fallbackDayId =
      defaultWorkoutDayId ?? (workoutDays.length > 0 ? workoutDays[0].id : null);
    setWorkoutDayId(fallbackDayId !== null ? String(fallbackDayId) : '');
    setApiError(null);
    setFieldErrors({});
  }, [open, defaultWorkoutDayId, workoutDays]);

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
    setMuscleGroup('');
    setEquipmentType('MACHINE');
    setDefaultNotes('');
    setApiError(null);
    setFieldErrors({});
    onClose();
  }

  useEscapeKey(open && !submitting, handleClose);

  if (!open) {
    return null;
  }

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
    if (submitting) {
      return;
    }

    const parsedDayId = Number(workoutDayId);
    const trimmedName = name.trim();
    const trimmedMuscle = muscleGroup.trim();
    const trimmedNotes = defaultNotes.trim();

    const localErrors: Record<string, string> = {};

    if (!Number.isInteger(parsedDayId) || parsedDayId <= 0) {
      localErrors.workoutDayId = 'Select a workout day.';
    }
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

    if (Object.keys(localErrors).length > 0) {
      setFieldErrors(localErrors);
      setApiError(null);
      return;
    }

    setSubmitting(true);
    setFieldErrors({});
    setApiError(null);

    try {
      const created = await api.createExercise({
        workoutDayId: parsedDayId,
        name: trimmedName,
        muscleGroup: trimmedMuscle,
        equipmentType,
        defaultNotes: trimmedNotes.length > 0 ? trimmedNotes : null,
      });
      setName('');
      setMuscleGroup('');
      setEquipmentType('MACHINE');
      setDefaultNotes('');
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
          err instanceof Error ? err : new Error('Failed to add exercise.'),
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
      aria-label="Add exercise"
      className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/80 backdrop-blur-sm sm:items-center"
    >
      <div className="flex max-h-[90dvh] w-full max-w-lg flex-col rounded-t-3xl border border-slate-800 bg-slate-900 shadow-2xl sm:rounded-3xl">
        <div className="flex items-center justify-between border-b border-slate-800 px-5 py-4">
          <div>
            <h2 className="text-base font-bold text-white">Add Exercise</h2>
            <p className="text-xs text-slate-400">
              Add a machine or exercise to a workout day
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
              htmlFor="exercise-workout-day"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Primary Workout Day
            </label>
            <select
              id="exercise-workout-day"
              value={workoutDayId}
              onChange={(e) => {
                setWorkoutDayId(e.target.value);
                clearFieldError('workoutDayId');
              }}
              className={`min-h-12 w-full rounded-xl border bg-slate-950 px-3.5 text-sm text-white focus:outline-none ${
                fieldErrors.workoutDayId
                  ? 'border-rose-500 focus:border-rose-400'
                  : 'border-slate-700 focus:border-emerald-500'
              }`}
            >
              {workoutDays.map((day) => (
                <option key={day.id} value={day.id}>
                  #{day.rotationOrder} · {day.name}
                </option>
              ))}
            </select>
            {fieldErrors.workoutDayId && (
              <p className="mt-1 text-xs font-medium text-rose-400">
                {fieldErrors.workoutDayId}
              </p>
            )}
          </div>

          <div>
            <label
              htmlFor="exercise-name"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Exercise / Machine Name
            </label>
            <input
              id="exercise-name"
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
              htmlFor="exercise-muscle-group"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Muscle Group
            </label>
            <input
              id="exercise-muscle-group"
              type="text"
              list="muscle-group-suggestions"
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
            <datalist id="muscle-group-suggestions">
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

          <div>
            <label
              htmlFor="exercise-default-notes"
              className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Machine Settings / Notes (optional)
            </label>
            <textarea
              id="exercise-default-notes"
              rows={2}
              placeholder="e.g., Seat pin 4, rope attachment"
              value={defaultNotes}
              onChange={(e) => {
                setDefaultNotes(e.target.value);
                clearFieldError('defaultNotes');
              }}
              className="w-full rounded-xl border border-slate-700 bg-slate-950 p-3 text-sm text-white placeholder:text-slate-500 focus:border-emerald-500 focus:outline-none"
            />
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
              disabled={submitting || workoutDays.length === 0}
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
                  Add Exercise
                </>
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
