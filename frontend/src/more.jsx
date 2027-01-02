import { useEffect, useState } from 'react'
import { t } from './extras.jsx'
import { ask, sure } from './dialog.js'

const fail = e => alert(e.message)

export function PetitionTools({ api, petition, role, reload }) {
  const [history, setHistory] = useState(null)
  const base = `/petitions/${petition.id}`
  return <div>
    <button onClick={() => history ? setHistory(null) : api(base + '/history').then(setHistory).catch(fail)}>
      {history ? 'Hide history' : 'Show history'}</button>
    {role === 'OFFICER' && <button onClick={async () => {
      const reason = await ask('Reason for reassignment')
      if (reason) api(base + '/reassign-request', { reason }).then(() => alert('Request sent to admin')).catch(fail)
    }}>Request reassignment</button>}
    {role === 'ADMIN' && <label> Deadline <input type="date" value={petition.deadline}
      onChange={e => e.target.value && api(base + '/deadline', { deadline: e.target.value }, 'PATCH').then(reload).catch(fail)} /></label>}
    {(role === 'ADMIN' || (role === 'CITIZEN' && petition.status === 'RECEIVED')) && <button style={{ background: '#a3263a' }} onClick={async () => {
      if (await sure('Delete this petition with its documents and history? This cannot be undone.'))
        api(base, undefined, 'DELETE').then(reload).catch(fail)
    }}>Delete petition</button>}
    {history?.map(h => <p key={h.id}>{new Date(h.at).toLocaleString()}: {t(h.newStatus)}, {h.remarks}</p>)}
  </div>
}

function Bars({ title, values }) {
  const max = Math.max(1, ...Object.values(values))
  return <article><h2>{title}</h2>{Object.entries(values).map(([k, n]) => <div key={k}>{k}: {n}
    <div style={{ background: '#0b2a5b', height: 8, width: `${(n / max) * 100}%` }} /></div>)}</article>
}

const group = (items, key) => items.reduce((c, p) => ({ ...c, [key(p)]: (c[key(p)] || 0) + 1 }), {})

function ResolutionTime({ api, items }) {
  const [text, setText] = useState('Calculating...')
  useEffect(() => {
    const finished = items.filter(p => ['RESOLVED', 'CLOSED'].includes(p.status))
    Promise.all(finished.map(p => api(`/petitions/${p.id}/history`).then(list => {
      const end = list.find(h => h.newStatus === 'RESOLVED')
      return end ? (new Date(end.at) - new Date(p.createdAt)) / 86400000 : null
    }))).then(all => {
      const days = all.filter(d => d !== null)
      setText(days.length ? (days.reduce((a, b) => a + b, 0) / days.length).toFixed(1) + ' days' : 'No resolved petitions yet')
    }).catch(() => setText('Could not calculate'))
  }, [items])
  return <article><h2>Average resolution time</h2><p>{text}</p></article>
}

export const Reports = ({ api, items }) => <>
  <ResolutionTime api={api} items={items} />
  <Bars title="By category" values={group(items, p => p.category)} />
  <Bars title="By month" values={group(items, p => p.createdAt.slice(0, 7))} />
</>

export function AuditLog({ api }) {
  const [logs, setLogs] = useState([])
  useEffect(() => { api('/audit-logs').then(setLogs).catch(fail) }, [])
  return <article><h2>Audit log</h2>{!logs.length && <p>No actions recorded yet.</p>}
    {logs.map(l => <p key={l.id}>{new Date(l.createdAt).toLocaleString()}: {l.action} (user {l.userId.slice(0, 8)})</p>)}</article>
}
