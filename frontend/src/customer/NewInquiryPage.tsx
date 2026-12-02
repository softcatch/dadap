// /inquiries/new?productId= — 상품 화면에서 시작하는 문의. 스토어·모델은 서버가 채운다.
import { useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { api } from '../api'
import CustomerShell from './CustomerShell'
import ProductName from './ProductName'

const MAX = 2000

function NewInquiryForm({ productId }: { productId: number }) {
  const [content, setContent] = useState('')
  const qc = useQueryClient()
  const navigate = useNavigate()
  const products = useQuery({ queryKey: ['products'], queryFn: api.products })
  const product = products.data?.find(p => p.id === productId)
  const create = useMutation({
    mutationFn: () => api.createInquiry({ productId, content: content.trim() }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['myInquiries'] }); navigate('/inquiries') },
  })
  const submit = (e: FormEvent) => { e.preventDefault(); if (content.trim()) create.mutate() }
  if (products.isError) return <p className="error" role="alert">{products.error.message}</p>
  if (products.isPending) return <p className="muted">불러오는 중…</p>
  if (!product) return <Navigate to="/products" replace />

  return (
    <>
      <h1>무엇을 도와드릴까요?</h1>
      <p className="muted" style={{ margin: '8px 0 24px' }}>상담원이 확인 후 답변해요</p>
      <form className="card" onSubmit={submit}>
        <p data-testid="product" style={{ marginBottom: 16 }}><span className="muted">{product.storeName}</span> <ProductName product={product} /> <span className="muted">{product.kind}</span></p>
        <div className="field">
          <label htmlFor="content">문의 내용</label>
          <textarea id="content" required maxLength={MAX} aria-describedby="content-hint" value={content} onChange={e => setContent(e.target.value)} />
          <div id="content-hint" className="row between hint">
            <span>전화번호·이메일·주민번호·카드번호는 자동으로 가려져서 저장돼요.</span>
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
  const [sp] = useSearchParams()
  const id = Number(sp.get('productId'))
  return <CustomerShell>{id > 0 ? <NewInquiryForm key={id} productId={id} /> : <Navigate to="/products" replace />}</CustomerShell>
}
