import { useEffect, useRef, useState } from 'react';
import { Check, ChevronDown, User, Users } from 'lucide-react';
import { useUser } from '../context/UserContext';
import { useEscapeKey } from '../utils/useEscapeKey';
import { ManageProfilesModal } from './ManageProfilesModal';

export function ProfileSwitcher() {
  const { users, currentUser, selectUser } = useUser();

  const [menuOpen, setMenuOpen] = useState(false);
  const [manageOpen, setManageOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement | null>(null);

  useEscapeKey(menuOpen, () => setMenuOpen(false));

  useEffect(() => {
    if (!menuOpen) {
      return;
    }

    function handlePointerDown(e: MouseEvent | TouchEvent) {
      if (
        containerRef.current &&
        !containerRef.current.contains(e.target as Node)
      ) {
        setMenuOpen(false);
      }
    }

    document.addEventListener('mousedown', handlePointerDown);
    document.addEventListener('touchstart', handlePointerDown);
    return () => {
      document.removeEventListener('mousedown', handlePointerDown);
      document.removeEventListener('touchstart', handlePointerDown);
    };
  }, [menuOpen]);

  if (!currentUser) {
    return null;
  }

  function handleSelect(userId: number) {
    setMenuOpen(false);
    selectUser(userId);
  }

  function handleOpenManage() {
    setMenuOpen(false);
    setManageOpen(true);
  }

  return (
    <>
      <div ref={containerRef} className="relative">
        <button
          type="button"
          onClick={() => setMenuOpen((prev) => !prev)}
          aria-haspopup="menu"
          aria-expanded={menuOpen}
          aria-label={`Switch profile (current: ${currentUser.name})`}
          className="inline-flex min-h-11 max-w-[136px] items-center gap-1.5 rounded-xl border border-slate-800 bg-slate-900 px-2.5 text-xs font-semibold text-slate-100 transition hover:border-slate-700 hover:bg-slate-800 active:scale-95"
        >
          <User className="h-3.5 w-3.5 shrink-0 text-emerald-400" />
          <span className="truncate">{currentUser.name}</span>
          <ChevronDown
            className={`h-3.5 w-3.5 shrink-0 text-slate-400 transition-transform ${
              menuOpen ? 'rotate-180' : ''
            }`}
          />
        </button>

        {menuOpen && (
          <div
            role="menu"
            aria-label="Household profiles"
            className="absolute right-0 z-30 mt-2 w-60 max-w-[calc(100vw-2rem)] overflow-hidden rounded-2xl border border-slate-800 bg-slate-900 shadow-2xl shadow-slate-950/80"
          >
            <div className="border-b border-slate-800/80 px-3.5 py-2">
              <p className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                Switch Profile
              </p>
            </div>

            <div className="max-h-60 overflow-y-auto py-1">
              {users.map((user) => {
                const isActive = user.id === currentUser.id;
                return (
                  <button
                    key={user.id}
                    type="button"
                    role="menuitemradio"
                    aria-checked={isActive}
                    onClick={() => handleSelect(user.id)}
                    className={`flex min-h-11 w-full items-center justify-between gap-2 px-3.5 py-2 text-left text-sm transition ${
                      isActive
                        ? 'bg-emerald-500/15 font-semibold text-emerald-200'
                        : 'text-slate-200 hover:bg-slate-800/80'
                    }`}
                  >
                    <span className="truncate">{user.name}</span>
                    {isActive && (
                      <Check className="h-4 w-4 shrink-0 text-emerald-400" />
                    )}
                  </button>
                );
              })}
            </div>

            <div className="border-t border-slate-800 p-1.5">
              <button
                type="button"
                role="menuitem"
                onClick={handleOpenManage}
                className="flex min-h-11 w-full items-center gap-2 rounded-xl px-3 text-left text-xs font-semibold text-slate-200 transition hover:bg-slate-800 hover:text-emerald-300"
              >
                <Users className="h-4 w-4 shrink-0 text-emerald-400" />
                <span>Manage Profiles…</span>
              </button>
            </div>
          </div>
        )}
      </div>

      <ManageProfilesModal
        open={manageOpen}
        onClose={() => setManageOpen(false)}
      />
    </>
  );
}
