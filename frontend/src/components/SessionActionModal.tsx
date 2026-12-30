import { useEffect, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Dumbbell,
  Layers,
  Loader2,
  X,
} from 'lucide-react';
import type { SessionSummaryResponse } from '../api/types';
import { formatVolume } from '../utils/format';
import { useEscapeKey } from '../utils/useEscapeKey';

export type SessionModalMode = 'complete' | 'abandon' | 'summary' | null;

interface SessionActionModalProps {
  mode: SessionModalMode;
  workoutDayName: string;
  initialNotes: string;
  totalLoggedSets: number;
  submitting: boolean;
  summary: SessionSummaryResponse | null;
  onClose: () => void;
  onConfirmComplete: (notes: string) => Promise<void>;
  onConfirmAbandon: (notes: string) => Promise<void>;
  onDoneSummary: () => void;
}

export function SessionActionModal({
  mode,
  workoutDayName,
  initialNotes,
  totalLoggedSets,
  submitting,
  summary,
  onClose,
  onConfirmComplete,
  onConfirmAbandon,
  onDoneSummary,
}: SessionActionModalProps) {
  const [notes, setNotes] = useState(initialNotes);

  useEffect(() => {
    if (mode === 'complete' || mode === 'abandon') {
      setNotes(initialNotes);
    }
  }, [mode, initialNotes]);

  useEscapeKey(mode !== null && !submitting, () => {
    if (mode === 'summary') {
      onDoneSummary();
    } else {
      onClose();
    }
  });

  if (!mode) {
    return null;
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/85 p-3 backdrop-blur-sm sm:items-center"
    >
      <div className="w-full max-w-md rounded-3xl border border-slate-800 bg-slate-900 p-5 shadow-2xl">
        {mode === 'summary' && summary ? (
          <div className="text-center">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-emerald-500/15 text-emerald-400 ring-1 ring-emerald-500/30">
              <CheckCircle2 className="h-8 w-8" />
            </div>
            <h2 className="mt-3 text-xl font-bold text-white">
              Workout Complete!
            </h2>
            <p className="mt-1 text-sm text-slate-400">{workoutDayName}</p>

            <div className="mt-5 grid grid-cols-3 gap-2.5">
              <div className="rounded-2xl border border-slate-800 bg-slate-950/70 p-3">
                <Clock className="mx-auto h-4 w-4 text-sky-400" />
                <p className="mt-1.5 font-mono text-base font-bold text-white tabular-nums">
                  {summary.durationFormatted}
                </p>
                <p className="text-[11px] text-slate-400">Duration</p>
              </div>

              <div className="rounded-2xl border border-slate-800 bg-slate-950/70 p-3">
                <Layers className="mx-auto h-4 w-4 text-emerald-400" />
                <p className="mt-1.5 font-mono text-base font-bold text-white tabular-nums">
                  {summary.totalSets}
                </p>
                <p className="text-[11px] text-slate-400">Total Sets</p>
              </div>

              <div className="rounded-2xl border border-slate-800 bg-slate-950/70 p-3">
                <Dumbbell className="mx-auto h-4 w-4 text-amber-400" />
                <p className="mt-1.5 font-mono text-base font-bold text-white tabular-nums">
                  {formatVolume(summary.totalVolume)}
                </p>
                <p className="text-[11px] text-slate-400">Volume (lb)</p>
              </div>
            </div>

            {summary.notes && (
              <div className="mt-4 rounded-xl border border-slate-800 bg-slate-950/60 p-3 text-left text-xs text-slate-300">
                <span className="font-semibold text-slate-400">Notes: </span>
                {summary.notes}
              </div>
            )}

            <button
              type="button"
              onClick={onDoneSummary}
              className="mt-5 flex min-h-12 w-full items-center justify-center rounded-xl bg-emerald-500 px-4 text-base font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98]"
            >
              Back to Rotation Home
            </button>
          </div>
        ) : (
          <>
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-center gap-2.5">
                {mode === 'abandon' ? (
                  <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-rose-500/15 text-rose-400">
                    <AlertTriangle className="h-5 w-5" />
                  </div>
                ) : (
                  <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-400">
                    <CheckCircle2 className="h-5 w-5" />
                  </div>
                )}
                <div>
                  <h2 className="text-base font-bold text-white">
                    {mode === 'complete'
                      ? 'Finish Workout?'
                      : 'Abandon Workout?'}
                  </h2>
                  <p className="text-xs text-slate-400">
                    {mode === 'complete'
                      ? `${totalLoggedSets} ${totalLoggedSets === 1 ? 'set' : 'sets'} logged · advances your rotation`
                      : 'Cancels active session without advancing rotation'}
                  </p>
                </div>
              </div>

              <button
                type="button"
                disabled={submitting}
                onClick={onClose}
                aria-label="Close modal"
                className="flex h-9 w-9 items-center justify-center rounded-xl text-slate-400 hover:bg-slate-800 hover:text-slate-200"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="mt-4">
              <label
                htmlFor="session-action-notes"
                className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-400"
              >
                Session Notes (optional)
              </label>
              <textarea
                id="session-action-notes"
                rows={3}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder={
                  mode === 'complete'
                    ? 'Energy level, machine swaps, form cues…'
                    : 'Reason for abandoning (optional)…'
                }
                className="w-full rounded-xl border border-slate-700 bg-slate-950 p-3 text-sm text-white placeholder:text-slate-500 focus:border-emerald-500 focus:outline-none"
              />
            </div>

            <div className="mt-4 grid grid-cols-2 gap-2.5">
              <button
                type="button"
                disabled={submitting}
                onClick={onClose}
                className="min-h-12 rounded-xl border border-slate-700 bg-slate-800 px-4 text-sm font-semibold text-slate-200 transition hover:bg-slate-700 disabled:opacity-50"
              >
                Cancel
              </button>

              {mode === 'complete' ? (
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => void onConfirmComplete(notes)}
                  className="flex min-h-12 items-center justify-center gap-2 rounded-xl bg-emerald-500 px-4 text-sm font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98] disabled:opacity-60"
                >
                  {submitting ? (
                    <>
                      <Loader2 className="h-4 w-4 animate-spin" />
                      Saving…
                    </>
                  ) : (
                    'Complete'
                  )}
                </button>
              ) : (
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => void onConfirmAbandon(notes)}
                  className="flex min-h-12 items-center justify-center gap-2 rounded-xl bg-rose-500 px-4 text-sm font-bold text-white transition hover:bg-rose-400 active:scale-[0.98] disabled:opacity-60"
                >
                  {submitting ? (
                    <>
                      <Loader2 className="h-4 w-4 animate-spin" />
                      Cancelling…
                    </>
                  ) : (
                    'Abandon'
                  )}
                </button>
              )}
            </div>
          </>
        )}
      </div>
    </div>
  );
}
