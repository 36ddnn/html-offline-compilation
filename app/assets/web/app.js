/* HTML离线编译 · 界面逻辑 */

const ICON = {
  plus: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M12 5v14M5 12h14"/></svg>',
  back: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M15 4 7 12l8 8"/></svg>',
  chev: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M9 5l7 7-7 7"/></svg>',
  file: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M13 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V9z"/><path d="M13 3v6h6"/></svg>',
  folder: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 7a2 2 0 0 1 2-2h4l2 2h6a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/></svg>',
  code: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M9 8 4 12l5 4"/><path d="M15 8l5 4-5 4"/></svg>',
  play: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M8 5l11 7-11 7z"/></svg>',
  box: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3l8 4v10l-8 4-8-4V7z"/><path d="M4 7l8 4 8-4"/><path d="M12 11v10"/></svg>',
  image: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4" width="18" height="16" rx="2"/><circle cx="9" cy="10" r="1.5"/><path d="M4 18l5-5 4 4 3-3 4 4"/></svg>',
  search: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="11" cy="11" r="6"/><path d="M16 16l4 4"/></svg>',
  trash: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 7h16"/><path d="M9 7V5h6v2"/><path d="M6 7l1 13h10l1-13"/></svg>',
  check: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M5 13l4 4 10-10"/></svg>'
};

const S = {
  data: { projects: [], version: '' },
  proj: null,
  files: [],
  draft: null,
  pick: null
};

let seq = 0;
const pending = {};
const app = document.getElementById('app');

