const style = document.createElement('style')
style.textContent = `
dialog.pf{border:0;border-radius:16px;padding:0;width:min(420px,92vw);box-shadow:0 24px 60px #0b2a5b55;color:#14233b}
dialog.pf::backdrop{background:#0b2a5b88;backdrop-filter:blur(3px)}
dialog.pf h3{margin:0;padding:14px 20px;color:#fff;background:linear-gradient(110deg,#0b2a5b,#1d5fbf 60%,#1f8a5f)}
dialog.pf form{margin:0;padding:18px 20px;border:0;box-shadow:none;border-radius:0}
dialog.pf p{margin:0 0 10px;overflow-wrap:anywhere}
dialog.pf .row{display:flex;justify-content:flex-end;gap:8px;margin-top:12px}
dialog.pf .row button{margin:0}
dialog.pf .cancel{background:#e6edf7;color:#0b2a5b;box-shadow:none}`
document.head.append(style)

// Resolves to null on cancel, the typed text for a question, or true for OK
function open(message, { input, cancel = true } = {}) {
  return new Promise(resolve => {
    const box = document.createElement('dialog')
    box.className = 'pf'
    box.innerHTML = `<h3>PetitionFlow</h3><form method="dialog"><p></p>
      ${input !== undefined ? '<input required maxlength="200">' : ''}
      <div class="row">${cancel ? '<button type="button" class="cancel">Cancel</button>' : ''}<button value="ok">OK</button></div></form>`
    box.querySelector('p').textContent = message
    const field = box.querySelector('input')
    if (field) field.value = input
    box.querySelector('.cancel')?.addEventListener('click', () => box.close())
    box.addEventListener('close', () => {
      resolve(box.returnValue === 'ok' ? (field ? field.value.trim() : true) : null)
      box.remove()
    })
    document.body.append(box)
    box.showModal()
  })
}

export const ask = (message, value = '') => open(message, { input: value })
export const sure = message => open(message)
window.alert = message => { open(message, { cancel: false }) }
