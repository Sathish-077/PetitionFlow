import { useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import './style.css'
import { ask } from './dialog.js'
import { PetitionTools, Reports, AuditLog } from './more.jsx'
import { t, LangButton, Notifications, Officers } from './extras.jsx'
import { Documents, StatusChart } from './documents.jsx'

let serverReady = false

async function api(path, body, method = body ? 'POST' : 'GET') {
  if (!serverReady) throw new Error('The server is still waking up (free hosting). Try again when the notice on the page disappears.')
  const token = sessionStorage.getItem('token')
  const res = await fetch('/api' + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: 'Bearer ' + token }) },
    body: body && JSON.stringify(body)
  })
  if ([502, 503, 504].includes(res.status)) throw new Error('The server is still starting. Wait a minute and try again.')
  if (!res.ok) throw new Error(`Request failed (${res.status}). Check your input and try again.`)
  return res.json()
}

function Form({ title, fields, action, onSubmit }) {
  const send = e => {
    e.preventDefault()
    const form = e.target
    onSubmit(Object.fromEntries(new FormData(form))).then(() => form.reset()).catch(x => alert(x.message))
  }
  return <form onSubmit={send}><h2>{t(title)}</h2>
    {fields.map(f => <input key={f} name={f} placeholder={t(f)} required
      type={f === 'password' ? 'password' : 'text'} />)}
    <button>{t(action)}</button></form>
}

const next = {
  ADMIN: { RECEIVED: ['UNDER_REVIEW'], UNDER_REVIEW: ['REJECTED'], ACTION_TAKEN: ['RESOLVED'], RESOLVED: ['CLOSED'], REJECTED: ['CLOSED'] },
  OFFICER: { ASSIGNED: ['UNDER_ENQUIRY'], UNDER_ENQUIRY: ['ACTION_TAKEN'] },
  CITIZEN: {}
}

const done = ['RESOLVED', 'REJECTED', 'CLOSED']
const late = p => !done.includes(p.status) && new Date(p.deadline) < new Date()

function Dashboard({ role }) {
  const [items, setItems] = useState([])
  const [officers, setOfficers] = useState([])
  const [page, setPage] = useState('Dashboard')
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const load = () => api('/petitions').then(setItems).catch(x => alert(x.message))
  const loadOfficers = () => api('/officers').then(setOfficers)
  useEffect(() => { load(); if (role === 'ADMIN') loadOfficers() }, [])
  const run = p => p.then(load).catch(x => alert(x.message))
  const pages = ['Dashboard', 'Petitions', role === 'CITIZEN' && 'New petition', role === 'ADMIN' && 'Officers', role === 'ADMIN' && 'Reports', role === 'ADMIN' && 'Audit log', 'Notifications'].filter(Boolean)
  const shown = items.filter(p => (!status || p.status === status) &&
    `${p.trackingId} ${p.subject} ${p.category}`.toLowerCase().includes(query.toLowerCase()))
  const stats = { Total: items.length, Pending: items.filter(p => !done.includes(p.status)).length,
    RESOLVED: items.filter(p => p.status === 'RESOLVED').length, Overdue: items.filter(late).length }
  return <div className="shell">
    <nav>{pages.map(x => <button key={x} className={x === page ? 'on' : ''} onClick={() => setPage(x)}>{t(x)}</button>)}</nav>
    <main>
      {page === 'Dashboard' && <>
        <div className="cards">{Object.entries(stats).map(([k, v]) => <article key={k}>{t(k)}<strong>{v}</strong></article>)}</div>
        {items.length > 0 && <StatusChart items={items} />}
      </>}
      {page === 'New petition' && <Form title="New petition" action="Submit petition"
        fields={['category', 'district', 'subject', 'description']}
        onSubmit={d => api('/petitions', d).then(load).then(() => setPage('Petitions'))} />}
      {page === 'Officers' && <>
        <Officers officers={officers} items={items} />
        <Form title="Add officer" action="Add officer" fields={['name', 'email', 'password']}
          onSubmit={d => api('/officers', d).then(loadOfficers)} />
      </>}
      {page === 'Reports' && <Reports api={api} items={items} />}
      {page === 'Audit log' && <AuditLog api={api} />}
      {page === 'Notifications' && <Notifications api={api} />}
      {page === 'Petitions' && <>
        <input placeholder={t('Search')} value={query} onChange={e => setQuery(e.target.value)} />{' '}
        <select value={status} onChange={e => setStatus(e.target.value)}>
          <option value="">{t('All statuses')}</option>
          {[...new Set(items.map(p => p.status))].map(x => <option key={x} value={x}>{t(x)}</option>)}
        </select>
        {!shown.length && <p>{t('No petitions found')}</p>}
        {shown.map(p => <article key={p.id}>
          <strong>{p.subject}</strong> <span className="badge">{t(p.status)}</span>
          <p>{p.trackingId}, {p.category}, due {p.deadline} {late(p) && <b className="late">{t('Overdue')}</b>}</p>
          <p>{p.description}</p>
          <Documents petition={p} role={role} />
          <PetitionTools api={api} petition={p} role={role} reload={load} />
          {role === 'ADMIN' && !done.includes(p.status) &&
            <select value={p.officerId || ''} onChange={e => run(api(`/petitions/${p.id}/assign`, { officerId: e.target.value }))}>
              <option value="" disabled>Assign officer</option>
              {officers.map(o => <option key={o.id} value={o.id}>{o.name}</option>)}
            </select>}
          {(next[role][p.status] || []).map(x => <button key={x} onClick={async () => {
            const remarks = await ask('Remarks')
            if (remarks) run(api(`/petitions/${p.id}/status`, { status: x, remarks }, 'PATCH'))
          }}>{t(x)}</button>)}
        </article>)}
      </>}
    </main>
  </div>
}

