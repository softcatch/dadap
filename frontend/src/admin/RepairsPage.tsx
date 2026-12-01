// /admin/repairs — 수리 담당자: 교체 완료와 부품 재고를 한 화면에서.
import { useState } from 'react'
import { Alert, App, Button, InputNumber, Popconfirm, Space, Table, Tag } from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, REPAIR_LABEL, type Part, type Repair, type RepairStatus } from '../api'
import { fmt } from './util'

// http로 열면 crypto.randomUUID가 없어 직접 만든다.
const newId = () => `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`
const COLOR: Record<RepairStatus, string> = { RECEIVED: 'blue', WAITING_PART: 'orange', COMPLETED: 'green' }

/** 요청 번호는 성공할 때까지 유지한다 — 응답을 못 받아 다시 눌러도 두 번 더해지지 않는다. */
function Receipt({ part, onDone }: { part: Part; onDone: () => void }) {
  const { message } = App.useApp()
  const [qty, setQty] = useState<number | null>(null)
  const [requestId, setRequestId] = useState(newId)
  const change = (v: number | null) => { setQty(v); setRequestId(newId()) }
  const receipt = useMutation({
    mutationFn: (n: number) => api.receipt(part.id, n, requestId),
    onSuccess: () => { message.success('입고했습니다'); change(null); onDone() },
    onError: (e: Error) => { message.error(e.message) },
  })
  return (
    <Space.Compact>
      <InputNumber aria-label={`${part.name} 입고 수량`} min={1} max={10000} precision={0} value={qty} onChange={change} style={{ width: 90 }} />
      <Button disabled={!qty} loading={receipt.isPending} onClick={() => qty && receipt.mutate(qty)}>입고</Button>
    </Space.Compact>
  )
}

export default function RepairsPage() {
  const qc = useQueryClient()
  const { message } = App.useApp()
  const repairs = useQuery({ queryKey: ['repairs'], queryFn: api.repairs, refetchInterval: 30000 })
  const parts = useQuery({ queryKey: ['parts'], queryFn: api.parts, refetchInterval: 30000 })
  // 보류(409)도 상태가 바뀐 것이라 성공·실패 모두 다시 읽는다.
  const refresh = () => { qc.invalidateQueries({ queryKey: ['repairs'] }); qc.invalidateQueries({ queryKey: ['parts'] }) }
  const complete = useMutation({
    mutationFn: api.completeRepair, onSettled: refresh,
    // 중괄호 필수: message.*()를 반환하면 알림이 닫힐 때까지 onSettled가 밀린다
    onSuccess: () => { message.success('교체를 완료했습니다') }, onError: (e: Error) => { message.error(e.message) },
  })
  const error = repairs.error ?? parts.error

  return (
    <>
      <div className="adm-head"><h1>수리 · 재고</h1></div>
      {error && <Alert type="error" title={error.message} style={{ marginBottom: 12 }} />}
      <Table<Repair> rowKey="id" dataSource={repairs.data} loading={repairs.isPending} pagination={false} scroll={{ x: 760 }} columns={[
        { title: '접수', dataIndex: 'createdAt', width: 120, render: (v: string) => <span className="adm-muted">{fmt(v)}</span> },
        { title: '상태', dataIndex: 'status', width: 110, render: (s: RepairStatus) => <Tag color={COLOR[s]}>{REPAIR_LABEL[s]}</Tag> },
        { title: '문의', dataIndex: 'inquiryId', width: 80, render: (v: number) => `#${v}` },
        { title: '스토어 · 모델', key: 'm', render: (_: unknown, r: Repair) => `${r.storeName} · ${r.model ?? '—'}` },
        { title: '부품', dataIndex: 'partName' },
        { title: '', key: 'act', width: 130, render: (_: unknown, r: Repair) => r.status === 'COMPLETED'
          ? <span className="adm-muted">{r.completedBy} · {r.completedAt && fmt(r.completedAt)}</span>
          : <Popconfirm title="부품을 교체했나요?" description="재고 1개가 차감됩니다." onConfirm={() => complete.mutate(r.id)}>
              <Button size="small" type="primary" loading={complete.isPending && complete.variables === r.id}>교체 완료</Button>
            </Popconfirm> },
      ]} />
      <h2 style={{ margin: '28px 0 12px', fontSize: 18 }}>부품 재고</h2>
      <Table<Part> rowKey="id" dataSource={parts.data} loading={parts.isPending} pagination={false} columns={[
        { title: '스토어', dataIndex: 'storeName', width: 140 },
        { title: '부품', dataIndex: 'name' },
        { title: '재고', dataIndex: 'qty', width: 90, render: (v: number) => v === 0 ? <Tag color="red">없음</Tag> : v },
        { title: '입고', key: 'in', width: 200, render: (_: unknown, p: Part) => <Receipt part={p} onDone={refresh} /> },
      ]} />
    </>
  )
}
