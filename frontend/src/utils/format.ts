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
  if (
    set.durationSeconds !== null &&
    set.weightLbs === null &&
    set.reps === null
  ) {
    return formatDuration(set.durationSeconds);
  }
  if (set.weightLbs !== null && set.weightLbs > 0 && set.reps !== null) {
    return `${formatWeight(set.weightLbs)}×${set.reps}`;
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
  if (set.durationSeconds !== null) {
    return formatDuration(set.durationSeconds);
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

  const diffDays = Math.floor((Date.now() - timestamp) / (1000 * 60 * 60 * 24));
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
  }).format(new Date(timestamp));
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
