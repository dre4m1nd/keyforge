/**
 * 通用模态框，基于原生 <dialog>（showModal 提供焦点陷阱与 ESC 关闭）。
 * open 变化时同步调用 showModal/close；点击遮罩或按 ESC 触发 onClose。
 * size 接收 Tailwind 宽度类（如 max-w-lg / max-w-3xl）。
 */

import { X } from '@phosphor-icons/react';
import type { ReactNode } from 'react';
import { useEffect, useRef } from 'react';

export function Modal({
  open,
  title,
  onClose,
  children,
  footer,
  size = 'max-w-lg',
}: {
  open: boolean;
  title: ReactNode;
  onClose: () => void;
  children: ReactNode;
  footer?: ReactNode;
  size?: string;
}) {
  const ref = useRef<HTMLDialogElement>(null);

  // React 状态与原生 dialog 的 open 状态保持一致。
  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    if (open && !dialog.open) {
      dialog.showModal();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  return (
    <dialog
      ref={ref}
      className="modal"
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <div className={`modal-box w-11/12 ${size} max-h-[88vh] rounded-2xl bg-base-100 p-0 overflow-hidden`}>
        <div className="flex items-center justify-between gap-3 border-b border-base-300 px-5 py-4">
          <h3 className="text-base font-semibold">{title}</h3>
          <button
            type="button"
            className="btn btn-circle btn-ghost btn-sm"
            onClick={onClose}
            aria-label="关闭"
          >
            <X size={18} />
          </button>
        </div>
        <div className="max-h-[68vh] overflow-y-auto p-5">{children}</div>
        {footer ? (
          <div className="flex flex-wrap justify-end gap-2 border-t border-base-300 bg-base-200/50 px-5 py-3.5">
            {footer}
          </div>
        ) : null}
      </div>
    </dialog>
  );
}