function Root() {
  const [role, setRole] = useState(sessionStorage.getItem('role'))
  const [found, setFound] = useState(null)
  const [ready, setReady] = useState(false)
  const [seconds, setSeconds] = useState(0)
  useEffect(() => {
    if (ready) return
    const tick = setInterval(() => setSeconds(s => s + 1), 1000)
    return () => clearInterval(tick)
  }, [ready])
  useEffect(() => {
    // Free hosting sleeps when idle: wake the server and wait until it answers
    let timer
    const wake = () => fetch('/api/public/track?trackingId=x&phone=1')
      .then(r => { if (r.status >= 500) throw new Error(); serverReady = true; setReady(true) })
      .catch(() => { timer = setTimeout(wake, 5000) })
    wake()
    return () => clearTimeout(timer)
  }, [])
  const enter = d => { sessionStorage.setItem('token', d.token); sessionStorage.setItem('role', d.role); setRole(d.role) }
  return <>
    <header><b>PetitionFlow</b><span><LangButton /> {role && <button onClick={() => { sessionStorage.clear(); setRole(null) }}>{t('Log out')}</button>}</span></header>
    {role && ready ? <Dashboard role={role} /> : role ? <main><article role="status">⏳ Server is starting... {seconds} s</article></main> : <main>
      {!ready && <article role="status" style={{ gridColumn: '1 / -1', borderLeft: '6px solid #f29b38' }}>
        <strong>⏳ Server is starting... {seconds} s</strong>
        <p>This can take 2 to 3 minutes on free hosting. Please log in after this message disappears.</p>
      </article>}
      <div className="hero"><h1>{t('Submit and track your petition')}</h1><p>{t('Register, upload documents and follow every step with your tracking ID.')}</p></div>
      <Form title="Log in" action="Log in" fields={['email', 'password']} onSubmit={d => api('/auth/login', d).then(enter)} />
      <Form title="Register as a citizen" action="Create account" fields={['name', 'email', 'phone', 'password']} onSubmit={d => api('/auth/register', d).then(enter)} />
      <Form title="Track a petition" action="Track" fields={['trackingId', 'phone']} onSubmit={d => api('/public/track?' + new URLSearchParams(d)).then(setFound)} />
      {found && <article>{found.trackingId}: <span className="badge">{t(found.status)}</span> due {found.deadline}</article>}
    </main>}
  </>
}
createRoot(document.getElementById('root')).render(<Root />)
