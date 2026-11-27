// ① /inquiries/new — 문의 작성. AI 처리가 요청 안에서 동기로 몇 초 걸린다(overview §3).
import { useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { api, CATEGORY_LABEL, type Category } from '../api'
import CustomerShell from './CustomerShell'

const MAX = 2000

function NewInquiryForm() {
  const [category, setCategory] = useState<Category>()
  const [orderNo, setOrderNo] = useState('')
  const [content, setContent] = useState('')
  const qc = useQueryClient()
  const navigate = useNavigate()
  const create = useMutation({
    mutationFn: () => api.createInquiry({ category, orderNo: orderNo.trim() || undefined, content: content.trim() }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['myInquiries'] }); navigate('/inquiries') },
  })
  const submit = (e: FormEvent) => { e.preventDefault(); if (content.trim()) create.mutate() }

  return (
    <>
      <h1>무엇을 도와드릴까요?</h1>
      <p className="muted" style={{ margin: '8px 0 24px' }}>상담원이 확인 후 답변해요</p>
      <form className="card" onSubmit={submit}>
        <fieldset className="field">
          <legend>문의 유형 <span className="hint">(모르면 비워두세요. 자동으로 분류해요)</span></legend>
          <div className="chips">
            {(Object.keys(CATEGORY_LABEL) as Category[]).map(c => (
              <button key={c} type="button" className="chip" aria-pressed={category === c}
                onClick={() => setCategory(category === c ? undefined : c)}>{CATEGORY_LABEL[c]}</button>
            ))}
          </div>
        </fieldset>
        <div className="field">
          <label htmlFor="orderNo">주문번호 <span className="hint">(선택)</span></label>
          <input id="orderNo" maxLength={30} placeholder="예: 20261126-000123" value={orderNo} onChange={e => setOrderNo(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="content">문의 내용</label>
          <textarea id="content" required maxLength={MAX} aria-describedby="content-hint" value={content} onChange={e => setContent(e.target.value)} />
          <div id="content-hint" className="row between hint">
            <span>전화번호·이메일·카드번호 같은 개인정보는 자동으로 가려져서 저장돼요.</span>
            <span>{content.length}/{MAX}</span>
          </div>
        </div>
        {create.isError && <p className="error" role="alert">{create.error.message}</p>}
        <button className="btn block" disabled={create.isPending || !content.trim()}>
          {create.isPending ? 'AI가 문의를 확인하고 있어요…' : '문의 남기기'}
        </button>
      </form>
    </>
  )
}

export default function NewInquiryPage() {
  return <CustomerShell><NewInquiryForm /></CustomerShell>
}
