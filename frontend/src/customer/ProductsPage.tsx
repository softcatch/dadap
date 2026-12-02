// /products — 구매 전 문의. 스토어의 상품을 고르면 그 상품의 문의 화면으로 간다.
import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { api } from '../api'
import CustomerShell from './CustomerShell'
import ProductName from './ProductName'

function ProductList() {
  const [store, setStore] = useState('')
  const q = useQuery({ queryKey: ['products'], queryFn: api.products })
  if (q.isPending) return <p className="muted">불러오는 중…</p>
  if (q.isError) return <p className="error" role="alert">{q.error.message}</p>
  const stores = [...new Set(q.data.map(p => p.storeName))]
  const current = store || stores[0]
  return (
    <>
      <h1 style={{ marginBottom: 16 }}>사기 전에 궁금한 상품이 있나요?</h1>
      <div className="card">
        <div className="field">
          <label htmlFor="store">스토어</label>
          <select id="store" value={current} onChange={e => setStore(e.target.value)}>
            {stores.map(s => <option key={s}>{s}</option>)}
          </select>
        </div>
        {q.data.filter(p => p.storeName === current).map(p => (
          <article key={p.id} className="list-item row between">
            <div><ProductName product={p} /> <span className="muted">{p.kind}</span></div>
            <Link className="btn ghost sm" to={`/inquiries/new?productId=${p.id}`} aria-label={`${p.model} 문의하기`}>문의하기</Link>
          </article>
        ))}
      </div>
    </>
  )
}

export default function ProductsPage() {
  return <CustomerShell><ProductList /></CustomerShell>
}
