/**
 * 全局轻提示：Context + Provider 在右上角渲染 toast 队列。
 * push 后 2.8 秒自动移除；组件通过 useToast() 调用 success/error/info/warning。
 */

import { CheckCircle, Info, Warning, WarningCircle } from '@phosphor-icons/react';
import type { ReactNode } from 'react';
import { createContext, useCallback, useContext, useMemo, useRef, useState } from 'react';

type ToastKind = 'success' | 'error' | 'info' | 'warning';

interface ToastItem {
  id: number;
  kind: ToastKind;
  text: string;
}

interface ToastApi {
  success: (text: string) => void;
  error: (text: string) => void;
  info: (text: string) => void;
  warning: (text: string) => void;
}

const ToastContext = createContext<ToastApi | null>(null);

const ALERT_CLASS: Record<ToastKind, string> = {
  success: 'alert-success',
  error: 'alert-error',
  info: 'alert-info',
  warning: 'alert-warning',
};

const ICONS: Record<ToastKind, ReactNode> = {
  success: <CheckCircle size={18} weight="fill" />,
  error: <WarningCircle size={18} weight="fill" />,
  info: <Info size={18} weight="fill" />,
  warning: <Warning size={18} weight="fill" />,
};

export function ToastProvider({ children }: { children: ReactNode }) {
  // counter 用 ref 递增生成唯一 id；定时器只按 id 过滤自身那条，避免重复 toast 互删。
  const [items, setItems] = useState<ToastItem[]>([]);
  const counter = useRef(0);

  const push = useCallback((kind: ToastKind, text: string) => {
    counter.current += 1;
    const id = counter.current;
    setItems((current) => [...current, { id, kind, text }]);
    window.setTimeout(() => {
      setItems((current) => current.filter((item) => item.id !== id));
    }, 2800);
  }, []);

  const api = useMemo<ToastApi>(
    () => ({
      success: (text) => push('success', text),
      error: (text) => push('error', text),
      info: (text) => push('info', text),
      warning: (text) => push('warning', text),
    }),
    [push],
  );

  return (
    <ToastContext.Provider value={api}>
      {children}
      <div className="toast toast-top toast-end z-[100]">
        {items.map((item) => (
          <div
            key={item.id}
            role="alert"
            className={`alert ${ALERT_CLASS[item.kind]} kf-fade-in shadow-lg text-sm`}
          >
            {ICONS[item.kind]}
            <span>{item.text}</span>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}

export function useToast(): ToastApi {
  const value = useContext(ToastContext);
  if (!value) {
    throw new Error('useToast must be used inside ToastProvider');
  }
  return value;
}
