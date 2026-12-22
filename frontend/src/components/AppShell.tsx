/**
 * 登录后的主体布局：
 * - 左侧固定导航（移动端为抽屉），菜单项按当前用户角色动态生成；
 * - 顶部移动端栏、内容区 <Outlet />；
 * - 侧边栏底部展示当前用户并内置「修改口令」与「退出登录」。
 * 修改口令成功后主动登出并回到登录页（后端会使所有旧会话失效）。
 */

import type { Icon } from '@phosphor-icons/react';
import {
  Key,
  List,
  ListMagnifyingGlass,
  Lock,
  LockKey,
  PlugsConnected,
  SignOut,
  Sliders,
  SquaresFour,
  UsersThree,
  X,
} from '@phosphor-icons/react';
import { Link, Outlet, useNavigate, useRouterState } from '@tanstack/react-router';
import { useEffect, useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { Role } from '../api/types';
import { useAuth } from '../auth';
import { passwordPolicyError } from '../lib/validation';
import { BrandMark } from './BrandMark';
import { Field } from './Field';
import { Modal } from './Modal';
import { RoleBadge } from './StatusBadge';
import { useToast } from './Toast';

type NavPath = '/' | '/keys' | '/apps' | '/crypto' | '/audit' | '/admin/users' | '/admin/algorithms';

interface NavItem {
  to: NavPath;
  label: string;
  icon: Icon;
}

// 角色中文名与权限说明（侧边栏头像处的 tooltip）。
const ROLE_LABELS: Record<Role, string> = {
  ADMIN: '管理员',
  USER: '使用者',
  AUDITOR: '审计员',
};

const ROLE_NOTES: Record<Role, string> = {
  ADMIN: '管理全部密钥、用户与算法；可代用户执行密码运算',
  USER: '管理自己的密钥并执行密码运算',
  AUDITOR: '只读全部密钥与审计日志',
};

// 按角色裁剪导航：AUDITOR 无密码运算入口；用户管理与算法策略仅 ADMIN 可见。
function navItems(role: Role): NavItem[] {
  const items: NavItem[] = [
    { to: '/', label: '概览', icon: SquaresFour },
    { to: '/keys', label: '密钥管理', icon: Key },
    { to: '/apps', label: '接口接入', icon: PlugsConnected },
  ];
  if (role === 'ADMIN' || role === 'USER') {
    items.push({ to: '/crypto', label: '密码运算', icon: LockKey });
  }
  items.push({ to: '/audit', label: '审计日志', icon: ListMagnifyingGlass });
  if (role === 'ADMIN') {
    items.push(
      { to: '/admin/users', label: '用户管理', icon: UsersThree },
      { to: '/admin/algorithms', label: '算法策略', icon: Sliders },
    );
  }
  return items;
}

// 把当前 pathname 归到对应导航项，/keys/:id 等子路径仍高亮「密钥管理」。
function selectedNav(pathname: string): NavPath {
  if (pathname === '/') return '/';
  if (pathname.startsWith('/keys')) return '/keys';
  if (pathname.startsWith('/apps')) return '/apps';
  if (pathname.startsWith('/crypto')) return '/crypto';
  if (pathname.startsWith('/audit')) return '/audit';
  if (pathname.startsWith('/admin/users')) return '/admin/users';
  if (pathname.startsWith('/admin/algorithms')) return '/admin/algorithms';
  return '/';
}

export function AppShell() {
  const { user, signOut } = useAuth();
  const navigate = useNavigate();
  const pathname = useRouterState({ select: (state) => state.location.pathname });
  const toast = useToast();
  const [navOpen, setNavOpen] = useState(false);
  const [accountOpen, setAccountOpen] = useState(false);
  const [oldPassword, setOldPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  // 路由变化时自动收起移动端导航抽屉。
  useEffect(() => {
    if (pathname) setNavOpen(false);
  }, [pathname]);

  // 路由守卫已保证 user 非空；这里保留判空以收窄类型并兜底。
  if (!user) return null;

  const username = user.username;
  const active = selectedNav(pathname);
  const items = navItems(user.role);

  // 退出登录：signOut 内部无论服务端是否可达都会清空本地会话。
  async function logout() {
    await signOut();
    navigate({ to: '/login' });
  }

  // 修改口令：先做本地策略校验与两次输入一致性检查，再提交；
  // 成功后清理表单并登出，避免旧 token 继续可用。
  async function changePassword() {
    if (!oldPassword) {
      setFormError('请输入当前口令');
      return;
    }
    const policy = passwordPolicyError(username, newPassword);
    if (policy) {
      setFormError(policy);
      return;
    }
    if (newPassword !== confirm) {
      setFormError('两次输入的口令不一致');
      return;
    }
    setSaving(true);
    setFormError(null);
    try {
      await api.changePassword({ oldPassword, newPassword });
      toast.success('口令已修改，请重新登录');
      setAccountOpen(false);
      setOldPassword('');
      setNewPassword('');
      setConfirm('');
      await signOut();
      navigate({ to: '/login' });
    } catch (error) {
      setFormError(errorText(error));
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="flex min-h-screen bg-base-200">
      {navOpen ? (
        <button
          type="button"
          aria-label="关闭导航"
          className="fixed inset-0 z-30 bg-black/30 lg:hidden"
          onClick={() => setNavOpen(false)}
        />
      ) : null}

      <aside
        className={`fixed inset-y-0 left-0 z-40 flex h-screen w-60 shrink-0 flex-col border-r border-base-300 bg-base-100 transition-transform duration-200 lg:sticky lg:top-0 lg:z-auto lg:translate-x-0 ${
          navOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="flex items-center justify-between px-5 pb-4 pt-5">
          <div className="flex items-center gap-2.5">
            <BrandMark size={36} />
            <div>
              <div className="text-[17px] font-semibold leading-none">KeyForge</div>
              <div className="mt-1 text-[11px] text-base-content/45">KMS Console</div>
            </div>
          </div>
          <button
            type="button"
            className="btn btn-circle btn-ghost btn-xs lg:hidden"
            onClick={() => setNavOpen(false)}
            aria-label="关闭导航"
          >
            <X size={16} />
          </button>
        </div>

        <div className="px-5 pb-1.5 pt-1 text-[10px] font-semibold uppercase tracking-[0.14em] text-base-content/35">
          工作台
        </div>
        <nav className="flex-1 space-y-1 overflow-y-auto px-2.5 py-1">
          {items.map((item) => {
            const ItemIcon = item.icon;
            const isActive = active === item.to;
            return (
              <Link
                key={item.to}
                to={item.to}
                aria-current={isActive ? 'page' : undefined}
                className={`flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition-colors ${
                  isActive
                    ? 'bg-primary/10 text-primary'
                    : 'text-base-content/65 hover:bg-base-200 hover:text-base-content'
                }`}
              >
                <ItemIcon size={18} weight={isActive ? 'fill' : 'regular'} />
                {item.label}
              </Link>
            );
          })}
        </nav>

        <div className="border-t border-base-300 px-3.5 py-3.5">
          <div className="flex items-center gap-2">
            <span className="grid h-8 w-8 shrink-0 place-items-center rounded-full bg-primary/10 text-xs font-semibold text-primary">
              {user.username.slice(0, 1).toUpperCase()}
            </span>
            <div className="min-w-0 flex-1">
              <div className="truncate text-[13px] font-semibold leading-tight">{user.username}</div>
              <div className="mt-0.5">
                <span className="tooltip tooltip-top" data-tip={ROLE_NOTES[user.role]}>
                  <span className="inline-flex">
                    <RoleBadge role={user.role} label={ROLE_LABELS[user.role]} />
                  </span>
                </span>
              </div>
            </div>
            <div className="flex items-center">
              <span className="tooltip tooltip-top" data-tip="修改口令">
                <button
                  type="button"
                  className="btn btn-circle btn-ghost btn-sm"
                  onClick={() => setAccountOpen(true)}
                  aria-label="修改口令"
                >
                  <Lock size={16} />
                </button>
              </span>
              <span className="tooltip tooltip-top" data-tip="退出登录">
                <button
                  type="button"
                  className="btn btn-circle btn-ghost btn-sm"
                  onClick={logout}
                  aria-label="退出登录"
                >
                  <SignOut size={16} />
                </button>
              </span>
            </div>
          </div>
          <div className="mt-2.5 flex items-center gap-2 px-0.5 text-[10px] text-base-content/40">
            <span className="badge badge-ghost badge-xs">v0.4</span>
            <span>密钥材料不下发浏览器</span>
          </div>
        </div>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-14 items-center justify-between gap-3 border-b border-base-300 bg-base-100 px-4 lg:hidden">
          <button
            type="button"
            className="btn btn-circle btn-ghost btn-sm"
            onClick={() => setNavOpen(true)}
            aria-label="打开导航"
          >
            <List size={20} />
          </button>
          <div className="flex items-center gap-2">
            <BrandMark size={26} />
            <span className="text-[15px] font-semibold leading-none">KeyForge</span>
          </div>
          <RoleBadge role={user.role} label={ROLE_LABELS[user.role]} />
        </header>

        <main className="flex-1 p-4 sm:p-6 lg:p-7">
          <div className="mx-auto w-full max-w-[1200px]">
            <Outlet />
          </div>
        </main>
      </div>

      <Modal
        open={accountOpen}
        title="修改口令"
        onClose={() => {
          setAccountOpen(false);
          setFormError(null);
        }}
        footer={
          <>
            <button type="button" className="btn btn-ghost btn-sm" onClick={() => setAccountOpen(false)}>
              取消
            </button>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              disabled={saving}
              onClick={changePassword}
            >
              {saving ? <span className="loading loading-spinner loading-xs" /> : null}
              保存
            </button>
          </>
        }
      >
        <div className="flex flex-col gap-4">
          <Field label="当前口令" htmlFor="old-password">
            <input
              id="old-password"
              type="password"
              className="input input-bordered w-full"
              autoComplete="current-password"
              value={oldPassword}
              onChange={(event) => setOldPassword(event.target.value)}
            />
          </Field>
          <Field
            label="新口令"
            htmlFor="new-password"
            hint="至少 10 位，含大写/小写/数字/符号中三类，不含空格"
          >
            <input
              id="new-password"
              type="password"
              className="input input-bordered w-full"
              autoComplete="new-password"
              value={newPassword}
              onChange={(event) => setNewPassword(event.target.value)}
            />
          </Field>
          <Field label="确认新口令" htmlFor="confirm-password" error={formError}>
            <input
              id="confirm-password"
              type="password"
              className="input input-bordered w-full"
              autoComplete="new-password"
              value={confirm}
              onChange={(event) => setConfirm(event.target.value)}
            />
          </Field>
        </div>
      </Modal>
    </div>
  );
}
