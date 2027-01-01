export const MAX_INT32 = 2_147_483_647;

const WHOLE_NUMBER_RE = /^\d+$/;

/**
 * Parses a non-negative base-10 whole number string (digits only — no signs,
 * decimals, or scientific notation) within JavaScript's safe integer range.
 */
export function parseWholeNumber(raw: string): number | null {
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

/**
 * Parses a strict positive 32-bit signed integer (`1..2_147_483_647`), rejecting
 * empty strings, decimals (`1.0`), scientific notation (`1e2`), and `int32`
 * overflow (`9999999999`).
 */
export function parsePositiveInt32(raw: string): number | null {
  const parsed = parseWholeNumber(raw);
  if (parsed === null || parsed < 1 || parsed > MAX_INT32) {
    return null;
  }
  return parsed;
}

/**
 * Validates a positive 32-bit integer input and returns either `{ value }` or
 * an inline `{ error }` message distinguishing format vs. upper-bound errors.
 */
export function validatePositiveInt32(
  raw: string,
  label: string,
): { value: number } | { error: string } {
  const trimmed = raw.trim();
  if (!WHOLE_NUMBER_RE.test(trimmed)) {
    return { error: `${label} must be a positive whole number.` };
  }
  const parsed = Number(trimmed);
  if (!Number.isFinite(parsed) || parsed > MAX_INT32) {
    return { error: `${label} must be 2,147,483,647 or less.` };
  }
  if (parsed < 1) {
    return { error: `${label} must be a positive whole number.` };
  }
  return { value: parsed };
}