/* ---------- 基础 ---------- */
function esc(s) {
  return String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
function fmtSize(n) {
  n = Number(n) || 0;
  if (n < 1024) return n + ' B';
  if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB';
  return (n / 1024 / 1024).toFixed(1) + ' MB';
}
function go(hash) { location.hash = hash; }
function toast(msg) {
  let t = document.querySelector('.toast');
  if (t) t.remove();
  t = document.createElement('div');
  t.className = 'toast';
  t.textContent = msg;
  document.body.appendChild(t);
  setTimeout(() => t.remove(), 1900);
}
function refresh() {
  try { S.data = JSON.parse(wy.state() || '{"projects":[]}'); }
  catch (e) { S.data = { projects: [] }; }
}
function rnd(n) {
  const a = 'abcdefghijklmnopqrstuvwxyz', out = [];
  for (let i = 0; i < n; i++) out.push(a[Math.floor(Math.random() * 26)]);
  return out.join('');
}

window.wyEvent = function (raw) {
  let e;
  try { e = JSON.parse(raw); } catch (err) { return; }
  const p = pending[e.token];
  if (!p) return;
  if (e.type === 'progress' && p.prog) p.prog(e.pct || 0, e.label || '');
  else if (e.type === 'done') { delete pending[e.token]; if (p.done) p.done(e.data || {}); }
  else if (e.type === 'error') { delete pending[e.token]; if (p.fail) p.fail(e.msg || ''); else toast(e.msg || '操作失败'); }
};

function newToken(prog, done, fail) {
  const t = 't' + (++seq);
  pending[t] = { prog: prog, done: done, fail: fail };
  return t;
}

/* 进度浮层 */
function progressBox(title) {
  const mask = document.createElement('div');
  mask.className = 'mask center';
  mask.innerHTML = `<div class="dialog">
      <div class="t">${esc(title)}</div>
      <div class="p"><i style="width:0%"></i></div>
      <div class="s"></div>
    </div>`;
  document.body.appendChild(mask);
  const bar = mask.querySelector('.p i');
  const label = mask.querySelector('.s');
  return {
    set(pct, text) {
      bar.style.width = Math.max(2, Math.min(100, pct)) + '%';
      if (text) label.textContent = text;
    },
    close() { mask.remove(); }
  };
}

/* 页面内确认框与输入框，不依赖系统弹窗 */
function askConfirm(text) {
  return new Promise(resolve => {
    const mask = document.createElement('div');
    mask.className = 'mask center';
    mask.innerHTML = `<div class="dialog">
        <div class="t">${esc(text)}</div>
        <div class="btn-row">
          <button class="btn btn-ghost" data-v="0">取消</button>
          <button class="btn btn-primary" data-v="1">确定</button>
        </div>
      </div>`;
    mask.addEventListener('click', ev => {
      const b = ev.target.closest('[data-v]');
      if (!b) return;
      mask.remove();
      resolve(b.dataset.v === '1');
    });
    document.body.appendChild(mask);
  });
}

function askInput(title, value, placeholder) {
  return new Promise(resolve => {
    const mask = document.createElement('div');
    mask.className = 'mask center';
    mask.innerHTML = `<div class="dialog">
        <div class="t">${esc(title)}</div>
        <div class="field" style="margin-top:16px">
          <input id="askIn" value="${esc(value || '')}" placeholder="${esc(placeholder || '')}">
        </div>
        <div class="btn-row">
          <button class="btn btn-ghost" data-v="0">取消</button>
          <button class="btn btn-primary" data-v="1">确定</button>
        </div>
      </div>`;
    const input = mask.querySelector('#askIn');
    mask.addEventListener('click', ev => {
      const b = ev.target.closest('[data-v]');
      if (!b) return;
      const val = input.value.trim();
      mask.remove();
      resolve(b.dataset.v === '1' ? val : null);
    });
    document.body.appendChild(mask);
    setTimeout(() => input.focus(), 50);
  });
}

/* 删除确认：倒计时 3 秒，之后必须原样输入「确认删除」才放行 */
function askPurge(n) {
  return new Promise(resolve => {
    const mask = document.createElement('div');
    mask.className = 'mask center';
    mask.innerHTML = `<div class="dialog">
        <div class="t">删除 ${n} 个项目</div>
        <div class="s" style="margin-top:8px">项目里的代码和设置会一起删掉，删了就找不回来。倒计时结束、输入「确认删除」才能继续。</div>
        <div class="field" style="margin-top:16px">
          <input id="purgeIn" placeholder="确认删除" autocomplete="off" spellcheck="false">
        </div>
        <div class="btn-row">
          <button class="btn btn-ghost" data-v="0">取消</button>
          <button class="btn btn-primary" data-v="1" disabled>3</button>
        </div>
      </div>`;
    const input = mask.querySelector('#purgeIn');
    const okBtn = mask.querySelector('[data-v="1"]');
    let left = 3;
    const timer = setInterval(() => {
      left--;
      if (left > 0) {
        okBtn.textContent = String(left);
      } else {
        okBtn.textContent = '删除';
        clearInterval(timer);
      }
      sync();
    }, 1000);
    function sync() {
      okBtn.disabled = !(left <= 0 && input.value.trim() === '确认删除');
    }
    input.addEventListener('input', sync);
    mask.addEventListener('click', ev => {
      const b = ev.target.closest('[data-v]');
      if (!b || b.disabled) return;
      clearInterval(timer);
      mask.remove();
      resolve(b.dataset.v === '1');
    });
    document.body.appendChild(mask);
  });
}

/* ---------- 路由 ---------- */
window.addEventListener('hashchange', render);

function parts() {
  const h = location.hash.replace(/^#\/?/, '');
  return h ? h.split('/') : [];
}

function topBar(title, opts) {
  opts = opts || {};
  const left = opts.back
    ? `<button class="icon-btn" data-act="back">${ICON.back}</button>`
    : '';
  const right = opts.right || '';
  return `<div class="top">${left}<h1>${esc(title)}</h1>${right}</div>`;
}

function flushEditor() {
  if (!S.editor) return;
  try { wy.write(S.editor.id, S.editor.path, S.editor.ta.value); } catch (e) { }
  S.editor = null;
}

function render() {
  flushEditor();
  const p = parts();
  if (p.length === 0) return renderList();
  S.pick = null;
  if (p[0] === 'new') return renderForm(null);
  if (p[0] === 'p' && p[1]) {
    const id = p[1];
    S.proj = JSON.parse(wy.project(id) || '{}');
    if (!S.proj.id) { go('/'); return; }
    if (p[2] === 'code') return renderCode(id);
    if (p[2] === 'edit') return renderEditor(id, decodeURIComponent(p[3] || ''));
    if (p[2] === 'info') return renderForm(id);
    if (p[2] === 'publish') return renderPublish(id);
    return renderProject(id);
  }
  go('/');
}

/* ---------- 项目列表 ---------- */
function renderList() {
  refresh();
  const items = S.data.projects || [];
  const pick = S.pick;
  const on = pick ? new Set(pick.ids) : null;
  const rows = items.length ? items.map(p => {
    if (pick) {
      const sel = on.has(p.id);
      return `
    <button class="row" data-act="pickRow" data-id="${p.id}">
      <span class="avatar">${p.icon ? `<img src="${p.icon}">` : ICON.box}</span>
      <span class="grow">
        <span class="t">${esc(p.name)}</span>
        <span class="s">${esc(p.pkg)} · ${p.fileCount || 0} 个文件</span>
      </span>
      <span class="tick${sel ? ' on' : ''}">${sel ? ICON.check : ''}</span>
    </button>`;
    }
    return `
    <button class="row" data-act="open" data-id="${p.id}">
      <span class="avatar">${p.icon ? `<img src="${p.icon}">` : ICON.box}</span>
      <span class="grow">
        <span class="t">${esc(p.name)}</span>
        <span class="s">${esc(p.pkg)} · ${p.fileCount || 0} 个文件</span>
      </span>
      <span class="chev">${ICON.chev}</span>
    </button>`;
  }).join('') : `<div class="empty">${pick ? '没有项目' : '还没有项目'}</div>`;

  const right = pick
    ? `<button class="text-btn" data-act="pickOff">取消</button>`
    : `<button class="icon-btn" data-act="pickOn">${ICON.trash}</button><button class="icon-btn" data-act="new">${ICON.plus}</button>`;

  const foot = pick
    ? `<div class="btn-row" style="margin-top:24px"><button class="btn btn-primary" data-act="pickDel"${on.size ? '' : ' disabled'}>${on.size ? '删除 ' + on.size + ' 个项目' : '删除'}</button></div>`
    : '';

  app.innerHTML = `<div class="wrap col">
      ${topBar(pick ? '选择项目' : '项目', { right: right })}
      <div class="list">${rows}</div>
      ${foot}
      <div class="foot">无忧易连出品</div>
    </div>`;
}

/* ---------- 新建 / 编辑项目信息 ---------- */
const PERMS = [
  { k: 'android.permission.INTERNET', n: '网络', lock: true },
  { k: 'android.permission.CAMERA', n: '相机' },
  { k: 'android.permission.RECORD_AUDIO', n: '麦克风' },
  { k: 'android.permission.ACCESS_FINE_LOCATION', n: '定位' },
  { k: 'android.permission.READ_CONTACTS', n: '通讯录' },
  { k: 'android.permission.READ_PHONE_STATE', n: '电话状态' },
  { k: 'android.permission.READ_EXTERNAL_STORAGE', n: '读取存储' },
  { k: 'android.permission.WRITE_EXTERNAL_STORAGE', n: '写入存储' },
  { k: 'android.permission.POST_NOTIFICATIONS', n: '通知' },
  { k: 'android.permission.VIBRATE', n: '振动' },
  { k: 'android.permission.WAKE_LOCK', n: '屏幕常亮' },
  { k: 'android.permission.CALL_PHONE', n: '拨打电话' },
  { k: 'android.permission.SEND_SMS', n: '发送短信' },
  { k: 'android.permission.BLUETOOTH', n: '蓝牙' },
  { k: 'android.permission.NFC', n: 'NFC' }
];

function renderForm(id) {
  const editing = !!id;
  const p = editing ? JSON.parse(wy.project(id) || '{}') : {};
  if (editing && !p.id) { go('/'); return; }
  const on = new Set(p.perms || []);
  on.add('android.permission.INTERNET');
  S.draft = {
    id: editing ? id : '',
    icon: p.icon || '',
    perms: on
  };

  const permRows = PERMS.map(x => `
    <div class="switch-row" data-perm="${x.k}">
      <span class="grow">${x.n}</span>
      <span class="switch ${on.has(x.k) ? 'on' : ''} ${x.lock ? 'locked' : ''}"><i></i></span>
    </div>`).join('');

  app.innerHTML = `<div class="wrap">
      ${topBar(editing ? '项目信息' : '新建项目', { back: true })}
      <div class="icon-pick">
        <span class="big" id="iconBox">${S.draft.icon ? `<img src="${S.draft.icon}">` : ICON.image}</span>
        <button class="link" data-act="pickIcon">选择图标</button>
      </div>
      <div class="field">
        <label>软件名称</label>
        <input id="f-name" value="${esc(p.name || '')}" placeholder="必填">
      </div>
      <div class="field">
        <label>软件包名</label>
        <input id="f-pkg" value="${esc(p.pkg || ('com.wyhtml.' + rnd(4) + '.' + rnd(4)))}">
      </div>
      <div class="field">
        <label>版本号</label>
        <input id="f-ver" value="${esc(p.versionName || '1.0.0')}">
      </div>
      <div class="field">
        <label>版号</label>
        <input id="f-code" value="${esc(p.versionCode || '')}" placeholder="空">
      </div>
      <div class="field">
        <label>开发者信息</label>
        <input id="f-dev" value="${esc(p.developer || '')}" placeholder="空">
      </div>
      <div class="group">
        <div class="group-head">申请权限</div>
        ${permRows}
      </div>
      <div class="btn-row">
        <button class="btn btn-primary" data-act="saveForm">${editing ? '保存' : '创建'}</button>
      </div>
    </div>`;
}

/* ---------- 项目主页 ---------- */
function renderProject(id) {
  const p = S.proj;
  const perms = (p.perms || []).length;
  app.innerHTML = `<div class="wrap">
      ${topBar('项目', { back: true })}
      <div class="icon-pick">
        <span class="big">${p.icon ? `<img src="${p.icon}">` : ICON.box}</span>
        <span class="grow">
          <div class="t" style="font-size:var(--fs-md)">${esc(p.name)}</div>
          <div class="s" style="font-size:var(--fs-xs);color:var(--sub);margin-top:4px">${esc(p.versionName)} · ${p.fileCount || 0} 个文件</div>
        </span>
      </div>
      <div class="list" style="margin-top:24px">
        <button class="row" data-act="code"><span class="avatar">${ICON.code}</span>
          <span class="grow"><span class="t">文件与代码</span></span><span class="chev">${ICON.chev}</span></button>
        <button class="row" data-act="preview"><span class="avatar">${ICON.play}</span>
          <span class="grow"><span class="t">预览</span></span><span class="chev">${ICON.chev}</span></button>
        <button class="row" data-act="publish"><span class="avatar">${ICON.box}</span>
          <span class="grow"><span class="t">发布</span></span><span class="chev">${ICON.chev}</span></button>
      </div>
      <div class="group">
        <div class="kv"><span class="k">包名</span><span class="v">${esc(p.pkg)}</span></div>
        <div class="kv"><span class="k">版本</span><span class="v">${esc(p.versionName)}${p.versionCode ? ' · ' + p.versionCode : ''}</span></div>
        <div class="kv"><span class="k">开发者</span><span class="v">${esc(p.developer || '未填写')}</span></div>
        <div class="kv"><span class="k">权限</span><span class="v">${perms} 项</span></div>
      </div>
      <div class="btn-row">
        <button class="btn btn-ghost" data-act="info">修改信息</button>
        <button class="btn btn-ghost" data-act="del">删除项目</button>
      </div>
    </div>`;
}

/* ---------- 文件与代码 ---------- */
function renderCode(id) {
  S.files = JSON.parse(wy.files(id) || '[]');
  const rows = S.files.length ? S.files.map(f => `
    <button class="frow" data-act="openFile" data-path="${encodeURIComponent(f.p)}" style="width:100%;text-align:left">
      <span class="avatar">${ICON.file}</span>
      <span class="grow"><span class="t">${esc(f.p)}</span><span class="s">${fmtSize(f.s)}</span></span>
      <span class="chev">${ICON.chev}</span>
    </button>`).join('') : `<div class="empty">还没有文件</div>`;

  app.innerHTML = `<div class="wrap">
      ${topBar('文件', { back: true, right: `<button class="icon-btn" data-act="add">${ICON.plus}</button>` })}
      <div class="list">${rows}</div>
    </div>`;
}

/* ---------- 代码高亮 ---------- */
const HIGHLIGHT = {
  html: [
    ['c', '<!--[\\s\\S]*?-->'],
    ['s', '"[^"]*"|\'[^\']*\''],
    ['t', '<\\/?[A-Za-z][\\w:.-]*'],
    ['k', '\\b(?:DOCTYPE|doctype)\\b'],
    ['p', '\\/?>'],
    ['a', '[A-Za-z_:][\\w:.-]*(?=\\s*=)']
  ],
  css: [
    ['c', '\\/\\*[\\s\\S]*?\\*\\/'],
    ['s', '"[^"]*"|\'[^\']*\''],
    ['k', '@[\\w-]+'],
    ['a', '[-a-zA-Z]+(?=\\s*:)'],
    ['n', '#[0-9a-fA-F]{3,8}|\\b\\d+(?:\\.\\d+)?(?:px|em|rem|%|vh|vw|s|ms|deg|fr)?\\b']
  ],
  js: [
    ['c', '\\/\\/[^\\n]*|\\/\\*[\\s\\S]*?\\*\\/'],
    ['s', '`(?:\\\\.|[^`\\\\])*`|"(?:\\\\.|[^"\\\\])*"|\'(?:\\\\.|[^\'\\\\])*\''],
    ['k', '\\b(?:var|let|const|function|return|if|else|for|while|do|switch|case|break|continue|new|this|class|extends|super|try|catch|finally|throw|typeof|instanceof|in|of|delete|void|yield|async|await|import|from|export|default|null|undefined|true|false)\\b'],
    ['n', '\\b\\d+(?:\\.\\d+)?\\b'],
    ['f', '[A-Za-z_$][\\w$]*(?=\\()']
  ],
  json: [
    ['s', '"(?:\\\\.|[^"\\\\])*"(?=\\s*:)'],
    ['v', '"(?:\\\\.|[^"\\\\])*"'],
    ['n', '\\b-?\\d+(?:\\.\\d+)?\\b'],
    ['k', '\\b(?:true|false|null)\\b']
  ],
  md: [
    ['k', '^#{1,6} .*$'],
    ['a', '\\*\\*[^*\\n]+\\*\\*'],
    ['s', '`[^`\\n]*`'],
    ['n', '^\\s*[-*+] '],
    ['c', '^> .*$']
  ]
};

function langOf(path) {
  const ext = (String(path).split('.').pop() || '').toLowerCase();
  return ({ html: 'html', htm: 'html', svg: 'html', xml: 'html', php: 'html',
    css: 'css', js: 'js', mjs: 'js', ts: 'js', json: 'json',
    md: 'md', markdown: 'md' })[ext] || 'txt';
}

function escHtml(s) {
  return s.replace(/[&<>]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;' }[c]));
}

function highlight(code, lang) {
  const rules = HIGHLIGHT[lang];
  if (!rules) return escHtml(code);
  let re;
  try {
    re = new RegExp(rules.map(r => '(' + r[1] + ')').join('|'), 'gm');
  } catch (e) {
    return escHtml(code);
  }
  let out = '', last = 0, m;
  while ((m = re.exec(code)) !== null) {
    if (m[0] === '') { re.lastIndex++; continue; }
    if (m.index > last) out += escHtml(code.slice(last, m.index));
    let cls = 'p';
    for (let i = 0; i < rules.length; i++) {
      if (m[i + 1] !== undefined) { cls = rules[i][0]; break; }
    }
    out += '<span class="h-' + cls + '">' + escHtml(m[0]) + '</span>';
    last = re.lastIndex;
  }
  out += escHtml(code.slice(last));
  return out;
}

/* ---------- 格式化 ---------- */
const protectStr = src => {
  const keep = [];
  const s = src.replace(/`(?:\\.|[^`\\])*`|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'/g, m => {
    keep.push(m);
    return '\u0002' + (keep.length - 1) + '\u0002';
  });
  return { s: s, keep: keep };
};

const restoreStr = (src, keep) => src.replace(/\u0002(\d+)\u0002/g, (m, i) => keep[+i]);

function fmtHtml(src) {
  const blocks = [];
  let s = src.replace(/<(script|style|pre)\b[\s\S]*?<\/\1>/gi, m => {
    blocks.push(m);
    return '\u0003' + (blocks.length - 1) + '\u0003';
  });
  const parts = s.split(/(<[^>]*>)/).filter(x => x !== '');
  const out = [];
  let depth = 0;
  for (const p of parts) {
    if (p[0] === '<') {
      const tag = p.trim();
      const closing = /^<\//.test(tag);
      const decl = /^<[!?]/.test(tag);
      const selfClose = /\/>$/.test(tag) ||
        /^<(?:br|hr|img|input|meta|link|source|area|base|col|embed|param|track|wbr)\b/i.test(tag);
      if (closing) depth = Math.max(0, depth - 1);
      if (tag.indexOf('\u0003') >= 0) {
        out.push('  '.repeat(depth) + tag);
      } else {
        out.push('  '.repeat(depth) + tag);
      }
      if (!closing && !selfClose && !decl) depth++;
    } else {
      const t = p.trim();
      if (t) out.push('  '.repeat(depth) + t);
    }
  }
  let res = out.join('\n');
  res = res.replace(/\u0003(\d+)\u0003/g, (m, i) => blocks[+i].trim());
  return res.replace(/\n{3,}/g, '\n\n').trim() + '\n';
}

function fmtCss(src) {
  const p = protectStr(src);
  let s = p.s.replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/\s+/g, ' ')
    .replace(/\s*([{};])\s*/g, '$1')
    .replace(/;}/g, '}');
  const out = [];
  let depth = 0, buf = '';
  for (const ch of s) {
    if (ch === '{') {
      out.push('  '.repeat(depth) + buf.trim() + ' {');
      depth++; buf = '';
    } else if (ch === '}') {
      if (buf.trim()) out.push('  '.repeat(depth) + buf.trim());
      depth = Math.max(0, depth - 1);
      out.push('  '.repeat(depth) + '}');
      buf = '';
    } else if (ch === ';') {
      if (buf.trim()) out.push('  '.repeat(depth) + buf.trim() + ';');
      buf = '';
    } else buf += ch;
  }
  if (buf.trim()) out.push('  '.repeat(depth) + buf.trim());
  return restoreStr(out.join('\n'), p.keep);
}

function reindent(src) {
  const p = protectStr(src);
  let depth = 0;
  const out = p.s.split('\n').map(line => {
    const t = line.trim();
    if (!t) return '';
    const leadClose = (t.match(/^[}\])]+/) || [''])[0].length;
    const d = Math.max(0, depth - leadClose);
    const open = (t.match(/[{[(`]/g) || []).length;
    const close = (t.match(/[}\])`]/g) || []).length;
    depth = Math.max(0, depth + open - close);
    return '  '.repeat(d) + t;
  });
  return restoreStr(out.join('\n'), p.keep);
}

function formatCode(code, lang) {
  try {
    if (lang === 'html') return fmtHtml(code);
    if (lang === 'css') return fmtCss(code);
    if (lang === 'js') return reindent(code);
    if (lang === 'json') { return JSON.stringify(JSON.parse(code), null, 2); }
    if (lang === 'md') return code.replace(/[ \t]+$/gm, '').replace(/\n{3,}/g, '\n\n').trim() + '\n';
  } catch (e) {
    return null;
  }
  return null;
}

/* ---------- 语法提示词库 ---------- */
const SUG_TAG = ('a abbr address area article aside audio b base bdi bdo blockquote body br button ' +
  'canvas caption cite code col colgroup data datalist dd del details dfn dialog div dl dt em embed ' +
  'fieldset figcaption figure footer form h1 h2 h3 h4 h5 h6 head header hr html i iframe img input ins ' +
  'kbd label legend li link main map mark menu meta meter nav noscript object ol optgroup option output ' +
  'p param picture pre progress q rp rt ruby s samp script section select slot small source span strong ' +
  'style sub summary sup table tbody td template textarea tfoot th thead time title tr track u ul var ' +
  'video wbr').split(' ');

const SUG_ATTR = ('accept accesskey action align allow alt async autocomplete autofocus autoplay ' +
  'charset checked cite class cols colspan content contenteditable controls coords crossorigin data ' +
  'datetime decoding default defer dir dirname disabled download draggable enctype enterkeyhint for form ' +
  'formaction headers height hidden high href hreflang http-equiv id inputmode integrity ismap kind label ' +
  'lang list loading loop low max maxlength media method min minlength multiple muted name novalidate open ' +
  'optimum pattern placeholder playsinline poster preload readonly referrerpolicy rel required reversed role ' +
  'rows rowspan sandbox scope selected shape size sizes slot span spellcheck src srcdoc srclang srcset start ' +
  'step style tabindex target title translate type usemap value width wrap ' +
  'aria-label aria-hidden aria-expanded aria-controls aria-live aria-describedby').split(' ');

const SUG_ATTR_VAL = {
  type: ('text button submit reset checkbox radio file password email number tel url search date time ' +
    'datetime-local month week color range hidden image').split(' '),
  method: ['get', 'post'],
  target: ['_self', '_blank', '_parent', '_top'],
  rel: ['stylesheet', 'preload', 'icon', 'prefetch', 'noopener', 'noreferrer', 'canonical', 'manifest'],
  charset: ['utf-8', 'gbk'],
  enctype: ['multipart/form-data', 'application/x-www-form-urlencoded', 'text/plain'],
  autocomplete: ['on', 'off'],
  inputmode: ['text', 'numeric', 'decimal', 'tel', 'email', 'url', 'search', 'none'],
  loading: ['lazy', 'eager'],
  crossorigin: ['anonymous', 'use-credentials'],
  wrap: ['soft', 'hard', 'off'],
  scope: ['row', 'col', 'rowgroup', 'colgroup'],
  preload: ['auto', 'metadata', 'none'],
  decoding: ['sync', 'async', 'auto'],
  referrerpolicy: ['no-referrer', 'origin', 'same-origin', 'no-referrer-when-downgrade'],
  dir: ['ltr', 'rtl', 'auto'],
  translate: ['yes', 'no'],
  contenteditable: ['true', 'false'],
  draggable: ['true', 'false'],
  spellcheck: ['true', 'false'],
  role: ['button', 'dialog', 'list', 'listitem', 'navigation', 'main', 'banner', 'tab', 'tabpanel'],
  as: ['script', 'style', 'image', 'font', 'audio', 'video', 'document']
};

const SUG_ATRULE = ('@media @supports @keyframes @font-face @import @namespace @page @charset @layer ' +
  '@container @property').split(' ');

const SUG_CSS = ('align-content align-items align-self all animation animation-delay animation-direction ' +
  'animation-duration animation-fill-mode animation-iteration-count animation-name animation-play-state ' +
  'animation-timing-function appearance aspect-ratio backdrop-filter backface-visibility background ' +
  'background-attachment background-blend-mode background-clip background-color background-image ' +
  'background-origin background-position background-repeat background-size border border-bottom ' +
  'border-bottom-color border-bottom-left-radius border-bottom-right-radius border-bottom-style ' +
  'border-bottom-width border-collapse border-color border-image border-left border-left-color ' +
  'border-left-style border-left-width border-radius border-right border-right-color border-right-style ' +
  'border-right-width border-spacing border-style border-top border-top-color border-top-left-radius ' +
  'border-top-right-radius border-top-style border-top-width border-width bottom box-shadow box-sizing ' +
  'caption-side caret-color clear clip clip-path color column-count column-gap column-width columns contain ' +
  'content counter-increment counter-reset cursor direction display empty-cells filter flex flex-basis ' +
  'flex-direction flex-flow flex-grow flex-shrink flex-wrap float font font-family font-size font-stretch ' +
  'font-style font-variant font-weight gap grid grid-area grid-auto-columns grid-auto-flow grid-auto-rows ' +
  'grid-column grid-gap grid-row grid-template grid-template-areas grid-template-columns grid-template-rows ' +
  'height inset isolation justify-content justify-items justify-self left letter-spacing line-break ' +
  'line-height list-style list-style-image list-style-position list-style-type margin margin-bottom ' +
  'margin-left margin-right margin-top mask max-height max-width min-height min-width mix-blend-mode ' +
  'object-fit object-position opacity order outline outline-color outline-offset outline-style ' +
  'outline-width overflow overflow-wrap overflow-x overflow-y padding padding-bottom padding-left ' +
  'padding-right padding-top perspective pointer-events position quotes resize right rotate row-gap scale ' +
  'scroll-behavior scroll-snap-align scroll-snap-type shape-outside tab-size table-layout text-align ' +
  'text-align-last text-decoration text-decoration-color text-decoration-line text-decoration-style ' +
  'text-indent text-overflow text-shadow text-transform text-wrap top touch-action transform ' +
  'transform-origin transform-style transition transition-delay transition-duration transition-property ' +
  'transition-timing-function translate user-select vertical-align visibility white-space width ' +
  'will-change word-break word-spacing word-wrap writing-mode z-index zoom').split(' ');

const SUG_CSS_VAL = {
  display: ('block inline inline-block flex inline-flex grid inline-grid none contents table table-cell ' +
    'list-item').split(' '),
  position: ['static', 'relative', 'absolute', 'fixed', 'sticky'],
  overflow: ['visible', 'hidden', 'scroll', 'auto', 'clip'],
  'overflow-x': ['visible', 'hidden', 'scroll', 'auto'],
  'overflow-y': ['visible', 'hidden', 'scroll', 'auto'],
  'flex-direction': ['row', 'row-reverse', 'column', 'column-reverse'],
  'flex-wrap': ['nowrap', 'wrap', 'wrap-reverse'],
  'justify-content': ['flex-start', 'flex-end', 'center', 'space-between', 'space-around', 'space-evenly'],
  'align-items': ['stretch', 'flex-start', 'flex-end', 'center', 'baseline'],
  'align-self': ['auto', 'stretch', 'flex-start', 'flex-end', 'center', 'baseline'],
  'align-content': ['stretch', 'flex-start', 'flex-end', 'center', 'space-between', 'space-around'],
  'text-align': ['left', 'right', 'center', 'justify', 'start', 'end'],
  'font-weight': ['normal', 'bold', '400', '500', '600', '700', '900'],
  'font-style': ['normal', 'italic', 'oblique'],
  'text-transform': ['none', 'uppercase', 'lowercase', 'capitalize'],
  'text-decoration': ['none', 'underline', 'line-through', 'overline'],
  'white-space': ['normal', 'nowrap', 'pre', 'pre-wrap', 'pre-line'],
  'box-sizing': ['border-box', 'content-box'],
  'object-fit': ['fill', 'contain', 'cover', 'none', 'scale-down'],
  'background-size': ['cover', 'contain', 'auto', '100% 100%'],
  'background-repeat': ['no-repeat', 'repeat', 'repeat-x', 'repeat-y', 'space'],
  'background-position': ['center', 'top', 'bottom', 'left', 'right', 'center center', '50% 50%'],
  'border-style': ['solid', 'dashed', 'dotted', 'none'],
  cursor: ['pointer', 'default', 'text', 'move', 'not-allowed', 'grab', 'wait', 'none'],
  'pointer-events': ['auto', 'none'],
  'user-select': ['none', 'auto', 'text', 'all'],
  visibility: ['visible', 'hidden', 'collapse'],
  'list-style': ['none', 'disc', 'circle', 'square', 'decimal'],
  'list-style-type': ['none', 'disc', 'circle', 'square', 'decimal', 'lower-alpha', 'upper-roman'],
  'transition-timing-function': ['ease', 'ease-in', 'ease-out', 'ease-in-out', 'linear'],
  'animation-timing-function': ['ease', 'ease-in', 'ease-out', 'ease-in-out', 'linear'],
  'transform-origin': ['center', 'top', 'bottom', 'left', 'right'],
  'word-break': ['normal', 'break-all', 'keep-all', 'break-word'],
  'text-overflow': ['ellipsis', 'clip']
};

const SUG_CSS_GENERIC = ['inherit', 'initial', 'unset', 'revert', 'auto', 'none', 'normal', '100%', '0'];

const SUG_JS = ('var let const function return if else for while do switch case default break continue ' +
  'new delete typeof instanceof in of void yield async await import export from as class extends super ' +
  'this try catch finally throw static get set null undefined true false NaN Infinity ' +
  'console document window navigator location history screen localStorage sessionStorage fetch alert ' +
  'confirm prompt setTimeout setInterval clearTimeout clearInterval requestAnimationFrame ' +
  'cancelAnimationFrame queueMicrotask structuredClone encodeURIComponent decodeURIComponent ' +
  'parseInt parseFloat isNaN isFinite Math JSON Object Array String Number Boolean Date RegExp Promise ' +
  'Map Set WeakMap WeakSet Symbol Error TypeError RangeError URL URLSearchParams FormData Blob File ' +
  'FileReader Image Audio Event CustomEvent addEventListener removeEventListener dispatchEvent').split(' ');

const SUG_MEMBER = ('log warn error info debug table dir dirxml time timeEnd group groupEnd assert count ' +
  'trace log getElementById querySelector querySelectorAll createElement createTextNode createDocumentFragment ' +
  'appendChild append prepend insertBefore removeChild remove replaceChildren replaceWith addEventListener ' +
  'removeEventListener dispatchEvent setAttribute getAttribute removeAttribute hasAttribute classList style ' +
  'innerHTML innerText textContent outerHTML value checked dataset children childNodes parentNode ' +
  'parentElement firstChild lastChild nextSibling previousSibling cloneNode contains matches closest focus ' +
  'blur click scrollTo scrollBy scrollIntoView getBoundingClientRect offsetWidth offsetHeight clientWidth ' +
  'clientHeight length push pop shift unshift splice slice concat join map filter reduce reduceRight forEach ' +
  'find findIndex some every sort reverse includes indexOf lastIndexOf flat flatMap fill keys values ' +
  'entries from isArray of stringify parse assign create freeze getOwnPropertyNames getPrototypeOf ' +
  'random floor ceil round max min abs pow sqrt sign trunc PI E then catch finally all allSettled race any ' +
  'resolve reject toFixed toPrecision toString toUpperCase toLowerCase toLocaleUpperCase toLocaleLowerCase ' +
  'trim trimStart trimEnd split replace replaceAll padStart padEnd startsWith endsWith repeat charAt ' +
  'charCodeAt codePointAt substring substr match matchAll search now setItem getItem removeItem clear ' +
  'preventDefault stopPropagation target currentTarget key code clientX clientY pageX pageY type detail ' +
  'json text blob arrayBuffer ok status statusText').split(' ');

const SUG_MD = [
  { n: '# 标题', d: '一级标题' },
  { n: '## 小节', d: '二级标题' },
  { n: '- 列表项', d: '无序列表' },
  { n: '1. 列表项', d: '有序列表' },
  { n: '**加粗**', d: '强调' },
  { n: '`代码`', d: '行内代码' },
  { n: '```js', d: '代码块' },
  { n: '> 引用', d: '引用' },
  { n: '---', d: '分割线' },
  { n: '[文字](链接)', d: '链接' },
  { n: '![说明](图片)', d: '图片' },
  { n: '| 列 | 列 |', d: '表格' }
];

