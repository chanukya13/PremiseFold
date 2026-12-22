const form = document.querySelector('form')
const password = document.getElementById('password')
const reveal = document.getElementById('reveal')
const notice = document.getElementById('notice')

// A returning browser can recover even when the hosting gateway answers before Spring.
if ('serviceWorker' in navigator) {
  navigator.serviceWorker.register('/workspace-start.js').catch(() => {
    // Private browsing or disabled workers must not block sign-in.
  })
}

reveal.hidden = false
reveal.addEventListener('click', () => {
  const hidden = password.type === 'password'
  password.type = hidden ? 'text' : 'password'
  reveal.textContent = hidden ? 'Hide' : 'Show'
})

password.addEventListener('input', () => {
  notice.textContent = ''
  password.removeAttribute('aria-invalid')
})
form.addEventListener('submit', (event) => {
  // The server accepts printable ASCII without spaces. Mobile paste can add whitespace.
  password.value = password.value.trim()
  let message = ''
  if (!document.cookie.split('; ').some(cookie => cookie.startsWith('XSRF-TOKEN='))) {
    message = 'Allow cookies for this site, then reload the page to sign in.'
  } else if (!/^[!-~]{20,72}$/.test(password.value) || /^\*+$/.test(password.value)) {
    message = 'Copy the full password from Render. Use the reveal or copy button to get the actual value.'
  }
  if (message) {
    event.preventDefault()
    notice.textContent = message
    password.setAttribute('aria-invalid', 'true')
    password.focus()
  }
})
