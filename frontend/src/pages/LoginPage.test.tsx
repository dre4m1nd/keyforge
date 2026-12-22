// 登录页集成测试：用真实路由树渲染 /login，断言真实登录表单存在且没有原型期的角色切换。
import { createMemoryHistory, createRouter, RouterProvider } from '@tanstack/react-router';
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { AuthProvider } from '../auth';
import { ToastProvider } from '../components/Toast';
import { routeTree } from '../router';
import { LoginPage } from './LoginPage';

describe('LoginPage', () => {
  it('renders the real login form without prototype role switching', async () => {
    const router = createRouter({
      routeTree,
      history: createMemoryHistory({ initialEntries: ['/login'] }),
    });
    render(
      <AuthProvider>
        <ToastProvider>
          <RouterProvider router={router} />
        </ToastProvider>
      </AuthProvider>,
    );

    expect(await screen.findByText('KeyForge')).toBeInTheDocument();
    expect(screen.getByLabelText('用户名')).toBeInTheDocument();
    expect(screen.getByLabelText('口令')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /登\s*录/ })).toBeInTheDocument();
    expect(screen.queryByText('角色切换')).not.toBeInTheDocument();
    expect(LoginPage).toBeDefined();
  });
});
