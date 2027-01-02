import { useState } from 'react'
import { ask, sure } from './dialog.js'

async function call(path, options = {}) {
  const res = await fetch('/api' + path, { ...options, headers: { ...(typeof options.body === 'string' && { 'Content-Type': 'application/json' }), Authorization: 'Bearer ' + sessionStorage.getItem('token') } })
  if (!res.ok) throw new Error(`Request failed (${res.status}). Use a PDF or image under 5 MB.`)
  return res
}
const fail = e => alert(e.message)

export function Documents({ petition, role }) {
  const [docs, setDocs] = useState(null)
  const [matches, setMatches] = useState(null)
  const base = `/petitions/${petition.id}`
  const load = () => call(base + '/documents').then(r => r.json()).then(setDocs).catch(fail)
  const upload = e => {
    const input = e.target
    const body = new FormData()
    body.append('file', input.files[0])
    call(base + '/documents', { method: 'POST', body }).then(load).catch(fail).finally(() => { input.value = '' })
  }
  const download = d => call('/documents/' + d.id).then(r => r.blob()).then(b => {
    const a = document.createElement('a')
    a.href = URL.createObjectURL(b); a.download = d.filename; a.click()
    URL.revokeObjectURL(a.href)
  }).catch(fail)
  const correct = async d => {
    const applicantName = await ask('Applicant name', d.applicantName || '')
    if (applicantName === null) return
    const subject = await ask('Subject', d.subject || '')
    if (subject === null) return
    call('/documents/' + d.id, { method: 'PATCH', body: JSON.stringify({ applicantName, subject }) }).then(load).catch(fail)
  }
  const remove = async d => {
    if (await sure('Delete ' + d.filename + '?')) call('/documents/' + d.id, { method: 'DELETE' }).then(load).catch(fail)
  }
  const canDelete = role === 'ADMIN' || (role === 'CITIZEN' && petition.status === 'RECEIVED')
  return <div>
    <button onClick={load}>Show documents</button>
    <input type="file" accept=".pdf,.png,.jpg,.jpeg" onChange={upload} />
    {role === 'ADMIN' && <button onClick={() => call(base + '/duplicates').then(r => r.json()).then(setMatches).catch(fail)}>Check duplicates</button>}
    {docs && !docs.length && <p>No documents yet.</p>}
    {docs?.map(d => <div key={d.id}>
      <p><button onClick={() => download(d)}>Download</button> {d.filename} <button onClick={() => correct(d)}>Correct details</button>{canDelete && <button onClick={() => remove(d)}>Delete</button>}</p>
      {d.category && <p>AI suggestion: {d.category} ({Math.round(d.confidence * 100)}%). Please verify.</p>}
      {d.applicantName && <p>Name: {d.applicantName}</p>}
      {d.subject && <p>Subject: {d.subject}</p>}
      <p>{d.summary}</p>
    </div>)}
    {matches && <p>{matches.length ? 'Possible duplicates: ' + matches.map(m => `${m.id} (${Math.round(m.score * 100)}%)`).join(', ') : 'No similar petitions found.'}</p>}
  </div>
}

export function StatusChart({ items }) {
  const counts = items.reduce((c, p) => ({ ...c, [p.status]: (c[p.status] || 0) + 1 }), {})
  return <article>{Object.entries(counts).map(([status, n]) => <div key={status}>
    {status}: {n}
    <div style={{ background: '#2e7d5b', height: 8, width: `${(n / items.length) * 100}%` }} />
  </div>)}</article>
}