const SUG_JSON = ['true', 'false', 'null'];

/* 取光标前的单词 */
function sugWord(text, pos) {
  const m = text.slice(0, pos).match(/[A-Za-z0-9_$-]*$/);
  return m ? m[0] : '';
}

/* 前缀优先；前缀没命中时才用包含匹配，最多 40 条 */
function sugPick(list, word) {
  const w = String(word || '').toLowerCase();
  const head = [], tail = [];
  for (let i = 0; i < list.length; i++) {
    const it = list[i];
    const n = String(it.n || it);
    if (!w) { head.push(it); }
    else {
      const k = n.toLowerCase();
      if (k.indexOf(w) === 0) head.push(it);
      else if (k.indexOf(w) > 0) tail.push(it);
    }
    if (head.length >= 40) break;
  }
  return head.length ? head.slice(0, 40) : tail.slice(0, 40);
}

/* 判断当前写的是哪一段，返回 { word, list } */
function sugFor(lang, text, pos) {
  const word = sugWord(text, pos);
  const before = text.slice(0, pos);
  const prev = before.slice(-1);
  const head = before.slice(0, before.length - word.length);
  if (word.length < 1 && !/[<{;:@#$\/.\-\n`|>*!\[(]/.test(prev)) return null;

  if (lang === 'html') {
    const lt = before.lastIndexOf('<');
    if (lt <= before.lastIndexOf('>')) return null;
    const seg = before.slice(lt + 1);
    const asVal = seg.match(/([-\w:]+)\s*=\s*["'][^"']*$/);
    if (asVal) {
      const vals = SUG_ATTR_VAL[asVal[1].toLowerCase()] || [];
      return { word: word, list: sugPick(vals, word) };
    }
    if (!/\s/.test(seg)) return { word: word, list: sugPick(SUG_TAG, word) };
    return { word: word, list: sugPick(SUG_ATTR, word) };
  }

  if (lang === 'css') {
    if (/@[-\w]*$/.test(before)) {
      const w2 = '@' + word;
      return { word: w2, list: sugPick(SUG_ATRULE, w2) };
    }
    const cut = Math.max(before.lastIndexOf('{'), before.lastIndexOf('}'), before.lastIndexOf(';'));
    const colon = before.lastIndexOf(':');
    if (colon > cut) {
      const prop = (before.slice(cut + 1, colon).match(/([-\w]+)\s*$/) || [0, ''])[1].toLowerCase();
      const vals = (SUG_CSS_VAL[prop] || []).concat(SUG_CSS_GENERIC);
      return { word: word, list: sugPick(vals, word) };
    }
    if (cut < 0 && before.indexOf('{') < 0 && /^\s*[.\-#a-zA-Z0-9_,: >]*$/.test(before) && !before.trim()) return null;
    return { word: word, list: sugPick(SUG_CSS, word) };
  }

  if (lang === 'js') {
    if (/\.\s*$/.test(head)) return { word: word, list: sugPick(SUG_MEMBER, word) };
    return { word: word, list: sugPick(SUG_JS, word) };
  }

  if (lang === 'json') return { word: word, list: sugPick(SUG_JSON, word) };

  if (lang === 'md') {
    if (/[`*!\[#>|-]/.test(prev) || word.length >= 1) return { word: word, list: sugPick(SUG_MD, word) };
    return null;
  }

  return null;
}

/* ---------- 语法检查（只挑明显错误，给行号做标记） ---------- */
const VOID_TAG = ('area base br col embed hr img input link meta param source track wbr').split(' ');

function lineIndex(code) {
  const starts = [0];
  for (let i = 0; i < code.length; i++) if (code[i] === '\n') starts.push(i + 1);
  return starts;
}

function lineOf(starts, pos) {
  let lo = 0, hi = starts.length - 1;
  while (lo < hi) {
    const mid = (lo + hi + 1) >> 1;
    if (starts[mid] <= pos) lo = mid;
    else hi = mid - 1;
  }
  return lo + 1;
}

function lintHtml(code) {
  const bad = new Set();
  const starts = lineIndex(code);
  const src = code.replace(/<!--[\s\S]*?-->/g, m => m.replace(/[^\n]/g, ' '))
    .replace(/<(script|style|textarea)\b[\s\S]*?<\/\1>/gi, m => m.replace(/[^\n]/g, ' '))
    .replace(/<![^>]*>/g, m => m.replace(/[^\n]/g, ' '));
  const re = /<\/([A-Za-z][\w:.-]*)\s*>|<([A-Za-z][\w:.-]*)((?:"[^"]*"|'[^']*'|[^>])*)>/g;
  const stack = [];
  let last = 0, m;

  /* 标签外面的裸文本：不在任何标签里就是写错位置了，逐行标出来 */
  const markStray = (from, to) => {
    if (stack.length) return;
    const seg = src.slice(from, to);
    if (!seg.trim()) return;
    let at = from;
    for (const ln of seg.split('\n')) {
      const t = ln.replace(/^\s+/, '');
      if (t.length) bad.add(lineOf(starts, at + (ln.length - t.length)));
      at += ln.length + 1;
    }
  };

  while ((m = re.exec(src)) !== null) {
    markStray(last, m.index);
    last = re.lastIndex;
    const line = lineOf(starts, m.index);
    if (m[1]) {
      const name = m[1].toLowerCase();
      if (!stack.length) { bad.add(line); continue; }
      if (stack[stack.length - 1].n === name) stack.pop();
      else {
        const at = stack.map(x => x.n).lastIndexOf(name);
        if (at < 0) { bad.add(line); }
        else {
          for (let k = at + 1; k < stack.length; k++) bad.add(stack[k].l);
          stack.length = at;
        }
      }
    } else {
      const attrs = m[3] || '';
      const dq = (attrs.match(/"/g) || []).length;
      const sq = (attrs.match(/'/g) || []).length;
      if (dq % 2 || sq % 2) bad.add(line);
      const name = m[2].toLowerCase();
      if (VOID_TAG.indexOf(name) >= 0) continue;
      if (/\/\s*$/.test(attrs)) continue;
      stack.push({ n: name, l: line });
    }
  }
  markStray(last, src.length);
  for (const s of stack) bad.add(s.l);
  return bad;
}

function lintCss(code) {
  const bad = new Set();
  const starts = lineIndex(code);
  let i = 0, stack = [];
  let segStart = 0;          // 当前声明段的起点
  const n = code.length;

  /* 检查一段里是不是少了冒号（例如 “color red”） */
  const checkDecl = (from, to) => {
    const seg = code.slice(from, to);
    if (!seg.trim()) return;
    if (seg.trim().charAt(0) === '@') return;
    if (seg.indexOf(':') >= 0) return;
    if (/[{}]/.test(seg)) return;
    const lead = seg.length - seg.replace(/^\s+/, '').length;
    bad.add(lineOf(starts, from + lead));
  };

  while (i < n) {
    const c = code[i];
    if (c === '/' && code[i + 1] === '*') {
      const end = code.indexOf('*/', i + 2);
      if (end < 0) { bad.add(lineOf(starts, i)); break; }
      i = end + 2;
      continue;
    }
    if (c === '"' || c === "'") {
      const q = c;
      let j = i + 1;
      while (j < n && code[j] !== q) {
        if (code[j] === '\\') j++;
        if (code[j] === '\n') break;
        j++;
      }
      if (code[j] !== q) bad.add(lineOf(starts, i));
      i = j + 1;
      continue;
    }
    if (c === '{') {
      stack.push(lineOf(starts, i));
      segStart = i + 1;
    } else if (c === '}') {
      if (!stack.length) bad.add(lineOf(starts, i));
      else { checkDecl(segStart, i); stack.pop(); }
      segStart = i + 1;
    } else if (c === ';' && stack.length) {
      checkDecl(segStart, i);
      segStart = i + 1;
    }
    i++;
  }
  for (const l of stack) bad.add(l);
  return bad;
}

function lintJs(code) {
  const bad = new Set();
  const starts = lineIndex(code);
  const pairs = { ')': '(', ']': '[', '}': '{' };
  const stack = [];
  const n = code.length;
  let i = 0;
  while (i < n) {
    const c = code[i];
    if (c === '/' && code[i + 1] === '/') {
      const end = code.indexOf('\n', i);
      i = end < 0 ? n : end;
      continue;
    }
    if (c === '/' && code[i + 1] === '*') {
      const end = code.indexOf('*/', i + 2);
      if (end < 0) { bad.add(lineOf(starts, i)); break; }
      i = end + 2;
      continue;
    }
    if (c === '"' || c === "'" || c === '`') {
      const q = c;
      const line0 = lineOf(starts, i);
      let j = i + 1, closed = false;
      while (j < n) {
        if (code[j] === '\\') { j += 2; continue; }
        if (code[j] === q) { closed = true; break; }
        if (q !== '`' && code[j] === '\n') break;
        j++;
      }
      if (!closed) { bad.add(line0); i = j; continue; }
      i = j + 1;
      continue;
    }
    if (c === '(' || c === '[' || c === '{') stack.push({ c: c, l: lineOf(starts, i) });
    else if (c === ')' || c === ']' || c === '}') {
      const want = pairs[c];
      if (!stack.length) bad.add(lineOf(starts, i));
      else if (stack[stack.length - 1].c !== want) { bad.add(lineOf(starts, i)); stack.pop(); }
      else stack.pop();
    }
    i++;
  }
  for (const s of stack) bad.add(s.l);
  return bad;
}

function lintJson(code) {
  const bad = new Set();
  if (!code.trim()) return bad;
  try {
    JSON.parse(code);
  } catch (e) {
    const msg = String(e && e.message || '');
    const m = msg.match(/position (\d+)/);
    if (m) bad.add(lineOf(lineIndex(code), parseInt(m[1], 10)));
    else bad.add(1);
  }
  return bad;
}

function lint(code, lang) {
  try {
    if (lang === 'html') return lintHtml(code);
    if (lang === 'css') return lintCss(code);
    if (lang === 'js') return lintJs(code);
    if (lang === 'json') return lintJson(code);
  } catch (e) { /* 检查器自己出错就当没有错误 */ }
  return new Set();
}

/* ---------- 编辑器 ---------- */
function renderEditor(id, path) {
  const text = wy.read(id, path) || '';
  const lang = langOf(path);
  app.innerHTML = `<div class="editor">
      <div class="bar">
        <button class="icon-btn" data-act="back" style="margin-right:0">${ICON.back}</button>
        <span class="name">${esc(path)}</span>
        <button class="icon-btn" data-act="find" style="margin-right:0">${ICON.search}</button>
        <button class="text-btn" data-act="format">格式化</button>
        <button class="btn btn-primary btn-sm" data-act="save">保存</button>
      </div>
      <div class="findbar hidden">
        <input id="findIn" placeholder="查找">
        <input id="repIn" placeholder="替换为">
        <button class="btn btn-ghost btn-sm" data-act="replaceAll">替换全部</button>
      </div>
      <div class="body">
        <div class="gutter" id="gutter"></div>
        <div class="codewrap">
          <pre class="hl" id="hl"><code id="hlcode"></code></pre>
          <textarea class="code" id="code" spellcheck="false" autocapitalize="off"
            autocomplete="off" autocorrect="off" wrap="off"></textarea>
        </div>
      </div>
    </div>`;

  const ta = document.getElementById('code');
  const hl = document.getElementById('hl');
  const hlcode = document.getElementById('hlcode');
  const gutter = document.getElementById('gutter');
  ta.value = text;

  const caretLine = () => {
    const upto = ta.value.slice(0, ta.selectionStart);
    return upto.split('\n').length;
  };

  function paint() {
    hlcode.innerHTML = highlight(ta.value, lang) + '\n';
    const lines = ta.value.split('\n').length;
    const cur = caretLine();
    const errs = lint(ta.value, lang);
    let g = '';
    for (let i = 1; i <= lines; i++) {
      const cls = (i === cur ? ' class="on' + (errs.has(i) ? ' err' : '') + '"' : (errs.has(i) ? ' class="err"' : ''));
      g += '<div data-line="' + i + '"' + cls + '><b class="bang">' + (errs.has(i) ? '!' : '') + '</b>' + i + '</div>';
    }
    gutter.innerHTML = g;
    syncScroll();
  }
  function syncScroll() {
    hl.scrollTop = ta.scrollTop;
    hl.scrollLeft = ta.scrollLeft;
    gutter.scrollTop = ta.scrollTop;
  }

  /* 点行号（含错误感叹号）跳到那一行 */
  function gotoLine(n) {
    const lines = ta.value.split('\n');
    if (n < 1 || n > lines.length) return;
    let off = 0;
    for (let i = 0; i < n - 1; i++) off += lines[i].length + 1;
    hideAc();
    ta.focus();
    ta.selectionStart = ta.selectionEnd = off;
    const top = (n - 1) * 20 - 80;
    ta.scrollTop = Math.max(0, top);
    syncScroll();
    paint();
  }

  gutter.addEventListener('click', ev => {
    const cell = ev.target.closest('[data-line]');
    if (!cell) return;
    gotoLine(parseInt(cell.dataset.line, 10) || 0);
  });

  /* ----- 语法提示浮层 ----- */
  const ace = document.createElement('div');
  ace.className = 'ac hidden';
  ace.id = 'ac';
  document.querySelector('.editor').appendChild(ace);
  let acWord = '';
  let acOn = false;
  let MC = null;

  function charW(s) {
    if (!MC) {
      MC = document.createElement('canvas').getContext('2d');
      MC.font = '13px ui-monospace,Menlo,Consolas,monospace';
    }
    return MC.measureText(s).width;
  }

  function caretPoint() {
    const before = ta.value.slice(0, ta.selectionStart);
    const cut = before.lastIndexOf('\n');
    const row = before.split('\n').length - 1;
    const lineText = before.slice(cut + 1);
    const r = ta.getBoundingClientRect();
    return {
      x: r.left + 16 + charW(lineText) - ta.scrollLeft,
      y: r.top + 12 + (row + 1) * 20 - ta.scrollTop
    };
  }

  function hideAc() {
    if (!acOn) return;
    acOn = false;
    acWord = '';
    ace.classList.add('hidden');
  }

  function updateAc() {
    if (ta.selectionStart !== ta.selectionEnd) { hideAc(); return; }
    const cur = sugFor(lang, ta.value, ta.selectionStart);
    if (!cur || !cur.list || !cur.list.length) { hideAc(); return; }
    const kw = String(cur.word || '').toLowerCase();
    const items = cur.list.filter(it => String(it.n || it).toLowerCase() !== kw);
    if (!items.length) { hideAc(); return; }
    acWord = cur.word || '';
    ace.innerHTML = items.map(it => {
      const n = String(it.n || it), d = it.d || '';
      return '<button class="aci" data-n="' + esc(n) + '">' + esc(n) +
        (d ? '<span class="d">' + esc(d) + '</span>' : '') + '</button>';
    }).join('');
    ace.classList.remove('hidden');
    acOn = true;
    const p = caretPoint();
    const w = ace.offsetWidth, h = ace.offsetHeight;
    let x = Math.min(p.x, window.innerWidth - w - 8);
    if (x < 8) x = 8;
    let y = p.y + 4;
    if (y + h > window.innerHeight - 12) y = Math.max(60, p.y - 20 - h - 4);
    ace.style.left = x + 'px';
    ace.style.top = y + 'px';
  }

  function applyAc(name) {
    const s = ta.selectionStart;
    const w = acWord || '';
    const from = Math.max(0, s - w.length);
    ta.value = ta.value.slice(0, from) + name + ta.value.slice(s);
    const pos = from + name.length;
    ta.selectionStart = ta.selectionEnd = pos;
    hideAc();
    paint();
    ta.focus();
  }

  ace.addEventListener('pointerdown', ev => {
    const b = ev.target.closest('[data-n]');
    if (!b) return;
    ev.preventDefault();
    applyAc(b.dataset.n);
  }, { passive: false });

  paint();
  ta.addEventListener('input', () => { paint(); updateAc(); });
  ta.addEventListener('scroll', () => { syncScroll(); hideAc(); });
  ta.addEventListener('click', () => { paint(); updateAc(); });
  ta.addEventListener('blur', hideAc);
  ta.addEventListener('keyup', e => {
    if (['Enter', 'Backspace', 'Delete', 'ArrowUp', 'ArrowDown'].indexOf(e.key) >= 0) { paint(); updateAc(); }
  });
  ta.addEventListener('keydown', e => {
    const s = ta.selectionStart, en = ta.selectionEnd;
    if (e.key === 'Tab') {
      e.preventDefault();
      ta.value = ta.value.slice(0, s) + '  ' + ta.value.slice(en);
      ta.selectionStart = ta.selectionEnd = s + 2;
      hideAc();
      paint();
      return;
    }
    if (e.key === 'Enter') {
      const lineStart = ta.value.lastIndexOf('\n', s - 1) + 1;
      const m = ta.value.slice(lineStart, s).match(/^[ \t]*/);
      const indent = m ? m[0] : '';
      const prev = ta.value.slice(s - 1, s);
      const next = ta.value.slice(en, en + 1);
      const extra = /[{\[(<]/.test(prev) ? '  ' : '';
      if (extra && /[}\])>]/.test(next)) {
        return;
      }
      e.preventDefault();
      const ins = '\n' + indent + extra;
      ta.value = ta.value.slice(0, s) + ins + ta.value.slice(en);
      ta.selectionStart = ta.selectionEnd = s + ins.length;
      hideAc();
      paint();
    }
  });

  S.editor = { id: id, path: path, ta: ta, paint: paint, lang: lang };
}

/* 重新高亮整篇（格式化后调用） */
function refreshEditor() {
  if (S.editor && S.editor.paint) S.editor.paint();
}

/* ---------- 发布 ---------- */
function renderPublish(id) {
  const p = S.proj;
  app.innerHTML = `<div class="wrap">
      ${topBar('发布', { back: true })}
      <div class="group" style="margin-top:8px">
        <div class="kv"><span class="k">名称</span><span class="v">${esc(p.name)}</span></div>
        <div class="kv"><span class="k">包名</span><span class="v">${esc(p.pkg)}</span></div>
        <div class="kv"><span class="k">版本</span><span class="v">${esc(p.versionName)}${p.versionCode ? ' · ' + p.versionCode : ''}</span></div>
        <div class="kv"><span class="k">文件</span><span class="v">${p.fileCount || 0} 个</span></div>
        <div class="kv"><span class="k">权限</span><span class="v">${(p.perms || []).length} 项</span></div>
      </div>
      <div class="btn-row">
        <button class="btn btn-primary" data-act="build">生成安装包</button>
      </div>
      <div class="result hidden" id="result"></div>
    </div>`;
}

/* ---------- 事件 ---------- */
app.addEventListener('click', e => {
  const el = e.target.closest('[data-act]');
  if (!el) return;
  const act = el.dataset.act;
  const id = (S.proj && S.proj.id) || (parts()[1] || '');

  if (act === 'back') { history.back(); return; }
  if (act === 'new') { go('/new'); return; }
  if (act === 'open') { go('/p/' + el.dataset.id); return; }

  if (act === 'pickOn') { S.pick = { ids: [] }; renderList(); return; }
  if (act === 'pickOff') { S.pick = null; renderList(); return; }
  if (act === 'pickRow') {
    if (!S.pick) return;
    const i = S.pick.ids.indexOf(el.dataset.id);
    if (i >= 0) S.pick.ids.splice(i, 1);
    else S.pick.ids.push(el.dataset.id);
    renderList();
    return;
  }
  if (act === 'pickDel') {
    const ids = (S.pick ? S.pick.ids : []).slice();
    if (!ids.length) return;
    askPurge(ids.length).then(ok => {
      if (!ok) return;
      ids.forEach(pid => { try { wy.remove(pid); } catch (err) { } });
      S.pick = null;
      refresh();
      renderList();
      toast('已删除 ' + ids.length + ' 个项目');
    });
    return;
  }

  if (act === 'pickIcon') {
    const t = newToken(null, data => {
      S.draft.icon = data.icon || '';
      const box = document.getElementById('iconBox');
      if (box && S.draft.icon) box.innerHTML = `<img src="${S.draft.icon}">`;
      if (S.draft.id) renderProject(S.draft.id);
    }, msg => toast(msg || '没有选择图标'));
    wy.chooseIcon(S.draft.id || '', t);
    return;
  }

  if (act === 'saveForm') {
    const name = (document.getElementById('f-name').value || '').trim();
    if (!name) { toast('请填写软件名称'); return; }
    const body = {
      name: name,
      pkg: (document.getElementById('f-pkg').value || '').trim(),
      versionName: (document.getElementById('f-ver').value || '1.0.0').trim(),
      versionCode: parseInt(document.getElementById('f-code').value || '0', 10) || 0,
      developer: (document.getElementById('f-dev').value || '').trim(),
      perms: Array.from(S.draft.perms)
    };
    if (S.draft.id) {
      body.id = S.draft.id;
      wy.update(JSON.stringify(body));
      toast('已保存');
      go('/p/' + S.draft.id);
    } else {
      const r = JSON.parse(wy.create(JSON.stringify(body)) || '{}');
      if (r.ok) {
        go('/p/' + r.id);
      } else {
        toast(r.msg || '创建失败');
      }
    }
    return;
  }

  if (act === 'code') { go('/p/' + id + '/code'); return; }
  if (act === 'preview') { wy.preview(id); return; }
  if (act === 'publish') { go('/p/' + id + '/publish'); return; }
  if (act === 'info') { go('/p/' + id + '/info'); return; }
  if (act === 'del') {
    askConfirm('删除这个项目及其文件').then(ok => {
      if (!ok) return;
      wy.remove(id);
      go('/');
    });
    return;
  }

  if (act === 'openFile') {
    go('/p/' + id + '/edit/' + el.dataset.path);
    return;
  }

  if (act === 'add') { addSheet(id); return; }
  if (act === 'find') {
    const bar = document.querySelector('.findbar');
    bar.classList.toggle('hidden');
    if (!bar.classList.contains('hidden')) document.getElementById('findIn').focus();
    return;
  }
  if (act === 'save') { saveEditor(); return; }
  if (act === 'format') {
    const ed = S.editor;
    if (!ed) return;
    const out = formatCode(ed.ta.value, ed.lang);
    if (out == null) { toast('这个文件暂时不能格式化'); return; }
    if (out === ed.ta.value) { toast('已经是整齐的'); return; }
    ed.ta.value = out;
    ed.ta.selectionStart = ed.ta.selectionEnd = 0;
    ed.ta.scrollTop = 0;
    ed.paint();
    toast('已格式化');
    return;
  }
  if (act === 'replaceAll') {
    const ed = S.editor;
    const a = document.getElementById('findIn').value;
    const b = document.getElementById('repIn').value;
    if (!a) return;
    ed.ta.value = ed.ta.value.split(a).join(b);
    ed.ta.dispatchEvent(new Event('input'));
    toast('已替换');
    return;
  }
  if (act === 'build') { build(id); return; }
  if (act === 'install') { wy.actOnApk(el.dataset.path, 'install'); return; }
  if (act === 'share') { wy.actOnApk(el.dataset.path, 'share'); return; }
  if (act === 'folder') { wy.actOnApk(el.dataset.path, 'folder'); return; }
});

app.addEventListener('click', e => {
  const row = e.target.closest('[data-perm]');
  if (!row) return;
  const key = row.dataset.perm;
  const sw = row.querySelector('.switch');
  if (sw.classList.contains('locked')) return;
  if (S.draft.perms.has(key)) S.draft.perms.delete(key);
  else S.draft.perms.add(key);
  sw.classList.toggle('on');
});

/* 长按删除文件 */
let pressTimer = null;
app.addEventListener('touchstart', e => {
  const row = e.target.closest('[data-act="openFile"]');
  if (!row) return;
  pressTimer = setTimeout(() => {
    const path = decodeURIComponent(row.dataset.path);
    askConfirm('删除 ' + path).then(ok => {
      if (!ok) return;
      wy.rmpath(S.proj.id, path);
      renderCode(S.proj.id);
    });
  }, 600);
}, { passive: true });
app.addEventListener('touchend', () => clearTimeout(pressTimer));
app.addEventListener('touchmove', () => clearTimeout(pressTimer));

function saveEditor() {
  const ed = S.editor;
  if (!ed) return;
  wy.write(ed.id, ed.path, ed.ta.value);
  toast('已保存');
}

/* 上传方式选择 */
function addSheet(id) {
  const mask = document.createElement('div');
  mask.className = 'mask';
  mask.innerHTML = `<div class="sheet">
      <div class="sheet-title">添加文件</div>
      <button class="row" data-mode="files"><span class="grow"><span class="t">上传文件</span></span></button>
      <button class="row" data-mode="folder"><span class="grow"><span class="t">上传文件夹</span></span></button>
      <button class="row" data-mode="zip"><span class="grow"><span class="t">上传压缩包</span></span></button>
      <button class="row" data-mode="text"><span class="grow"><span class="t">新建网页</span></span></button>
    </div>`;
  mask.addEventListener('click', ev => {
    if (ev.target === mask) { mask.remove(); return; }
    const btn = ev.target.closest('[data-mode]');
    if (!btn) return;
    const mode = btn.dataset.mode;
    mask.remove();
    if (mode === 'text') {
      askInput('新建网页', 'index.html', '文件名').then(name => {
        if (!name) return;
        wy.mkfile(id, name);
        renderCode(id);
      });
      return;
    }
    const box = progressBox(mode === 'folder' ? '正在读取文件夹' : mode === 'zip' ? '正在解析压缩包' : '正在复制文件');
    const t = newToken(
      (pct, label) => box.set(pct, label),
      data => {
        box.close();
        let msg = '已添加 ' + (data.added || 0) + ' 个文件';
        if (data.rejected && data.rejected.length) msg += '，忽略 ' + data.rejected.length + ' 个';
        toast(msg);
        renderCode(id);
      },
      msg => { box.close(); toast(msg || '导入失败'); }
    );
    wy.addFiles(id, t, mode);
  });
  document.body.appendChild(mask);
}

/* 生成安装包 */
function build(id) {
  const box = progressBox('正在打包');
  const t = newToken(
    (pct, label) => box.set(pct, label),
    data => {
      box.close();
      const r = document.getElementById('result');
      r.classList.remove('hidden');
      r.innerHTML = `<div class="kv"><span class="k">位置</span><span class="v">下载目录</span></div>
        <div class="kv"><span class="k">文件</span><span class="v">${esc(data.name || '')}</span></div>
        <div class="kv"><span class="k">大小</span><span class="v">${fmtSize(data.size)}</span></div>
        <div class="btn-row">
          <button class="btn btn-primary" data-act="install" data-path="${esc(data.path || '')}">安装</button>
          <button class="btn btn-ghost" data-act="share" data-path="${esc(data.path || '')}">分享</button>
        </div>
        <div class="btn-row">
          <button class="btn btn-ghost" data-act="folder" data-path="${esc(data.path || '')}">打开所在目录</button>
        </div>`;
    },
    msg => { box.close(); toast(msg || '打包失败'); }
  );
  wy.publish(id, t);
}

/* 启动 */
refresh();
if (!location.hash) location.hash = '/';
render();