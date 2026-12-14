import { Result } from 'antd';
import { Navigate, Route, Routes } from 'react-router-dom';
import { AppShell } from './components/AppShell';
import { RequireAuth, RequireRole } from './components/Guards';
import { AuditPage } from './pages/AuditPage';
import { CryptoPage } from './pages/CryptoPage';
import { DashboardPage } from './pages/DashboardPage';
import { KeyDetailPage } from './pages/KeyDetailPage';
import { KeysPage } from './pages/KeysPage';
import { LoginPage } from './pages/LoginPage';
import { UsersPage } from './pages/UsersPage';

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
        <Route index element={<DashboardPage />} />
        <Route path="/keys" element={<KeysPage />} />
        <Route path="/keys/:id" element={<KeyDetailPage />} />
        <Route
          path="/crypto"
          element={
            <RequireRole allow="USER">
              <CryptoPage />
            </RequireRole>
          }
        />
        <Route
          path="/audit"
          element={
            <RequireRole allow="AUDITOR">
              <AuditPage />
            </RequireRole>
          }
        />
        <Route
          path="/admin/users"
          element={
            <RequireRole allow="ADMIN">
              <UsersPage />
            </RequireRole>
          }
        />
        <Route path="/account" element={<Navigate to="/" replace />} />
        <Route
          path="*"
          element={<Result status="404" title="页面不存在" subTitle="请求的控制台路径不存在。" />}
        />
      </Route>
    </Routes>
  );
}
