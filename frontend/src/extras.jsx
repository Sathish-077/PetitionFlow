import { useEffect, useState } from 'react'

const ta = {
  Dashboard: 'முகப்பு', Petitions: 'மனுக்கள்', Total: 'மொத்தம்', Pending: 'நிலுவை', Search: 'தேடு',
  'All statuses': 'அனைத்து நிலைகள்', 'No petitions found': 'மனுக்கள் இல்லை',
  'Submit and track your petition': 'உங்கள் மனுவை சமர்ப்பித்து நிலையை அறியுங்கள்',
  'Register, upload documents and follow every step with your tracking ID.': 'பதிவு செய்து, ஆவணங்களைப் பதிவேற்றி, மனு எண் மூலம் நிலையை அறியுங்கள்.',
  'Log in': 'உள்நுழை', 'Log out': 'வெளியேறு', 'Register as a citizen': 'குடிமகனாக பதிவு செய்க',
  'Create account': 'கணக்கு உருவாக்கு', 'Track a petition': 'மனுவின் நிலை அறிய', Track: 'தேடு',
  'New petition': 'புதிய மனு', 'Submit petition': 'மனுவை சமர்ப்பி', 'Add officer': 'அலுவலரை சேர்',
  name: 'பெயர்', email: 'மின்னஞ்சல்', password: 'கடவுச்சொல்', phone: 'தொலைபேசி', trackingId: 'மனு எண்',
  category: 'வகை', district: 'மாவட்டம்', subject: 'பொருள்', description: 'விவரம்',
  Notifications: 'அறிவிப்புகள்', 'Mark read': 'படித்தது', Officers: 'அலுவலர்கள்', Overdue: 'காலாவதி',
  RECEIVED: 'பெறப்பட்டது', UNDER_REVIEW: 'பரிசீலனையில்', ASSIGNED: 'ஒதுக்கப்பட்டது',
  UNDER_ENQUIRY: 'விசாரணையில்', ACTION_TAKEN: 'நடவடிக்கை எடுக்கப்பட்டது',
  RESOLVED: 'தீர்க்கப்பட்டது', REJECTED: 'நிராகரிக்கப்பட்டது', CLOSED: 'முடிக்கப்பட்டது'
}
const tamil = localStorage.getItem('lang') === 'ta'
export const t = key => (tamil && ta[key]) || key
export const LangButton = () => <button onClick={() => {
  localStorage.setItem('lang', tamil ? 'en' : 'ta'); location.reload()
}}>{tamil ? 'English' : 'தமிழ்'}</button>

export function Notifications({ api }) {
  const [list, setList] = useState([])
  const load = () => api('/notifications').then(setList).catch(() => {})
  useEffect(() => { load(); const timer = setInterval(load, 15000); return () => clearInterval(timer) }, [])
  return <article><details><summary>{t('Notifications')} ({list.filter(n => !n.seen).length})</summary>
    {list.map(n => <p key={n.id}>{n.seen ? n.message : <b>{n.message}</b>}{' '}
      {!n.seen && <button onClick={() => api(`/notifications/${n.id}/read`, undefined, 'PATCH').then(load)}>{t('Mark read')}</button>}</p>)}
  </details></article>
}

export function Officers({ officers, items }) {
  const open = id => items.filter(p => p.officerId === id && !['RESOLVED', 'REJECTED', 'CLOSED'].includes(p.status)).length
  return <article><h2>{t('Officers')}</h2>
    {officers.map(o => <p key={o.id}>{o.name} ({o.email}): {open(o.id)} open</p>)}</article>
}
