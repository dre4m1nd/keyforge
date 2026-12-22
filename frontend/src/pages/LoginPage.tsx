/**
 * 登录页：左侧展示 KeyForge 品牌与角色说明，右侧提供登录表单。
 * 数据来源：`api.login` 调后端 `/auth/login`；认证状态由 `useAuth().signIn` 写入。
 * 关键流程：
 * 1. 普通登录成功后调用 `signIn` 保存会话并跳转首页。
 * 2. 后端返回 403 + KF-1003（首次登录/口令被重置）时进入强制改密模式：
 *    响应体携带临时 token 与 user，前端用该临时 token 调 `api.changePassword`，
 *    改密成功后用新口令重新 `api.login`，再写入会话并跳转首页。
 */
import { ArrowRight, Crown, Lock, ShieldCheck, SignIn, User, WarningCircle } from '@phosphor-icons/react';
import { Link, useNavigate } from '@tanstack/react-router';
import { useState } from 'react';
import { api } from '../api';
import { errorText, isForcedPasswordChange } from '../api/errors';
import type { User as UserView } from '../api/types';
import { useAuth } from '../auth';
import { BrandMark } from '../components/BrandMark';
import { Field } from '../components/Field';
import { useToast } from '../components/Toast';
import { passwordPolicyError } from '../lib/validation';

// 强制改密所需的临时上下文：后端下发的临时 token、用户名、旧口令与用户信息。
interface ForcedState {
  token: string;
  username: string;
  oldPassword: string;
  user: UserView;
}

// 左侧角色介绍卡片，仅用于静态展示，不影响登录逻辑。
const ROLE_CARDS = [
  {
    code: '01',
    label: '管理员',
    title: 'ADMIN',
    icon: Crown,
    text: '管理全部密钥、用户与算法策略',
  },
  {
    code: '02',
    label: '使用者',
    title: 'USER',
    icon: User,
    text: '管理自己的密钥并执行密码运算',
  },
  {
    code: '03',
    label: '审计员',
    title: 'AUDITOR',
    icon: ShieldCheck,
    text: '只读密钥元数据与审计日志',
  },
];

/**
 * 登录页主组件。
 * 同一表单区域根据 `forced` 是否为空在“登录表单”和“设置新口令”两种模式间切换。
 */
