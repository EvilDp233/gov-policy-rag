export function renderMarkdown(raw: string): string {
  if (!raw) return ''
  const escaped = raw
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')

  const lines = escaped.split('\n')
  const html: string[] = []
  let inList = false

  const inlineFormat = (s: string) =>
    s
      .replace(/`([^`]+)`/g, '<code class="md-code">$1</code>')
      .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
      .replace(/\*([^*]+)\*/g, '<em>$1</em>')

  for (const line of lines) {
    const trimmed = line.trim()
    if (!trimmed) {
      if (inList) {
        html.push('</ul>')
        inList = false
      }
      continue
    }
    if (trimmed === '---') {
      if (inList) {
        html.push('</ul>')
        inList = false
      }
      html.push('<hr class="md-hr"/>')
      continue
    }
    if (trimmed.startsWith('### ')) {
      if (inList) {
        html.push('</ul>')
        inList = false
      }
      html.push(`<h4 class="md-h3">${inlineFormat(trimmed.slice(4))}</h4>`)
      continue
    }
    if (trimmed.startsWith('## ')) {
      if (inList) {
        html.push('</ul>')
        inList = false
      }
      html.push(`<h3 class="md-h2">${inlineFormat(trimmed.slice(3))}</h3>`)
      continue
    }
    if (trimmed.startsWith('&gt; ')) {
      if (inList) {
        html.push('</ul>')
        inList = false
      }
      html.push(`<blockquote class="md-quote">${inlineFormat(trimmed.slice(5))}</blockquote>`)
      continue
    }
    if (trimmed.startsWith('- ') || trimmed.startsWith('* ')) {
      if (!inList) {
        html.push('<ul class="md-ul">')
        inList = true
      }
      html.push(`<li>${inlineFormat(trimmed.slice(2))}</li>`)
      continue
    }
    if (inList) {
      html.push('</ul>')
      inList = false
    }
    html.push(`<p class="md-p">${inlineFormat(trimmed)}</p>`)
  }
  if (inList) html.push('</ul>')
  return html.join('')
}
