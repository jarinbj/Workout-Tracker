import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { Dumbbell, Loader2 } from 'lucide-react';
import { ErrorBanner } from './components/ErrorBanner';
import { FirstProfileScreen } from './components/FirstProfileScreen';
import { UserProvider, useUser } from './context/UserContext';
import { ActiveSessionPage } from './pages/ActiveSessionPage';
import { HistoryPage } from './pages/HistoryPage';
import { RotationHomePage } from './pages/RotationHomePage';
import { WeeklyVolumePage } from './pages/WeeklyVolumePage';

function AppRoutes() {
  const { loading, isSwitchingRoute, error, users, currentUser, refreshUsers } =
    useUser();

  if (loading) {
    return (
      <div className="flex min-h-dvh flex-col items-center justify-center bg-slate-950 px-4 text-slate-100">
        <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-emerald-500/15 text-emerald-400 ring-1 ring-emerald-500/30">
          <Dumbbell className="h-7 w-7" />
        </div>
        <div className="mt-4 flex items-center gap-2 text-sm font-medium text-slate-400">
          <Loader2 className="h-4 w-4 animate-spin text-emerald-400" />
          <span>Loading profiles…</span>
        </div>
      </div>
    );
  }

  if (isSwitchingRoute) {
    return <div className="min-h-dvh bg-slate-950" />;
  }

  if (error && users.length === 0) {
    return (
      <div className="flex min-h-dvh items-center justify-center bg-slate-950 px-4 text-slate-100">
        <div className="w-full max-w-md space-y-4">
          <div className="flex items-center justify-center gap-2.5">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-400 ring-1 ring-emerald-500/30">
              <Dumbbell className="h-5 w-5" />
            </div>
            <h1 className="text-lg font-bold tracking-tight text-white">
              Workout Tracker
            </h1>
          </div>
          <ErrorBanner error={error} onRetry={() => void refreshUsers()} />
        </div>
      </div>
    );
  }

  if (users.length === 0 || !currentUser) {
    return <FirstProfileScreen />;
  }

  return (
    <Routes key={currentUser.id}>
      <Route path="/" element={<RotationHomePage />} />
      <Route path="/history" element={<HistoryPage />} />
      <Route path="/stats" element={<WeeklyVolumePage />} />
      <Route path="/session/:sessionId" element={<ActiveSessionPage />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

export function App() {
  return (
    <BrowserRouter>
      <UserProvider>
        <AppRoutes />
      </UserProvider>
    </BrowserRouter>
  );
}

export default App;
