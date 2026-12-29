import { NavLink } from 'react-router-dom';
import { BarChart3, Dumbbell, TrendingUp } from 'lucide-react';

const NAV_ITEMS = [
  { to: '/', label: 'Today', icon: Dumbbell, end: true },
  { to: '/history', label: 'History', icon: TrendingUp, end: false },
  { to: '/stats', label: 'Volume', icon: BarChart3, end: false },
] as const;

export function BottomNav() {
  return (
    <nav
      aria-label="Primary navigation"
      className="fixed inset-x-0 bottom-0 z-30 border-t border-slate-800/90 bg-slate-950/95 backdrop-blur-md"
    >
      <div className="mx-auto grid h-16 max-w-lg grid-cols-3 px-2">
        {NAV_ITEMS.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            className={({ isActive }) =>
              `relative flex flex-col items-center justify-center gap-1 rounded-xl text-xs font-semibold transition active:scale-95 ${
                isActive
                  ? 'text-emerald-400'
                  : 'text-slate-400 hover:text-slate-200'
              }`
            }
          >
            {({ isActive }) => (
              <>
                {isActive && (
                  <span className="absolute top-0 h-0.5 w-10 rounded-full bg-emerald-400" />
                )}
                <Icon className="h-5 w-5" />
                <span>{label}</span>
              </>
            )}
          </NavLink>
        ))}
      </div>
    </nav>
  );
}
