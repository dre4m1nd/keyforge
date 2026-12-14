import { Result } from 'antd';
import { Route, Routes } from 'react-router-dom';
import { AppShell } from './components/AppShell';
import { RequireAuth, RequireRole } from './components/Guards';
import { AuditPage } from './pages/AuditPage';
import { ConsolePage } from './pages/ConsolePage';
import { LoginPage } from './pages/LoginPage';

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route
        element={
          <RequireAuth>
            <AppShell />
          </RequireAuth>
        }
      >
        <Route index element={<ConsolePage />} />
        <Route
          path="/audit"
          element={
            <RequireRole allow="AUDITOR">
              <AuditPage />
            </RequireRole>
          }
        />
        <Route path="*" element={<Result status={404} title="页面不存在" subTitle="请求的控制台路径不存在。" />} />
      </Route>
    </Routes>
  );
}
