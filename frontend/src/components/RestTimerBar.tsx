import { useEffect, useRef, useState } from 'react';
import { Pause, Play, RotateCcw, Timer } from 'lucide-react';
import { formatDuration } from '../utils/format';

const PRESET_SECONDS = [60, 90, 120, 180] as const;

interface RestTimerBarProps {
  /** Incremented by parent whenever a set is logged to trigger auto-start. */
  triggerCount: number;
  autoStart: boolean;
  onToggleAutoStart: () => void;
}

export function RestTimerBar({
  triggerCount,
  autoStart,
  onToggleAutoStart,
}: RestTimerBarProps) {
  const [presetSec, setPresetSec] = useState<number>(90);
  const [endsAtMs, setEndsAtMs] = useState<number | null>(null);
  const [pausedRemainingSec, setPausedRemainingSec] = useState<number>(90);
  const [nowMs, setNowMs] = useState<number>(() => Date.now());
  const [finished, setFinished] = useState<boolean>(false);
  const lastHandledTriggerRef = useRef<number>(triggerCount);

  const isRunning = endsAtMs !== null;

  const remainingSec = isRunning
    ? Math.max(0, Math.ceil((endsAtMs - nowMs) / 1000))
    : pausedRemainingSec;

  // Auto-start only when triggerCount actually increments (new set logged)
  useEffect(() => {
    if (triggerCount === lastHandledTriggerRef.current) {
      return;
    }
    lastHandledTriggerRef.current = triggerCount;
    if (triggerCount > 0 && autoStart) {
      const now = Date.now();
      setNowMs(now);
      setEndsAtMs(now + presetSec * 1000);
      setPausedRemainingSec(presetSec);
      setFinished(false);
    }
  }, [triggerCount, autoStart, presetSec]);

  // Timestamp-accurate ticker (stays accurate even if mobile screen locks)
  useEffect(() => {
    if (endsAtMs === null) {
      return;
    }

    const id = window.setInterval(() => {
      const now = Date.now();
      setNowMs(now);
      if (now >= endsAtMs) {
        setEndsAtMs(null);
        setPausedRemainingSec(0);
        setFinished(true);
      }
    }, 250);

    return () => window.clearInterval(id);
  }, [endsAtMs]);

  function handleSelectPreset(sec: number) {
    setPresetSec(sec);
    setFinished(false);
    if (isRunning) {
      const now = Date.now();
      setNowMs(now);
      setEndsAtMs(now + sec * 1000);
    } else {
      setPausedRemainingSec(sec);
    }
  }

  function handleToggleRun() {
    if (isRunning) {
      const rem = Math.max(0, Math.ceil((endsAtMs - Date.now()) / 1000));
      setEndsAtMs(null);
      setPausedRemainingSec(rem);
    } else {
      const startFrom = pausedRemainingSec > 0 ? pausedRemainingSec : presetSec;
      const now = Date.now();
      setNowMs(now);
      setEndsAtMs(now + startFrom * 1000);
      setFinished(false);
    }
  }

  function handleAdd30s() {
    const now = Date.now();
    setNowMs(now);
    setFinished(false);
    if (isRunning) {
      setEndsAtMs((prev) => (prev ?? now) + 30_000);
    } else {
      setPausedRemainingSec((prev) => prev + 30);
    }
  }

  function handleReset() {
    setEndsAtMs(null);
    setPausedRemainingSec(presetSec);
    setFinished(false);
  }

  return (
    <div
      className={`rounded-2xl border px-3.5 py-2.5 transition-colors ${
        finished
          ? 'border-emerald-400/70 bg-emerald-950/60'
          : isRunning
            ? 'border-sky-500/50 bg-slate-900/95'
            : 'border-slate-800 bg-slate-900/80'
      }`}
    >
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2.5">
          <Timer
            className={`h-4 w-4 ${
              finished
                ? 'text-emerald-400'
                : isRunning
                  ? 'text-sky-400'
                  : 'text-slate-400'
            }`}
          />
          <span
            className={`font-mono text-2xl font-bold tabular-nums ${
              finished
                ? 'text-emerald-300'
                : isRunning
                  ? 'text-white'
                  : 'text-slate-200'
            }`}
          >
            {formatDuration(remainingSec)}
          </span>
          {finished && (
            <span className="rounded-full bg-emerald-500/20 px-2 py-0.5 text-xs font-semibold text-emerald-300">
              Rest done
            </span>
          )}
        </div>

        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={handleToggleRun}
            aria-label={isRunning ? 'Pause rest timer' : 'Start rest timer'}
            className="flex min-h-10 min-w-10 items-center justify-center rounded-xl bg-slate-800 text-slate-100 transition hover:bg-slate-700 active:scale-95"
          >
            {isRunning ? (
              <Pause className="h-4 w-4" />
            ) : (
              <Play className="h-4 w-4" />
            )}
          </button>
          <button
            type="button"
            onClick={handleAdd30s}
            className="min-h-10 rounded-xl bg-slate-800 px-2.5 text-xs font-semibold text-slate-200 transition hover:bg-slate-700 active:scale-95"
          >
            +30s
          </button>
          <button
            type="button"
            onClick={handleReset}
            aria-label="Reset rest timer"
            className="flex min-h-10 min-w-10 items-center justify-center rounded-xl bg-slate-800 text-slate-300 transition hover:bg-slate-700 active:scale-95"
          >
            <RotateCcw className="h-4 w-4" />
          </button>
        </div>
      </div>

      <div className="mt-2 flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5">
          {PRESET_SECONDS.map((sec) => (
            <button
              key={sec}
              type="button"
              onClick={() => handleSelectPreset(sec)}
              className={`min-h-8 rounded-lg px-2.5 text-xs font-semibold transition ${
                presetSec === sec
                  ? 'bg-sky-500/20 text-sky-300 ring-1 ring-sky-500/50'
                  : 'bg-slate-800/70 text-slate-400 hover:text-slate-200'
              }`}
            >
              {sec}s
            </button>
          ))}
        </div>

        <button
          type="button"
          onClick={onToggleAutoStart}
          className={`min-h-8 rounded-lg px-2.5 text-xs font-medium transition ${
            autoStart
              ? 'bg-emerald-500/15 text-emerald-300 ring-1 ring-emerald-500/40'
              : 'bg-slate-800/70 text-slate-400 hover:text-slate-200'
          }`}
        >
          Auto: {autoStart ? 'ON' : 'OFF'}
        </button>
      </div>
    </div>
  );
}