export function LoginPage() {
  const { signIn } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  // 登录表单状态
  const [username, setUsername] = useState('admin');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  // 强制改密模式状态：非空时展示改密表单并替代普通登录表单
  const [forced, setForced] = useState<ForcedState | null>(null);
  const [newPassword, setNewPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [forceError, setForceError] = useState<string | null>(null);

  /**
   * 处理登录提交：
   * - 先做非空校验；
   * - 调用 `api.login`，成功则写入会话并跳转首页；
   * - 若抛出 KF-1003 且响应带 token/user，则进入强制改密模式，
   *   并保留本次输入的用户名与旧口令用于后续改密；
   * - 其他错误统一经 `errorText` 转为中文提示展示。
   */
  async function login(event: React.FormEvent) {
    event.preventDefault();
    if (!username.trim() || !password) {
      setError('请输入用户名和口令');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const result = await api.login(username.trim(), password);
      signIn(result.token, result.user);
      navigate({ to: '/' });
    } catch (loginError) {
      // 后端 403 KF-1003：登录被拦截，但允许用响应中的临时 token 直接改密。
      if (isForcedPasswordChange(loginError) && loginError.payload.user) {
        setForced({
          token: loginError.payload.token,
          username: username.trim(),
          oldPassword: password,
          user: loginError.payload.user,
        });
        setForceError(null);
      } else {
        setError(errorText(loginError));
      }
    } finally {
      setSubmitting(false);
    }
  }

  /**
   * 处理强制改密提交：
   * 先按口令策略与两次输入一致性做前端校验，
   * 再用临时 token 调用 `api.changePassword`；
   * 改密成功后用新口令重新登录，写入会话并跳转首页。
   */
  async function changePassword(event: React.FormEvent) {
    event.preventDefault();
    if (!forced) return;
    const policy = passwordPolicyError(forced.username, newPassword);
    if (policy) {
      setForceError(policy);
      return;
    }
    if (newPassword !== confirm) {
      setForceError('两次输入的口令不一致');
      return;
    }
    setSubmitting(true);
    setForceError(null);
    try {
      // 使用 403 响应携带的临时 token 完成改密，该 token 不可用于正常业务请求。
      await api.changePassword({ oldPassword: forced.oldPassword, newPassword }, forced.token);
      // 改密后需用新口令重新登录，获取正式会话。
      const result = await api.login(forced.username, newPassword);
      toast.success('口令已修改，已登录');
      signIn(result.token, result.user);
      navigate({ to: '/' });
    } catch (changeError) {
      setForceError(errorText(changeError));
    } finally {
      setSubmitting(false);
    }
  }

  // `forced` 存在时渲染强制改密表单，否则渲染普通登录表单。
  return (
    <div className="kf-auth-bg grid min-h-screen place-items-center p-4 sm:p-6">
      <div className="kf-card w-full max-w-[1040px] p-5 sm:p-8">
        <div className="grid gap-7 lg:grid-cols-[1.15fr_0.85fr] lg:gap-8">
          <section className="flex flex-col">
            <div className="mb-5 flex items-center gap-2.5">
              <BrandMark size={36} />
              <div>
                <div className="text-[17px] font-semibold leading-none">KeyForge</div>
                <div className="mt-1 text-[11px] text-base-content/45">最小化密钥管理服务</div>
              </div>
            </div>

            <p className="mb-5 text-sm leading-relaxed text-base-content/60">
              自建密钥、在线轮换、国密加解密与签名验签，全链路操作留痕。
            </p>

            <div className="mb-5 grid gap-2.5 sm:grid-cols-3">
              {ROLE_CARDS.map((role) => {
                const RoleIcon = role.icon;
                return (
                  <div key={role.title} className="rounded-xl border border-base-300 bg-base-100 p-3.5">
                    <div className="mb-2 flex items-center gap-2">
                      <span className="grid h-7 w-7 place-items-center rounded-lg bg-primary/10 text-primary">
                        <RoleIcon size={15} weight="fill" />
                      </span>
                      <span className="text-[10px] font-semibold uppercase tracking-wider text-primary">
                        {role.code} / {role.label}
                      </span>
                    </div>
                    <div className="text-[13px] font-semibold">{role.title}</div>
                    <p className="mt-1 text-xs leading-relaxed text-base-content/55">{role.text}</p>
                  </div>
                );
              })}
            </div>

            <div className="mt-auto flex items-center gap-2 text-[11px] text-base-content/40">
              <Lock size={13} />
              密钥材料只在服务端生成与解密
            </div>
          </section>

          <section className="flex flex-col justify-center rounded-2xl border border-base-300 bg-base-200/40 p-5 sm:p-6">
            {forced ? (
              <>
                <div className="mb-4">
                  <span className="badge badge-warning badge-sm gap-1.5 font-medium">
                    <ShieldCheck size={13} weight="fill" /> 需要修改口令
                  </span>
                  <h2 className="mt-2 text-xl font-semibold tracking-tight">设置新口令</h2>
                  <p className="mt-1 text-xs text-base-content/55">
                    {forced.user.username} 首次登录或口令已被重置
                  </p>
                </div>
                <div role="alert" className="alert alert-warning mb-4 py-2.5 text-xs">
                  <WarningCircle size={16} weight="fill" />
                  <span>当前会话仅可用于改密与登出</span>
                </div>
                <form className="flex flex-col gap-4" onSubmit={changePassword}>
                  <Field label="新口令" htmlFor="force-new-password" hint="至少 10 位，含三类字符，不含空格">
                    <input
                      id="force-new-password"
                      type="password"
                      className="input input-bordered w-full"
                      autoComplete="new-password"
                      value={newPassword}
                      onChange={(event) => {
                        setNewPassword(event.target.value);
                        setForceError(null);
                      }}
                    />
                  </Field>
                  <Field label="确认新口令" htmlFor="force-confirm-password" error={forceError}>
                    <input
                      id="force-confirm-password"
                      type="password"
                      className="input input-bordered w-full"
                      autoComplete="new-password"
                      value={confirm}
                      onChange={(event) => {
                        setConfirm(event.target.value);
                        setForceError(null);
                      }}
                    />
                  </Field>
                  <button type="submit" className="btn btn-primary w-full" disabled={submitting}>
                    {submitting ? (
                      <span className="loading loading-spinner loading-sm" />
                    ) : (
                      <SignIn size={17} />
                    )}
                    修改口令并登录
                  </button>
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm w-full"
                    onClick={() => {
                      setForced(null);
                      setNewPassword('');
                      setConfirm('');
                      setForceError(null);
                    }}
                  >
                    返回登录
                  </button>
                </form>
              </>
            ) : (
              <>
                <div className="mb-5">
                  <p className="mb-1 text-[10px] font-semibold uppercase tracking-[0.16em] text-primary">
                    SIGN IN
                  </p>
                  <h2 className="text-xl font-semibold tracking-tight">登录控制台</h2>
                  <p className="mt-1 text-xs text-base-content/55">使用已有账号登录</p>
                </div>
                <form className="flex flex-col gap-4" onSubmit={login}>
                  <Field label="用户名" htmlFor="login-username">
                    <div className="input input-bordered flex w-full items-center gap-2">
                      <User size={16} className="text-base-content/40" />
                      <input
                        id="login-username"
                        type="text"
                        className="grow"
                        autoComplete="username"
                        placeholder="用户名"
                        value={username}
                        onChange={(event) => {
                          setUsername(event.target.value);
                          setError(null);
                        }}
                      />
                    </div>
                  </Field>
                  <Field label="口令" htmlFor="login-password">
                    <div className="input input-bordered flex w-full items-center gap-2">
                      <Lock size={16} className="text-base-content/40" />
                      <input
                        id="login-password"
                        type="password"
                        className="grow"
                        autoComplete="current-password"
                        placeholder="口令"
                        value={password}
                        onChange={(event) => {
                          setPassword(event.target.value);
                          setError(null);
                        }}
                      />
                    </div>
                  </Field>
                  {error ? (
                    <div role="alert" className="alert alert-error py-2.5 text-xs">
                      <WarningCircle size={16} weight="fill" />
                      <span>{error}</span>
                    </div>
                  ) : null}
                  <button type="submit" className="btn btn-primary w-full" disabled={submitting}>
                    {submitting ? <span className="loading loading-spinner loading-sm" /> : null}
                    登录
                    <ArrowRight size={16} />
                  </button>
                </form>
                <div className="mt-4 flex items-center justify-center gap-1.5 text-xs text-base-content/50">
                  还没有账号？
                  <Link to="/register" className="font-medium text-primary hover:underline">
                    注册使用者账号
                  </Link>
                </div>
              </>
            )}
          </section>
        </div>
      </div>
    </div>
  );
}
