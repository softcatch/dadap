import { useState } from 'react'
import { App, Button, Card, Select, Space, Tag } from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, REPAIR_LABEL, type InquiryDetail } from '../api'

/** 확정한 문의를 수리로 접수한다. 부품은 그 문의의 스토어 것만. */
export default function RepairCard({ d }: { d: InquiryDetail }) {
  const qc = useQueryClient()
  const { message } = App.useApp()
  const [partId, setPartId] = useState<number>()
  const parts = useQuery({ queryKey: ['parts'], queryFn: api.parts, enabled: !d.repair })
  const receive = useMutation({
    mutationFn: (p: number) => api.receiveRepair(d.id, p),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['inquiry', d.id] }); message.success('수리로 접수했습니다') },
    onError: (e: Error) => message.error(e.message),
  })
  if (d.repair) return <Card title="수리"><Tag color="blue">{REPAIR_LABEL[d.repair.status]}</Tag> {d.repair.partName}</Card>
  const options = (parts.data ?? []).filter(p => p.storeId === d.storeId).map(p => ({ value: p.id, label: `${p.name} · 재고 ${p.qty}` }))
  return (
    <Card title="수리 접수">
      <Space wrap>
        <Select aria-label="교체할 부품" value={partId} onChange={setPartId} options={options} placeholder="교체할 부품"
          notFoundContent="등록된 부품이 없습니다" style={{ width: 260 }} loading={parts.isFetching} />
        <Button type="primary" disabled={!partId} loading={receive.isPending} onClick={() => partId && receive.mutate(partId)}>수리 접수</Button>
      </Space>
    </Card>
  )
}
