/**
 * Vite 配置：
 * - 开发服务器固定 127.0.0.1:5173，把 /api 与 /health 代理到本机后端 :8080；
 * - 构建产物输出 dist/，关闭 sourcemap；
 * - 同时承载 Vitest 配置（jsdom 环境 + setup 文件）。
 */

import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  // 代理目标为本机后端；允许的 Host 后缀便于通过内网穿透域名访问开发服务器。
  server: {
    port: 5173,
    strictPort: true,
    allowedHosts: ['.runkiri.cloud'],
    fs: { allow: ['..'] },
    proxy: {
      '/health': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: false,
      },
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: false,
      },
    },
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
  },
  // 单测只匹配 src 下的 *.test.ts(x)，不加载 CSS，由 test/setup.ts 注入浏览器 API 桩。
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    include: ['src/**/*.test.{ts,tsx}'],
    css: false,
  },
});
