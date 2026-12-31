import type { EquipmentType } from '../api/types';

export function formatWeight(weightLbs: number | null | undefined): string {
  if (weightLbs === null || weightLbs === undefined) {
    return '';
  }
  return Number.isInteger(weightLbs)
    ? String(weightLbs)
    : weightLbs.toFixed(2).replace(/\.?0+$/, '');
}

export function formatDuration(seconds: number | null | undefined): string {
  if (seconds === null || seconds === undefined || seconds < 0) {
    return '0:00';
  }
  const total = Math.floor(seconds);
  const hrs = Math.floor(total / 3600);
  const mins = Math.floor((total % 3600) / 60);
  const secs = total % 60;

  if (hrs > 0) {
    return `${hrs}:${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
  }
  return `${mins}:${String(secs).padStart(2, '0')}`;
}

export function formatElapsedSince(startedAtIso: string, nowMs: number): string {
  const startedMs = Date.parse(startedAtIso);
  if (Number.isNaN(startedMs)) {
    return '0:00';
  }
  const diffSec = Math.max(0, Math.floor((nowMs - startedMs) / 1000));
  return formatDuration(diffSec);
}

export function formatCompactSet(set: {
  weightLbs: number | null;
  reps: number | null;
  durationSeconds: number | null;
}): string {
  if (set.durationSeconds !== null && set.reps === null) {
    if (set.weightLbs !== null && set.weightLbs > 0) {
      return `${formatWeight(set.weightLbs)} lb · ${formatDuration(set.durationSeconds)}`;
    }
    return formatDuration(set.durationSeconds);
  }
  if (set.weightLbs !== null && set.weightLbs > 0 && set.reps !== null) {
    const base = `${formatWeight(set.weightLbs)}×${set.reps}`;
    return set.durationSeconds !== null
      ? `${base} · ${formatDuration(set.durationSeconds)}`
      : base;
  }
  if (set.reps !== null && set.durationSeconds !== null) {
    return `${set.reps} reps · ${formatDuration(set.durationSeconds)}`;
  }
  if (set.reps !== null) {
    return `BW×${set.reps}`;
  }
  if (set.weightLbs !== null) {
    return `${formatWeight(set.weightLbs)} lb`;
  }
  return '—';
}

export function formatLoggedSet(set: {
  weightLbs: number | null;
  reps: number | null;
  durationSeconds: number | null;
}): string {
  if (set.durationSeconds !== null && set.reps === null) {
    if (set.weightLbs !== null && set.weightLbs > 0) {
      return `${formatWeight(set.weightLbs)} lb · ${formatDuration(set.durationSeconds)}`;
    }
    return formatDuration(set.durationSeconds);
  }
  if (set.weightLbs !== null && set.weightLbs > 0 && set.reps !== null) {
    const base = `${formatWeight(set.weightLbs)} lb × ${set.reps}`;
    return set.durationSeconds !== null
      ? `${base} · ${formatDuration(set.durationSeconds)}`
      : base;
  }
  if (set.reps !== null) {
    const base = `BW × ${set.reps}`;
    return set.durationSeconds !== null
      ? `${base} · ${formatDuration(set.durationSeconds)}`
      : base;
  }
  if (set.weightLbs !== null) {
    return `${formatWeight(set.weightLbs)} lb`;
  }
  return '—';
}

export function formatRelativeDate(isoDate: string | null): string {
  if (!isoDate) {
    return 'Never performed';
  }
  const timestamp = Date.parse(isoDate);
  if (Number.isNaN(timestamp)) {
    return '';
  }

  const now = new Date();
  const target = new Date(timestamp);
  const todayUtcDay = Date.UTC(
    now.getFullYear(),
    now.getMonth(),
    now.getDate(),
  );
  const targetUtcDay = Date.UTC(
    target.getFullYear(),
    target.getMonth(),
    target.getDate(),
  );
  const diffDays = Math.round(
    (todayUtcDay - targetUtcDay) / (1000 * 60 * 60 * 24),
  );
  if (diffDays <= 0) {
    return 'Today';
  }
  if (diffDays === 1) {
    return 'Yesterday';
  }
  if (diffDays < 14) {
    return `${diffDays}d ago`;
  }

  return new Intl.DateTimeFormat(undefined, {
    month: 'short',
    day: 'numeric',
  }).format(target);
}

export function formatEquipmentLabel(type: EquipmentType): string {
  switch (type) {
    case 'MACHINE':
      return 'Machine';
    case 'DUMBBELL':
      return 'Dumbbell';
    case 'BARBELL':
      return 'Barbell';
    case 'BODYWEIGHT':
      return 'Bodyweight';
    case 'CARDIO':
      return 'Cardio';
  }
}

export function formatVolume(volumeLbs: number): string {
  return new Intl.NumberFormat(undefined, {
    maximumFractionDigits: 0,
  }).format(volumeLbs);
}

export const EQUIPMENT_TYPES: readonly EquipmentType[] = [
  'MACHINE',
  'DUMBBELL',
  'BARBELL',
  'BODYWEIGHT',
  'CARDIO',
];

export function formatSessionDate(isoDate: string): string {
  const timestamp = Date.parse(isoDate);
  if (Number.isNaN(timestamp)) {
    return isoDate;
  }
  const date = new Date(timestamp);
  const now = new Date();
  const sameYear = date.getFullYear() === now.getFullYear();
  return new Intl.DateTimeFormat(undefined, {
    month: 'short',
    day: 'numeric',
    ...(sameYear ? {} : { year: 'numeric' }),
  }).format(date);
}

export function formatWeightDelta(deltaLbs: number | null | undefined): string | null {
  if (deltaLbs === null || deltaLbs === undefined || !Number.isFinite(deltaLbs)) {
    return null;
  }
  if (deltaLbs === 0) {
    return '0 lb';
  }
  const sign = deltaLbs > 0 ? '+' : '−';
  return `${sign}${formatWeight(Math.abs(deltaLbs))} lb`;
}

export function formatVolumeDelta(deltaLbs: number | null | undefined): string | null {
  if (deltaLbs === null || deltaLbs === undefined || !Number.isFinite(deltaLbs)) {
    return null;
  }
  if (deltaLbs === 0) {
    return '0 lb';
  }
  const sign = deltaLbs > 0 ? '+' : '−';
  return `${sign}${formatVolume(Math.abs(deltaLbs))} lb`;
}

export function formatDurationDelta(
  deltaSeconds: number | null | undefined,
): string | null {
  if (
    deltaSeconds === null ||
    deltaSeconds === undefined ||
    !Number.isFinite(deltaSeconds)
  ) {
    return null;
  }
  const rounded = Math.trunc(deltaSeconds);
  if (rounded === 0) {
    return '0s';
  }
  const sign = rounded > 0 ? '+' : '−';
  const abs = Math.abs(rounded);
  if (abs < 60) {
    return `${sign}${abs}s`;
  }
  return `${sign}${formatDuration(abs)}`;
}

export function parseIsoDateUtc(isoDate: string): Date | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate);
  if (!match) {
    return null;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const d = new Date(Date.UTC(year, month - 1, day));
  if (
    d.getUTCFullYear() !== year ||
    d.getUTCMonth() !== month - 1 ||
    d.getUTCDate() !== day
  ) {
    return null;
  }
  return d;
}

export function toIsoDateUtc(date: Date): string {
  const y = date.getUTCFullYear();
  const m = String(date.getUTCMonth() + 1).padStart(2, '0');
  const d = String(date.getUTCDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function shiftIsoDate(isoDate: string, deltaDays: number): string {
  const parsed = parseIsoDateUtc(isoDate);
  if (!parsed) {
    return isoDate;
  }
  parsed.setUTCDate(parsed.getUTCDate() + deltaDays);
  return toIsoDateUtc(parsed);
}

export function formatWeekRange(weekStartIso: string): string {
  const start = parseIsoDateUtc(weekStartIso);
  if (!start) {
    return weekStartIso;
  }
  const end = new Date(start.getTime());
  end.setUTCDate(end.getUTCDate() + 6);

  const sameMonth =
    start.getUTCMonth() === end.getUTCMonth() &&
    start.getUTCFullYear() === end.getUTCFullYear();
  const sameYear = start.getUTCFullYear() === end.getUTCFullYear();

  const fmtMonthDay = new Intl.DateTimeFormat(undefined, {
    month: 'short',
    day: 'numeric',
    timeZone: 'UTC',
  });

  if (sameMonth) {
    const startLabel = fmtMonthDay.format(start);
    return `${startLabel} – ${end.getUTCDate()}, ${end.getUTCFullYear()}`;
  }
  if (sameYear) {
    return `${fmtMonthDay.format(start)} – ${fmtMonthDay.format(end)}, ${end.getUTCFullYear()}`;
  }
  const fmtFull = new Intl.DateTimeFormat(undefined, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    timeZone: 'UTC',
  });
  return `${fmtFull.format(start)} – ${fmtFull.format(end)}`;
}
