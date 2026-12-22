/**
 * 路由表（TanStack Router，基于文件内声明式路由树）。
 * - /login、/register 为公开路由，已登录访问会被重定向回首页。
 * - appRoute 是受保护布局（AppShell），beforeLoad 检查本地会话，未登录重定向 /login。
 * - /crypto 与 /admin/* 额外用 RoleGate 做页面级角色拦截（后端仍会二次校验权限）。
 */

import { Compass } from '@phosphor-icons/react';
import { createRootRoute, createRoute, createRouter, Link, Outlet, redirect } from '@tanstack/react-router';
import { AppShell } from './components/AppShell';
import { RoleGate } from './components/RoleGate';
import { getSession } from './lib/session';
import { AccessPage } from './pages/AccessPage';
import { AlgorithmsPage } from './pages/AlgorithmsPage';
import { AuditPage } from './pages/AuditPage';
import { CryptoPage } from './pages/CryptoPage';
import { DashboardPage } from './pages/DashboardPage';
import { KeyDetailPage } from './pages/KeyDetailPage';
import { KeysPage } from './pages/KeysPage';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';
import { UsersPage } from './pages/UsersPage';

// 所有路由的根布局：仅渲染子路由出口。
function RootLayout() {
  return <Outlet />;
}

// 404 兜底页：路径不存在时展示返回首页入口。
function NotFoundPage() {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center gap-3 bg-base-200 p-6 text-center">
      <span className="grid h-14 w-14 place-items-center rounded-2xl bg-primary/10 text-primary">
        <Compass size={28} weight="duotone" />
      </span>
      <h1 className="text-xl font-semibold">404 · 页面不存在</h1>
      <p className="text-sm text-base-content/60">请求的控制台路径不存在。</p>
      <Link to="/" className="btn btn-primary btn-sm mt-2">
        返回概览
      </Link>
    </div>
  );
}

const rootRoute = createRootRoute({
  component: RootLayout,
  notFoundComponent: NotFoundPage,
});

// 已登录用户访问登录页时直接回首页，避免重复登录。
const loginRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/login',
  component: LoginPage,
  beforeLoad: () => {
    if (getSession()) throw redirect({ to: '/' });
  },
});

// 同上：已登录用户访问注册页时回首页。
const registerRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/register',
  component: RegisterPage,
  beforeLoad: () => {
    if (getSession()) throw redirect({ to: '/' });
  },
});

// 受保护布局路由：无本地会话时在进入页面前重定向到登录页。
const appRoute = createRoute({
  getParentRoute: () => rootRoute,
  id: 'app',
  component: AppShell,
  beforeLoad: () => {
    if (!getSession()) throw redirect({ to: '/login' });
  },
});

const indexRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/',
  component: DashboardPage,
});

const keysRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/keys',
  component: KeysPage,
});

const keyDetailRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/keys/$id',
  component: KeyDetailPage,
});

const appsRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/apps',
  component: AccessPage,
});

// 密码运算仅对 ADMIN / USER 开放，AUDITOR 只读，不展示该功能。
const cryptoRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/crypto',
  component: () => (
    <RoleGate allow={['ADMIN', 'USER']}>
      <CryptoPage />
    </RoleGate>
  ),
});

const auditRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/audit',
  component: AuditPage,
});

// 用户管理仅 ADMIN 可访问；其余角色看到 403 提示页。
const usersRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/admin/users',
  component: () => (
    <RoleGate allow={['ADMIN']}>
      <UsersPage />
    </RoleGate>
  ),
});

// 算法策略（全局开关）仅 ADMIN 可访问。
const algorithmsRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/admin/algorithms',
  component: () => (
    <RoleGate allow={['ADMIN']}>
      <AlgorithmsPage />
    </RoleGate>
  ),
});

export const routeTree = rootRoute.addChildren([
  loginRoute,
  registerRoute,
  appRoute.addChildren([
    indexRoute,
    keysRoute,
    keyDetailRoute,
    appsRoute,
    cryptoRoute,
    auditRoute,
    usersRoute,
    algorithmsRoute,
  ]),
]);

export const router = createRouter({ routeTree });

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router;
  }
}
