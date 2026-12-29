export interface PrBadgeMeta {
  isPersonalRecord: boolean;
  estimated1Rm: number | null;
}

const STORAGE_PREFIX = 'wt_session_pr_v1_';

export function loadPrMetadata(sessionId: number): Record<number, PrBadgeMeta> {
  try {
    const raw = localStorage.getItem(`${STORAGE_PREFIX}${sessionId}`);
    if (!raw) {
      return {};
    }
    const parsed = JSON.parse(raw) as Record<string, PrBadgeMeta>;
    const result: Record<number, PrBadgeMeta> = {};
    for (const [key, value] of Object.entries(parsed)) {
      const id = Number(key);
      if (Number.isFinite(id) && value && typeof value.isPersonalRecord === 'boolean') {
        result[id] = value;
      }
    }
    return result;
  } catch {
    return {};
  }
}

export function savePrMetadata(
  sessionId: number,
  map: Record<number, PrBadgeMeta>,
): void {
  try {
    localStorage.setItem(`${STORAGE_PREFIX}${sessionId}`, JSON.stringify(map));
  } catch {
    // Ignore storage quota or private-mode restrictions
  }
}

export function clearPrMetadata(sessionId: number): void {
  try {
    localStorage.removeItem(`${STORAGE_PREFIX}${sessionId}`);
  } catch {
    // Ignore storage restrictions
  }
}
