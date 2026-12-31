// /bugs: every bug and crash ticket as one HTML file. Print it to PDF in the browser.
const TYPES = ['bug', 'crash'];
const EMBED_BUDGET = 6 * 1024 * 1024; // raw bytes for embedded images and logs; keeps the file under the 10 MB upload limit

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const embedText = (e) => [e.title, e.description, ...e.fields.map((f) => `${f.name}: ${f.value}`)].filter(Boolean).join('\n');

async function collect(guild) {
  const reports = [];
  for (const ch of guild.channels.cache.values()) {
    const [tag, uid, type] = ch.topic?.split(':') || [];
    if (tag !== 'ticket' || !TYPES.includes(type)) continue;
    const msgs = [...(await ch.messages.fetch({ limit: 100 })).values()].reverse();
    // Only claimed tickets: the bot posts "claimed this ticket" when staff claims.
    if (!msgs.some((m) => m.author.bot && m.content.includes('claimed this ticket'))) continue;
    reports.push({
      channel: ch, title: ch.name, type, reporter: uid, created: ch.createdAt,
      items: msgs.map((m) => ({
        who: m.author.bot ? 'Atomic Client Bot' : m.author.tag,
        time: m.createdAt,
        text: [m.content, ...m.embeds.map(embedText)].filter(Boolean).join('\n'),
        files: m.attachments.map((a) => ({ name: a.name, url: a.url, type: a.contentType || '', size: a.size })),
      })).filter((x) => x.text || x.files.length),
    });
  }
  return reports;
}

// Images and text logs go into the file. Videos and other files stay links, and Discord links expire.
async function embedFiles(reports) {
  let budget = EMBED_BUDGET;
  for (const r of reports) for (const it of r.items) for (const f of it.files) {
    const img = f.type.startsWith('image/');
    const txt = f.type.startsWith('text/') || /\.(log|txt)$/i.test(f.name);
    if ((!img && !txt) || f.size > budget) continue;
    try {
      const res = await fetch(f.url);
      if (!res.ok) continue;
      const buf = Buffer.from(await res.arrayBuffer());
      if (buf.length > budget) continue;
      budget -= buf.length;
      if (img) f.dataUri = `data:${f.type};base64,${buf.toString('base64')}`;
      else f.text = buf.toString('utf8').slice(0, 50000);
    } catch { /* stays a link */ }
  }
  return reports;
}

function renderHtml(reports, title = 'Atomic Client: bug and crash reports', now = new Date()) {
  const day = (d) => new Date(d).toISOString().replace('T', ' ').slice(0, 16) + ' UTC';
  const file = (f) => {
    if (f.dataUri) return `<figure><img src="${f.dataUri}" alt="${esc(f.name)}"><figcaption>${esc(f.name)}</figcaption></figure>`;
    if (f.text != null) return `<details><summary>${esc(f.name)}</summary><pre>${esc(f.text)}</pre></details>`;
    return `<p><a href="${esc(f.url)}">${esc(f.name)}</a> (link, expires after some time)</p>`;
  };
  const body = reports.map((r) => `
<section>
  <h2>#${esc(r.title)} <span class="tag">${esc(r.type)}</span></h2>
  <p class="meta">Reporter ID ${esc(r.reporter)} · opened ${day(r.created)} · ${r.items.length} messages</p>
  ${r.items.map((it) => `
  <div class="msg">
    <div class="meta">${esc(it.who)} · ${day(it.time)}</div>
    ${it.text ? `<pre>${esc(it.text)}</pre>` : ''}
    ${it.files.map(file).join('')}
  </div>`).join('')}
</section>`).join('');
  const css = 'body{font-family:system-ui,Arial,sans-serif;background:#0a1822;color:#e6f4f2;margin:32px;max-width:1000px}'
    + 'h1,h2{color:#14d9c6}h2{border-bottom:1px solid #1d3a44;padding-bottom:6px}.tag{font-size:12px;background:#2f80ed;padding:2px 8px;border-radius:4px}'
    + '.meta{color:#7fa3a8;font-size:13px}.msg{border-left:3px solid #14d9c6;padding:6px 12px;margin:12px 0}'
    + 'pre{white-space:pre-wrap;word-break:break-word;background:#06121a;padding:10px;border-radius:6px}img{max-width:100%;border-radius:6px}figure{margin:8px 0}'
    + '@media print{body{background:#fff;color:#000}h1,h2{color:#000}pre{background:#f2f2f2}}';
  return `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><title>${esc(title)}</title><style>${css}</style></head>`
    + `<body><h1>${esc(title)}</h1><p class="meta">Generated ${day(now)} · ${reports.length} tickets</p>${body}</body></html>`;
}

module.exports = { collect, embedFiles, renderHtml };
