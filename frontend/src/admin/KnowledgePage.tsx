import { useState } from 'react'
import { Alert, App, Button, Form, Input, Modal, Popconfirm, Select, Table, Upload, type UploadFile } from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate, useOutletContext } from 'react-router-dom'
import { api, CATEGORY_LABEL, type Category, type KnowledgeDoc, type Me } from '../api'
import { CATEGORY_OPTIONS, fmtDate } from './util'

const MAX_BYTES = 1024 * 1024
type Values = { file: UploadFile[]; title: string; category?: Category; sourceUrl?: string }

export default function KnowledgePage() {
  const me = useOutletContext<Me>()
  if (me.role !== 'ADMIN') return <Navigate to="/admin/inbox" replace />
  return <Knowledge />
}

function Knowledge() {
  const qc = useQueryClient()
  const { message } = App.useApp()
  const [open, setOpen] = useState(false)
  const [form] = Form.useForm<Values>()
  const docs = useQuery({ queryKey: ['knowledge'], queryFn: api.knowledge })
  const onError = (e: Error) => message.error(e.message)

  const upload = useMutation({
    mutationFn: (v: Values) => {
      const fd = new FormData()
      fd.append('file', v.file[0].originFileObj as File)
      fd.append('title', v.title.trim())
      if (v.category) fd.append('category', v.category)
      if (v.sourceUrl) fd.append('sourceUrl', v.sourceUrl.trim())
      return api.uploadKnowledge(fd)
    },
    onSuccess: d => {
      qc.invalidateQueries({ queryKey: ['knowledge'] })
      message.success(`'${d.title}' 문서를 올렸습니다 (조각 ${d.chunkCount}개)`)
      setOpen(false)
      form.resetFields()
    },
    onError,
  })
  const remove = useMutation({
    mutationFn: api.deleteKnowledge,
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['knowledge'] }); message.success('문서를 삭제했습니다') },
    onError,
  })

  // 서버도 검사하지만(.md/.txt, 1MB) 올리기 전에 먼저 막는다. false = 자동 업로드하지 않고 목록에만 담기.
  const beforeUpload = (f: File) => {
    if (!/\.(md|txt)$/i.test(f.name)) { message.error('.md 또는 .txt 파일만 올릴 수 있습니다'); return Upload.LIST_IGNORE }
    if (f.size > MAX_BYTES) { message.error('파일은 1MB 이하만 올릴 수 있습니다'); return Upload.LIST_IGNORE }
    return false
  }

  const columns = [
    { title: '문서', dataIndex: 'title', render: (v: string) => <b>{v}</b> },
    { title: '유형', dataIndex: 'category', width: 110, render: (v: Category | null) => (v ? CATEGORY_LABEL[v] : <span className="adm-muted">—</span>) },
    { title: '조각 수', dataIndex: 'chunkCount', width: 90 },
    { title: '출처', dataIndex: 'sourceUrl', ellipsis: true, render: (v: string | null) => (v?.startsWith('http') ? <a href={v} target="_blank" rel="noreferrer">{v}</a> : <span className="adm-muted">{v ?? '—'}</span>) },
    { title: '등록일', dataIndex: 'createdAt', width: 120, render: (v: string) => <span className="adm-muted">{fmtDate(v)}</span> },
    {
      title: '', key: 'del', width: 80, render: (_: unknown, d: KnowledgeDoc) => (
        <Popconfirm title="문서를 삭제할까요?" description="이 문서의 조각도 모두 지워집니다." onConfirm={() => remove.mutate(d.id)}>
          <Button size="small" danger type="text">삭제</Button>
        </Popconfirm>
      ),
    },
  ]

  return (
    <>
      <div className="adm-head"><h1>근거 문서</h1><Button type="primary" onClick={() => setOpen(true)}>+ 문서 올리기</Button></div>
      <p className="adm-muted" style={{ marginBottom: 16 }}>AI가 답변 초안을 쓸 때 근거로 쓰는 정책 문서예요. 문서를 올리면 조각으로 나눠 색인해요.</p>
      {docs.error && <Alert type="error" title={docs.error.message} style={{ marginBottom: 12 }} />}
      <Table<KnowledgeDoc> rowKey="id" columns={columns} dataSource={docs.data} loading={docs.isPending} pagination={false} scroll={{ x: 680 }} />

      <Modal title="문서 올리기" open={open} onOk={form.submit} onCancel={() => setOpen(false)} okText="올리기" confirmLoading={upload.isPending} destroyOnHidden>
        <Form form={form} layout="vertical" onFinish={v => upload.mutate(v)} preserve={false}>
          <Form.Item name="file" label="파일 (.md·.txt, 1MB 이하)" valuePropName="fileList" getValueFromEvent={e => e.fileList}
            rules={[{ required: true, message: '파일을 선택하세요' }]}>
            <Upload beforeUpload={beforeUpload} maxCount={1} accept=".md,.txt"><Button>파일 선택</Button></Upload>
          </Form.Item>
          <Form.Item name="title" label="제목" rules={[{ required: true, whitespace: true, message: '제목을 입력하세요' }]}>
            <Input maxLength={100} />
          </Form.Item>
          <Form.Item name="category" label="유형 (선택)"><Select options={CATEGORY_OPTIONS} allowClear /></Form.Item>
          <Form.Item name="sourceUrl" label="출처 URL (선택)" rules={[{ type: 'url', message: 'URL 형식이 아닙니다' }]}>
            <Input placeholder="https://" />
          </Form.Item>
        </Form>
      </Modal>
    </>
  )
}
