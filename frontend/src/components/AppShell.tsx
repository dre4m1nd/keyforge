import { Alert, App as AntApp, Button, Form, Input, Layout, Menu, Modal, Space, Tag, Typography } from 'antd';
import { useState } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { Role } from '../api/types';
import { useAuth } from '../auth';

const { Header, Sider, Content } = Layout;

const ROLE_LABELS: Record<Role, string> = {
  ADMIN: '管理员',
  USER: '使用者',
  AUDITOR: '审计员',
};

const ROLE_NOTES: Record<Role, string> = {
  ADMIN: '管理员：创建/吊销/销毁密钥；按职责分离，不显示密码运算与审计明细。',
  USER: '使用者：用管理员创建的密钥执行加解密/签名验签，看不到密钥管理操作。',
  AUDITOR: '审计员：只读密钥元数据与审计日志，不能执行密钥或运算操作。',
};

function navItems(role: Role) {
  const items = [{ key: '/', label: '控制台' }];
  if (role === 'AUDITOR') {
    items.push({ key: '/audit', label: '审计日志' });
  }
  return items;
}

function pageTitle(pathname: string): string {
  if (pathname.startsWith('/audit')) {
    return '审计日志';
  }
  return '控制台';
}

export function AppShell() {
  const { user, signOut } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const { message } = AntApp.useApp();
  const [collapsed, setCollapsed] = useState(false);
  const [accountOpen, setAccountOpen] = useState(false);
  const [form] = Form.useForm<{ oldPassword: string; newPassword: string; confirm: string }>();

  if (!user) {
    return null;
  }

  const selectedKey = location.pathname.startsWith('/audit') ? '/audit' : '/';

  async function logout() {
    await signOut();
    navigate('/login', { replace: true });
  }

  async function changePassword(values: { oldPassword: string; newPassword: string }) {
    try {
      await api.changePassword({ oldPassword: values.oldPassword, newPassword: values.newPassword });
      message.success('口令已修改，请使用新口令重新登录');
      setAccountOpen(false);
      form.resetFields();
      await signOut();
      navigate('/login', { replace: true });
    } catch (error) {
      message.error(errorText(error));
    }
  }

  return (
    <Layout className="kf-shell">
      <Sider
        width={248}
        breakpoint="lg"
        collapsedWidth={0}
        collapsed={collapsed}
        onBreakpoint={(broken) => setCollapsed(broken)}
        trigger={null}
        className="kf-sider"
      >
        <div className="kf-brand">
          <div className="kf-brand-mark">KF</div>
          <div>
            <div className="kf-brand-name">KeyForge</div>
            <div className="kf-brand-sub">T4 · KMS</div>
          </div>
        </div>
        <div className="kf-nav-label">工作台</div>
        <Menu
          theme="dark"
          mode="inline"
          selectedKeys={[selectedKey]}
          items={navItems(user.role)}
          onClick={({ key }) => {
            navigate(key);
            if (window.innerWidth < 992) setCollapsed(true);
          }}
          className="kf-menu"
        />
        <div className="kf-sider-foot">
          <Tag color="blue">SA-TOKEN · 内存会话</Tag>
          <Typography.Text className="kf-foot-note">v1.0 · 密钥材料永不出现在浏览器</Typography.Text>
        </div>
      </Sider>

      <Layout>
        <Header className="kf-header">
          <Space size={12}>
            <Button className="kf-menu-toggle" onClick={() => setCollapsed((value) => !value)}>
              菜单
            </Button>
            <div>
              <div className="kf-header-eyebrow">KEYFORGE CONSOLE</div>
              <div className="kf-header-title">{pageTitle(location.pathname)}</div>
            </div>
          </Space>
          <Space size={12}>
            <Tag color="blue">{ROLE_LABELS[user.role]}</Tag>
            <Typography.Text strong>{user.username}</Typography.Text>
            <Button onClick={() => setAccountOpen(true)}>修改口令</Button>
            <Button onClick={logout}>退出</Button>
          </Space>
        </Header>

        <Content className="kf-content">
          <div className="kf-page">
            <Alert type="info" showIcon className="kf-role-note" message={ROLE_NOTES[user.role]} />
            <Outlet />
          </div>
        </Content>
      </Layout>

      <Modal
        title="修改口令"
        open={accountOpen}
        onCancel={() => setAccountOpen(false)}
        onOk={() => form.submit()}
        destroyOnHidden
      >
        <Form form={form} layout="vertical" onFinish={changePassword}>
          <Form.Item
            label="当前口令"
            name="oldPassword"
            rules={[{ required: true, message: '请输入当前口令' }]}
          >
            <Input.Password autoComplete="current-password" />
          </Form.Item>
          <Form.Item
            label="新口令"
            name="newPassword"
            rules={[
              { required: true, message: '请输入新口令' },
              { min: 10, message: '至少 10 个字符' },
            ]}
          >
            <Input.Password autoComplete="new-password" />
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
        </Form>
      </Modal>
    </Layout>
  );
}
