import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ActiveSessionPage } from './pages/ActiveSessionPage';
import { HistoryPage } from './pages/HistoryPage';
import { RotationHomePage } from './pages/RotationHomePage';
import { WeeklyVolumePage } from './pages/WeeklyVolumePage';

export function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<RotationHomePage />} />
        <Route path="/history" element={<HistoryPage />} />
        <Route path="/stats" element={<WeeklyVolumePage />} />
        <Route path="/session/:sessionId" element={<ActiveSessionPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}

export default App;
