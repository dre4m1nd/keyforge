import { Alert, Button, Card, Form, Input, Space, Typography } from 'antd';
import { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { api } from '../api';
import { errorText, isForcedPasswordChange } from '../api/errors';
import type { User } from '../api/types';
import { useAuth } from '../auth';

interface LoginValues {
  username: string;
  password: string;
}

interface ForcedState {
  token: string;
  username: string;
  oldPassword: string;
  user: User;
}

export function LoginPage() {
  const { session, signIn } = useAuth();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [forced, setForced] = useState<ForcedState | null>(null);

  if (session) {
    return <Navigate to="/" replace />;
  }

  async function login(values: LoginValues) {
    setSubmitting(true);
    setError(null);
    try {
      const result = await api.login(values.username, values.password);
      signIn(result.token, result.user);
      navigate('/', { replace: true });
    } catch (loginError) {
      if (isForcedPasswordChange(loginError)) {
        const payload = loginError.payload;
        if (payload.user) {
          setForced({
            token: payload.token,
            username: values.username,
            oldPassword: values.password,
            user: payload.user,
          });
        } else {
          setError('首次登录需要修改口令，但服务端未返回用户信息');
        }
      } else {
        setError(errorText(loginError));
      }
    } finally {
      setSubmitting(false);
    }
  }

  async function changePassword(values: { newPassword: string; confirm: string }) {
    if (!forced) return;
    setSubmitting(true);
    setError(null);
    try {
      await api.changePassword(
        { oldPassword: forced.oldPassword, newPassword: values.newPassword },
        forced.token,
      );
      const result = await api.login(forced.username, values.newPassword);
      signIn(result.token, result.user);
      navigate('/', { replace: true });
    } catch (changeError) {
      setError(errorText(changeError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="kf-login-bg">
      <Card className="kf-login-card" variant="borderless">
        <Space direction="vertical" size={18} style={{ width: '100%' }}>
          <div className="kf-brand kf-login-brand">
            <div className="kf-brand-mark">KF</div>
            <div>
              <div className="kf-brand-name">KeyForge</div>
              <div className="kf-brand-sub">最小化密钥管理服务与密码运算服务 · T4</div>
            </div>
          </div>

          {forced ? (
            <>
              <Alert
                type="warning"
                showIcon
                message={`${forced.user.username} 首次登录或口令已被重置`}
                description="继续使用前必须设置新口令；当前会话仅可用于改密与登出。"
              />
              <Form<{ newPassword: string; confirm: string }>
                layout="vertical"
                requiredMark={false}
                onFinish={changePassword}
                size="large"
              >
                <Form.Item
                  label="新口令"
                  name="newPassword"
                  rules={[
                    { required: true, message: '请输入新口令' },
                    { min: 10, message: '至少 10 个字符' },
                  ]}
                >
                  <Input.Password autoFocus autoComplete="new-password" />
                </Form.Item>
                <Form.Item
                  label="确认新口令"
                  name="confirm"
                  dependencies={['newPassword']}
                  rules={[
                    { required: true, message: '请再次输入新口令' },
                    ({ getFieldValue }) => ({
                      validator(_, value) {
                        if (!value || getFieldValue('newPassword') === value) {
                          return Promise.resolve();
                        }
                        return Promise.reject(new Error('两次输入的口令不一致'));
                      },
                    }),
                  ]}
                >
                  <Input.Password autoComplete="new-password" />
                </Form.Item>
                {error ? <Alert type="error" showIcon message={error} className="kf-form-error" /> : null}
                <Button type="primary" htmlType="submit" block loading={submitting}>
                  修改口令并登录
                </Button>
              </Form>
            </>
          ) : (
            <>
              <Typography.Paragraph type="secondary" className="kf-login-sub">
                使用管理员分配的账户登录。令牌仅存于内存 + sessionStorage；页面不接触任何密钥材料。
              </Typography.Paragraph>
              <Form<LoginValues>
                layout="vertical"
                requiredMark={false}
                onFinish={login}
                size="large"
                initialValues={{ username: 'admin' }}
              >
                <Form.Item
                  label="用户名"
                  name="username"
                  rules={[{ required: true, message: '请输入用户名' }]}
                >
                  <Input autoFocus autoComplete="username" />
                </Form.Item>
                <Form.Item label="口令" name="password" rules={[{ required: true, message: '请输入口令' }]}>
                  <Input.Password autoComplete="current-password" />
                </Form.Item>
                {error ? <Alert type="error" showIcon message={error} className="kf-form-error" /> : null}
                <Button type="primary" htmlType="submit" block loading={submitting}>
                  登录
                </Button>
              </Form>
              <Typography.Text type="secondary" className="kf-login-note">
                首次登录会进入强制改密流程。角色由服务端会话与 RBAC 判定，前端隐藏按钮不等于授权。
              </Typography.Text>
            </>
          )}
        </Space>
      </Card>
    </div>
  );
}
