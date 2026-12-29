import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ActiveSessionPage } from './pages/ActiveSessionPage';
import { RotationHomePage } from './pages/RotationHomePage';

export function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<RotationHomePage />} />
        <Route path="/session/:sessionId" element={<ActiveSessionPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}

export default App;
