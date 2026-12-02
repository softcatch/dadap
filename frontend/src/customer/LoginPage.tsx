// /login — 모든 역할 공용.
import { useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { api, ApiError } from '../api'
import { Logo } from './CustomerShell'
import './customer.css'

export default function LoginPage() {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const qc = useQueryClient()
  const navigate = useNavigate()
  const login = useMutation({
    mutationFn: () => api.login(username, password),
    onSuccess: me => {
      qc.clear()
      qc.setQueryData(['me'], me)
      navigate(me.role === 'CUSTOMER' ? '/inquiries' : '/admin', { replace: true })
    },
  })
  const submit = (e: FormEvent) => { e.preventDefault(); login.mutate() }

  return (
    <div className="cust">
      <header className="cust-top"><Logo /></header>
      <h1 style={{ marginBottom: 24 }}>로그인</h1>
      <form className="card" onSubmit={submit}>
        <div className="field">
          <label htmlFor="username">아이디</label>
          <input id="username" autoComplete="username" required value={username} onChange={e => setUsername(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="password">비밀번호</label>
          <input id="password" type="password" autoComplete="current-password" required value={password} onChange={e => setPassword(e.target.value)} />
        </div>
        {login.isError && <p className="error" role="alert">
          {login.error instanceof ApiError && login.error.status === 401 ? '아이디 또는 비밀번호가 맞지 않아요.' : login.error.message}
        </p>}
        <button className="btn block" disabled={login.isPending}>{login.isPending ? '로그인 중…' : '로그인'}</button>
      </form>
      <p className="hint" style={{ marginTop: 16, textAlign: 'center' }}>시연 계정: customer1 · customer2 / agent1 / admin1 · 비밀번호 pass1234</p>
    </div>
  )
}
