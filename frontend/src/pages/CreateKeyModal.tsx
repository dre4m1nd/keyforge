import { useQuery } from '@tanstack/react-query';
import {
  Alert,
  App as AntApp,
  Button,
  Checkbox,
  Divider,
  Form,
  Input,
  InputNumber,
  Modal,
  Select,
  Space,
} from 'antd';
import { useEffect, useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { CreateAclEntry, CreateKeyBody } from '../api/types';

interface AclFormValue {
  principalId: string;
  permissions: string[];
}

interface KeyFormValues {
  name: string;
  type: 'SYMMETRIC' | 'ASYMMETRIC';
  purposes: string[];
  quota?: {
    totalOps?: number | null;
    windowOps?: number | null;
    windowSeconds?: number | null;
  };
  acl?: AclFormValue[];
}

export function CreateKeyModal({
  open,
  onClose,
  onCreated,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: () => void;
}) {
  const [form] = Form.useForm<KeyFormValues>();
  const { message } = AntApp.useApp();
  const [submitting, setSubmitting] = useState(false);
  const type = Form.useWatch('type', form) ?? 'SYMMETRIC';
  const purposes = type === 'SYMMETRIC' ? ['ENCRYPT', 'DECRYPT'] : ['SIGN', 'VERIFY'];
  const users = useQuery({
    queryKey: ['users', 'acl-options'],
    queryFn: () => api.users({ size: 200 }),
    enabled: open,
  });
  const principalOptions = (users.data?.items ?? [])
    .filter((user) => user.role === 'USER')
    .map((user) => ({ value: user.id, label: `${user.username} · ${user.state}` }));

  useEffect(() => {
    if (!open) {
      form.resetFields();
    }
  }, [open, form]);

  useEffect(() => {
    if (type === 'SYMMETRIC') {
      form.setFieldsValue({ purposes: ['ENCRYPT', 'DECRYPT'], acl: [] });
    } else {
      form.setFieldsValue({ purposes: ['SIGN', 'VERIFY'], acl: [] });
    }
  }, [type, form]);

  async function submit(values: KeyFormValues) {
    setSubmitting(true);
    try {
      const quota = values.quota;
      const hasQuota = Boolean(quota?.totalOps || quota?.windowOps || quota?.windowSeconds);
      const acl: CreateAclEntry[] = (values.acl ?? [])
        .filter((entry) => entry?.principalId && entry.permissions?.length)
        .map((entry) => ({
          principalType: 'USER',
          principalId: entry.principalId,
          permissions: entry.permissions,
        }));
      const body: CreateKeyBody = {
        name: values.name,
        type: values.type,
        algorithm: values.type === 'SYMMETRIC' ? 'SM4-GCM' : 'SM2',
        purposes: values.purposes,
        acl,
        ...(hasQuota
          ? {
              quota: {
                totalOps: quota?.totalOps ?? null,
                windowOps: quota?.windowOps ?? null,
                windowSeconds: quota?.windowSeconds ?? null,
              },
            }
          : {}),
      };
      await api.createKey(body);
      message.success('密钥已创建');
      form.resetFields();
      onCreated();
      onClose();
    } catch (error) {
      message.error(errorText(error));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      title="创建密钥"
      open={open}
      width={680}
      onCancel={onClose}
      onOk={() => form.submit()}
      confirmLoading={submitting}
      destroyOnHidden
      okText="创建"
    >
      <Alert
        type="info"
        showIcon
        message="服务端生成 DEK/SM2 私钥并由 KEK 包裹；接口只返回元数据，不返回材料。"
        className="kf-form-error"
      />
      <Form
        form={form}
        layout="vertical"
        requiredMark={false}
        initialValues={{
          type: 'SYMMETRIC',
          purposes: ['ENCRYPT', 'DECRYPT'],
          acl: [],
        }}
        onFinish={submit}
      >
        <Form.Item
          label="密钥名称"
          name="name"
          rules={[
            { required: true, message: '请输入名称' },
            { max: 64, message: '最多 64 个字符' },
          ]}
        >
          <Input placeholder="例如 archive-dek" />
        </Form.Item>
        <Space size={12} style={{ display: 'flex' }}>
          <Form.Item label="类型" name="type" rules={[{ required: true }]} style={{ flex: 1 }}>
            <Select
              options={[
                { value: 'SYMMETRIC', label: 'SYMMETRIC · SM4-GCM' },
                { value: 'ASYMMETRIC', label: 'ASYMMETRIC · SM2' },
              ]}
            />
          </Form.Item>
          <Form.Item label="算法" style={{ flex: 1 }}>
            <Input value={type === 'SYMMETRIC' ? 'SM4-GCM' : 'SM2'} disabled />
          </Form.Item>
        </Space>
        <Form.Item label="用途" name="purposes" rules={[{ required: true, message: '至少选择一个用途' }]}>
          <Checkbox.Group options={purposes.map((purpose) => ({ value: purpose, label: purpose }))} />
        </Form.Item>

        <Divider titlePlacement="start" plain>
          配额（可省略）
        </Divider>
        <Space size={12} style={{ display: 'flex' }}>
          <Form.Item label="总量上限" name={['quota', 'totalOps']} style={{ flex: 1 }}>
            <InputNumber min={0} style={{ width: '100%' }} placeholder="不限制" />
          </Form.Item>
          <Form.Item label="窗口上限" name={['quota', 'windowOps']} style={{ flex: 1 }}>
            <InputNumber min={0} style={{ width: '100%' }} placeholder="不限制" />
          </Form.Item>
          <Form.Item label="窗口秒数" name={['quota', 'windowSeconds']} style={{ flex: 1 }}>
            <InputNumber min={1} style={{ width: '100%' }} placeholder="3600" />
          </Form.Item>
        </Space>

        <Divider titlePlacement="start" plain>
          ACL（仅 USER 主体）
        </Divider>
        <Form.List name="acl">
          {(fields, { add, remove }) => (
            <Space direction="vertical" size={10} style={{ width: '100%' }}>
              {fields.map((field) => (
                <Space key={field.key} align="start" style={{ width: '100%' }}>
                  <Form.Item
                    name={[field.name, 'principalId']}
                    rules={[{ required: true, message: '选择主体' }]}
                    style={{ minWidth: 260 }}
                  >
                    <Select
                      showSearch
                      optionFilterProp="label"
                      placeholder="选择 USER"
                      options={principalOptions}
                      loading={users.isLoading}
                    />
                  </Form.Item>
                  <Form.Item
                    name={[field.name, 'permissions']}
                    rules={[{ required: true, message: '选择权限' }]}
                  >
                    <Checkbox.Group
                      options={purposes.map((purpose) => ({ value: purpose, label: purpose }))}
                    />
                  </Form.Item>
                  <Button danger size="small" onClick={() => remove(field.name)}>
                    移除
                  </Button>
                </Space>
              ))}
              <Button size="small" onClick={() => add()}>
                添加 ACL 条目
              </Button>
            </Space>
          )}
        </Form.List>
      </Form>
    </Modal>
  );
}
