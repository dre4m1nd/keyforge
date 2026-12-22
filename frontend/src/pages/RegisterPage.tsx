/**
 * 注册页：自助创建普通 USER 账号（角色固定为 USER，管理员由后台管理）。
 * 数据来源：`api.register` 调用后端 `/auth/register`。
 * 关键流程：提交时依次校验用户名格式、口令策略和两次口令一致性；
 * 注册成功后不自动登录，提示用户后跳转 `/login`。
 */
import { ArrowLeft, Lock, User, UserPlus, WarningCircle } from '@phosphor-icons/react';
import { Link, useNavigate } from '@tanstack/react-router';
import { useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import { BrandMark } from '../components/BrandMark';
import { Field } from '../components/Field';
import { useToast } from '../components/Toast';
import { passwordPolicyError, usernameError } from '../lib/validation';

/**
 * 注册页主组件：收集用户名、口令与确认口令，并展示表单校验/接口错误。
 */
export function RegisterPage() {
  const navigate = useNavigate();
  const toast = useToast();
  // 表单状态；任意输入变更都会清空当前错误提示。
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  /**
   * 处理注册提交：
   * 1. `usernameError` 校验用户名（3–32 位字母/数字/点/下划线/连字符）；
   * 2. `passwordPolicyError` 校验口令（至少 10 位、不含空格、至少三类字符、不得与用户名相同）；
   * 3. 校验两次口令一致；
   * 4. 调用 `api.register`，成功后提示并跳转登录页，接口错误经 `errorText` 转为中文提示。
   */
  async function register(event: React.FormEvent) {
    event.preventDefault();
    // 前端先做用户名格式校验，避免无效请求打到后端。
    const nameIssue = usernameError(username.trim());
    if (nameIssue) {
      setError(nameIssue);
      return;
    }
    // 口令策略校验需同时传入用户名，用于判断口令是否与用户名相同。
    const policy = passwordPolicyError(username.trim(), password);
    if (policy) {
      setError(policy);
      return;
    }
    // 二次输入仅在前端比对，后端只接收最终口令。
    if (password !== confirm) {
      setError('两次输入的口令不一致');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      // 注册仅创建账号，不返回会话；因此提示用户后跳转登录页手动登录。
      await api.register(username.trim(), password);
      toast.success('注册成功，请登录');
      navigate({ to: '/login' });
    } catch (registerError) {
      setError(errorText(registerError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="kf-auth-bg grid min-h-screen place-items-center p-4 sm:p-6">
      <div className="kf-card w-full max-w-[460px] p-5 sm:p-8">
        <div className="mb-5 flex items-center gap-2.5">
          <BrandMark size={36} />
          <div>
            <div className="text-[17px] font-semibold leading-none">KeyForge</div>
            <div className="mt-1 text-[11px] text-base-content/45">最小化密钥管理服务</div>
          </div>
        </div>

        <p className="mb-1 text-[10px] font-semibold uppercase tracking-[0.16em] text-primary">
          CREATE ACCOUNT
        </p>
        <h2 className="text-xl font-semibold tracking-tight">注册使用者账号</h2>
        <p className="mb-5 mt-1 text-xs text-base-content/55">自助注册仅创建 USER 账号</p>

        <form className="flex flex-col gap-4" onSubmit={register}>
          <Field label="用户名" htmlFor="register-username" hint="3–32 位字母、数字、点、下划线或连字符">
            <div className="input input-bordered flex w-full items-center gap-2">
              <User size={16} className="text-base-content/40" />
              <input
                id="register-username"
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
          <Field
            label="口令"
            htmlFor="register-password"
            hint="至少 10 位，含大写/小写/数字/符号中三类，不含空格"
          >
            <div className="input input-bordered flex w-full items-center gap-2">
              <Lock size={16} className="text-base-content/40" />
              <input
                id="register-password"
                type="password"
                className="grow"
                autoComplete="new-password"
                placeholder="口令"
                value={password}
                onChange={(event) => {
                  setPassword(event.target.value);
                  setError(null);
                }}
              />
            </div>
          </Field>
          <Field label="确认口令" htmlFor="register-confirm" error={error}>
            <div className="input input-bordered flex w-full items-center gap-2">
              <Lock size={16} className="text-base-content/40" />
              <input
                id="register-confirm"
                type="password"
                className="grow"
                autoComplete="new-password"
                placeholder="确认口令"
                value={confirm}
                onChange={(event) => {
                  setConfirm(event.target.value);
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
            {submitting ? <span className="loading loading-spinner loading-sm" /> : <UserPlus size={17} />}
            注册
          </button>
        </form>

        <div className="mt-4 flex justify-center">
          <Link
            to="/login"
            className="inline-flex items-center gap-1.5 text-xs font-medium text-primary hover:underline"
          >
            <ArrowLeft size={14} /> 返回登录
          </Link>
        </div>
      </div>
    </div>
  );
}
