const SELECTED_USER_KEY = 'wt_selected_user_id_v1';

export function loadSelectedUserId(): number | null {
  try {
    const raw = localStorage.getItem(SELECTED_USER_KEY);
    if (!raw) {
      return null;
    }
    const trimmed = raw.trim();
    if (!/^\d+$/.test(trimmed)) {
      return null;
    }
    const parsed = Number(trimmed);
    if (!Number.isSafeInteger(parsed) || parsed <= 0) {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

export function saveSelectedUserId(userId: number): void {
  try {
    localStorage.setItem(SELECTED_USER_KEY, String(userId));
  } catch {
    // Ignore storage quota or private-mode restrictions
  }
}

export function clearSelectedUserId(): void {
  try {
    localStorage.removeItem(SELECTED_USER_KEY);
  } catch {
    // Ignore storage restrictions
  }
}
