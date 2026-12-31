import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import {
  Check,
  Loader2,
  Pencil,
  UserPlus,
  Users,
  X,
} from 'lucide-react';
import { ApiError } from '../api/client';
import type { UserResponse } from '../api/types';
import { useUser } from '../context/UserContext';
import { useEscapeKey } from '../utils/useEscapeKey';
import { ErrorBanner } from './ErrorBanner';

interface ManageProfilesModalProps {
  open: boolean;
  onClose: () => void;
}

export function ManageProfilesModal({
  open,
  onClose,
}: ManageProfilesModalProps) {
  const { users, currentUser, selectUser, createUser, renameUser } = useUser();

  const [newName, setNewName] = useState('');
  const [adding, setAdding] = useState(false);
  const [addFieldError, setAddFieldError] = useState<string | null>(null);

  const [editingUserId, setEditingUserId] = useState<number | null>(null);
  const [editName, setEditName] = useState('');
  const [renaming, setRenaming] = useState(false);
  const [renameFieldError, setRenameFieldError] = useState<string | null>(null);

  const [apiError, setApiError] = useState<ApiError | Error | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const bodyRef = useRef<HTMLDivElement | null>(null);

  const isBusy = adding || renaming;

  useEffect(() => {
    if (open) {
      setNewName('');
      setAddFieldError(null);
      setEditingUserId(null);
      setEditName('');
      setRenameFieldError(null);
      setApiError(null);
      setStatusMessage(null);
    }
  }, [open]);

  useEffect(() => {
    if (apiError) {
      bodyRef.current?.scrollTo({ top: 0, behavior: 'smooth' });
    }
  }, [apiError]);

  function handleClose() {
    if (isBusy) {
      return;
    }
    onClose();
  }

  useEscapeKey(open && !isBusy, handleClose);

  if (!open) {
    return null;
  }

  async function handleAddProfile(e: React.FormEvent) {
    e.preventDefault();
    if (isBusy) {
      return;
    }

    const trimmed = newName.trim();
    if (!trimmed) {
      setAddFieldError('Profile name is required.');
      setApiError(null);
      return;
    }
    if (trimmed.length > 80) {
      setAddFieldError('Profile name must be 80 characters or fewer.');
      setApiError(null);
      return;
    }

    setAdding(true);
    setAddFieldError(null);
    setApiError(null);
    setStatusMessage(null);

    try {
      const created = await createUser(trimmed);
      setNewName('');
      setStatusMessage(`Added profile "${created.name}".`);
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        setApiError(err);
        if (err.errors?.name) {
          setAddFieldError(err.errors.name);
        }
      } else {
        setApiError(
          err instanceof Error ? err : new Error('Failed to create profile.'),
        );
      }
    } finally {
      setAdding(false);
    }
  }

  function startEditing(user: UserResponse) {
    if (isBusy) {
      return;
    }
    setEditingUserId(user.id);
    setEditName(user.name);
    setRenameFieldError(null);
    setApiError(null);
    setStatusMessage(null);
  }

  function cancelEditing() {
    if (renaming) {
      return;
    }
    setEditingUserId(null);
    setEditName('');
    setRenameFieldError(null);
  }

  async function handleSaveRename(e: React.FormEvent, user: UserResponse) {
    e.preventDefault();
    if (isBusy) {
      return;
    }

    const trimmed = editName.trim();
    if (!trimmed) {
      setRenameFieldError('Profile name is required.');
      setApiError(null);
      return;
    }
    if (trimmed.length > 80) {
      setRenameFieldError('Profile name must be 80 characters or fewer.');
      setApiError(null);
      return;
    }
    if (trimmed === user.name) {
      cancelEditing();
      return;
    }

    setRenaming(true);
    setRenameFieldError(null);
    setApiError(null);
    setStatusMessage(null);

    try {
      const updated = await renameUser(user.id, trimmed);
      setEditingUserId(null);
      setEditName('');
      setStatusMessage(`Renamed profile to "${updated.name}".`);
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        setApiError(err);
        if (err.errors?.name) {
          setRenameFieldError(err.errors.name);
        }
      } else {
        setApiError(
          err instanceof Error ? err : new Error('Failed to rename profile.'),
        );
      }
    } finally {
      setRenaming(false);
    }
  }

  function handleSwitchUser(userId: number) {
    if (isBusy) {
      return;
    }
    selectUser(userId);
    onClose();
  }

  return createPortal(
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Manage profiles"
      className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/80 backdrop-blur-sm sm:items-center"
    >
      <div className="flex max-h-[90dvh] w-full max-w-lg flex-col rounded-t-3xl border border-slate-800 bg-slate-900 shadow-2xl sm:rounded-3xl">
        {/* Modal Header */}
        <div className="flex items-center justify-between border-b border-slate-800 px-5 py-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-400 ring-1 ring-emerald-500/30">
              <Users className="h-4 w-4" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">
                Manage Profiles
              </h2>
              <p className="text-xs text-slate-400">
                Add or rename household gym profiles
              </p>
            </div>
          </div>
          <button
            type="button"
            disabled={isBusy}
            onClick={handleClose}
            aria-label="Close modal"
            className="flex min-h-10 min-w-10 items-center justify-center rounded-xl bg-slate-800 text-slate-300 transition hover:bg-slate-700 disabled:opacity-50"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Modal Body */}
        <div
          ref={bodyRef}
          className="space-y-5 overflow-y-auto px-5 py-4"
        >
          <ErrorBanner error={apiError} onDismiss={() => setApiError(null)} />

          {statusMessage && (
            <div
              role="status"
              className="flex items-center gap-2 rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-3.5 py-2.5 text-xs font-medium text-emerald-200"
            >
              <Check className="h-4 w-4 shrink-0 text-emerald-400" />
              <span>{statusMessage}</span>
            </div>
          )}

          {/* Add New Profile Form */}
          <form
            onSubmit={(e) => void handleAddProfile(e)}
            noValidate
            className="space-y-2.5"
          >
            <label
              htmlFor="add-profile-name"
              className="block text-xs font-semibold uppercase tracking-wider text-slate-400"
            >
              Add New Profile
            </label>
            <div className="flex gap-2">
              <input
                id="add-profile-name"
                type="text"
                maxLength={80}
                placeholder="e.g., Sarah"
                value={newName}
                onChange={(e) => {
                  setNewName(e.target.value);
                  if (addFieldError) {
                    setAddFieldError(null);
                  }
                }}
                className={`min-h-11 min-w-0 flex-1 rounded-xl border bg-slate-950 px-3.5 text-sm text-white placeholder:text-slate-500 focus:outline-none ${
                  addFieldError
                    ? 'border-rose-500 focus:border-rose-400'
                    : 'border-slate-700 focus:border-emerald-500'
                }`}
              />
              <button
                type="submit"
                disabled={isBusy}
                className="inline-flex min-h-11 shrink-0 items-center justify-center gap-1.5 rounded-xl bg-emerald-500 px-4 text-sm font-bold text-slate-950 transition hover:bg-emerald-400 active:scale-[0.98] disabled:opacity-60"
              >
                {adding ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <UserPlus className="h-4 w-4 stroke-[2.5]" />
                )}
                Add
              </button>
            </div>
            {addFieldError && (
              <p className="text-xs font-medium text-rose-400">
                {addFieldError}
              </p>
            )}
          </form>

          {/* Existing Profiles List */}
          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                Profiles ({users.length})
              </h3>
            </div>

            <ul className="space-y-2">
              {users.map((user) => {
                const isActive = currentUser?.id === user.id;
                const isEditing = editingUserId === user.id;

                return (
                  <li
                    key={user.id}
                    className={`rounded-2xl border p-3 ${
                      isActive
                        ? 'border-emerald-500/40 bg-emerald-500/10'
                        : 'border-slate-800 bg-slate-950/70'
                    }`}
                  >
                    {isEditing ? (
                      <form
                        onSubmit={(e) => void handleSaveRename(e, user)}
                        noValidate
                        className="space-y-2.5"
                      >
                        <input
                          type="text"
                          maxLength={80}
                          autoFocus
                          aria-label={`New name for ${user.name}`}
                          value={editName}
                          onChange={(e) => {
                            setEditName(e.target.value);
                            if (renameFieldError) {
                              setRenameFieldError(null);
                            }
                          }}
                          className={`min-h-11 w-full rounded-xl border bg-slate-900 px-3 text-sm text-white placeholder:text-slate-500 focus:outline-none ${
                            renameFieldError
                              ? 'border-rose-500 focus:border-rose-400'
                              : 'border-slate-700 focus:border-emerald-500'
                          }`}
                        />
                        {renameFieldError && (
                          <p className="text-xs font-medium text-rose-400">
                            {renameFieldError}
                          </p>
                        )}
                        <div className="flex gap-2">
                          <button
                            type="button"
                            disabled={renaming}
                            onClick={cancelEditing}
                            className="min-h-10 flex-1 rounded-xl border border-slate-700 bg-slate-800 px-3 text-xs font-semibold text-slate-200 transition hover:bg-slate-700 disabled:opacity-50"
                          >
                            Cancel
                          </button>
                          <button
                            type="submit"
                            disabled={renaming}
                            className="inline-flex min-h-10 flex-1 items-center justify-center gap-1.5 rounded-xl bg-emerald-500 px-3 text-xs font-bold text-slate-950 transition hover:bg-emerald-400 disabled:opacity-60"
                          >
                            {renaming ? (
                              <>
                                <Loader2 className="h-3.5 w-3.5 animate-spin" />
                                Saving…
                              </>
                            ) : (
                              'Save Name'
                            )}
                          </button>
                        </div>
                      </form>
                    ) : (
                      <div className="flex items-center justify-between gap-2">
                        <div className="flex min-w-0 items-center gap-2">
                          <span className="truncate text-sm font-semibold text-white">
                            {user.name}
                          </span>
                          {isActive && (
                            <span className="shrink-0 rounded-md bg-emerald-500/20 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide text-emerald-300">
                              Active
                            </span>
                          )}
                        </div>

                        <div className="flex shrink-0 items-center gap-1.5">
                          {!isActive && (
                            <button
                              type="button"
                              disabled={isBusy}
                              onClick={() => handleSwitchUser(user.id)}
                              className="min-h-9 rounded-lg border border-emerald-500/40 bg-emerald-500/15 px-2.5 text-xs font-semibold text-emerald-200 transition hover:bg-emerald-500/25 active:scale-95 disabled:opacity-50"
                            >
                              Switch
                            </button>
                          )}
                          <button
                            type="button"
                            disabled={isBusy}
                            onClick={() => startEditing(user)}
                            aria-label={`Rename ${user.name}`}
                            title="Rename profile"
                            className="flex min-h-9 min-w-9 items-center justify-center rounded-lg border border-slate-700/80 bg-slate-900 text-slate-300 transition hover:border-emerald-500/50 hover:text-emerald-300 active:scale-95 disabled:opacity-50"
                          >
                            <Pencil className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </div>
                    )}
                  </li>
                );
              })}
            </ul>
          </div>
        </div>

        {/* Footer */}
        <div className="border-t border-slate-800 px-5 py-3">
          <button
            type="button"
            disabled={isBusy}
            onClick={handleClose}
            className="min-h-11 w-full rounded-xl border border-slate-700 bg-slate-800 text-sm font-semibold text-slate-200 transition hover:bg-slate-700 disabled:opacity-50"
          >
            Done
          </button>
        </div>
      </div>
    </div>,
    document.body,
  );
}
