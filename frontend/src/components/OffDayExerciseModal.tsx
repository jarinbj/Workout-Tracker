import { useMemo, useState } from 'react';
import { Check, Loader2, Search, X } from 'lucide-react';
import type { ExerciseCatalogItemResponse } from '../api/types';
import { formatEquipmentLabel } from '../utils/format';
import { useEscapeKey } from '../utils/useEscapeKey';

interface OffDayExerciseModalProps {
  open: boolean;
  loading: boolean;
  exercises: ExerciseCatalogItemResponse[];
  existingExerciseIds: Set<number>;
  onClose: () => void;
  onSelect: (exercise: ExerciseCatalogItemResponse) => void;
}

export function OffDayExerciseModal({
  open,
  loading,
  exercises,
  existingExerciseIds,
  onClose,
  onSelect,
}: OffDayExerciseModalProps) {
  const [query, setQuery] = useState('');

  const grouped = useMemo(() => {
    const q = query.trim().toLowerCase();
    const filtered = q
      ? exercises.filter(
          (ex) =>
            ex.name.toLowerCase().includes(q) ||
            ex.muscleGroup.toLowerCase().includes(q) ||
            ex.workoutDayName.toLowerCase().includes(q),
        )
      : exercises;

    const map = new Map<string, ExerciseCatalogItemResponse[]>();
    for (const ex of filtered) {
      const list = map.get(ex.workoutDayName) ?? [];
      list.push(ex);
      map.set(ex.workoutDayName, list);
    }
    return Array.from(map.entries());
  }, [exercises, query]);

  useEscapeKey(open, onClose);

  if (!open) {
    return null;
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Add off-day exercise"
      className="fixed inset-0 z-40 flex items-end justify-center bg-slate-950/80 backdrop-blur-sm sm:items-center"
    >
      <div className="flex max-h-[85dvh] w-full max-w-lg flex-col rounded-t-3xl border border-slate-800 bg-slate-900 shadow-2xl sm:rounded-3xl">
        {/* Header */}
        <div className="flex items-center justify-between border-b border-slate-800 px-4 py-3.5">
          <div>
            <h2 className="text-base font-bold text-white">
              Add Off-Day Exercise
            </h2>
            <p className="text-xs text-slate-400">
              Log any machine into this session (ADR-07 history stays unified)
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close exercise picker"
            className="flex min-h-10 min-w-10 items-center justify-center rounded-xl bg-slate-800 text-slate-300 transition hover:bg-slate-700"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Search */}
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

        {/* List */}
        <div className="flex-1 overflow-y-auto px-4 py-3">
          {loading ? (
            <div className="flex items-center justify-center gap-2 py-10 text-sm text-slate-400">
              <Loader2 className="h-4 w-4 animate-spin" />
              Loading exercise catalog…
            </div>
          ) : grouped.length === 0 ? (
            <p className="py-10 text-center text-sm text-slate-400">
              No matching exercises found.
            </p>
          ) : (
            <div className="space-y-4">
              {grouped.map(([dayName, items]) => (
                <div key={dayName}>
                  <h3 className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-400">
                    {dayName}
                  </h3>
                  <ul className="space-y-1.5">
                    {items.map((ex) => {
                      const alreadyAdded = existingExerciseIds.has(ex.id);
                      return (
                        <li key={ex.id}>
                          <button
                            type="button"
                            disabled={alreadyAdded}
                            onClick={() => {
                              onSelect(ex);
                              setQuery('');
                              onClose();
                            }}
                            className={`flex min-h-12 w-full items-center justify-between gap-3 rounded-xl border px-3.5 py-2.5 text-left transition ${
                              alreadyAdded
                                ? 'border-slate-800/60 bg-slate-950/40 text-slate-500'
                                : 'border-slate-800 bg-slate-950/70 text-slate-100 hover:border-emerald-500/50 hover:bg-slate-800/70 active:scale-[0.99]'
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
                            {alreadyAdded ? (
                              <span className="inline-flex shrink-0 items-center gap-1 rounded-lg bg-slate-800 px-2 py-1 text-xs font-medium text-slate-400">
                                <Check className="h-3.5 w-3.5" />
                                Added
                              </span>
                            ) : (
                              <span className="shrink-0 rounded-lg bg-emerald-500/15 px-2.5 py-1 text-xs font-semibold text-emerald-300">
                                Add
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
  );
}
