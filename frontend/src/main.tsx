/**
 * 应用入口：挂载 React 根节点并组装全局 Provider。
 * 层级：QueryClientProvider（服务端状态）→ AuthProvider（登录会话）→ ToastProvider（全局提示）→ RouterProvider。
 */

import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { RouterProvider } from '@tanstack/react-router';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { AuthProvider } from './auth';
import { ToastProvider } from './components/Toast';
import { router } from './router';
import './styles.css';

// 全局查询默认值：失败重试 1 次、窗口重获焦点不自动重取、5 秒内数据视为新鲜。
const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
      staleTime: 5_000,
    },
  },
});

const rootElement = document.getElementById('root');
if (!rootElement) {
  throw new Error('root element not found');
}

createRoot(rootElement).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <ToastProvider>
          <RouterProvider router={router} />
        </ToastProvider>
      </AuthProvider>
    </QueryClientProvider>
  </StrictMode>,
);
