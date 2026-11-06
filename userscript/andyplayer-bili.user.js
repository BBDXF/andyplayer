// ==UserScript==
// @name         AndyPlayer Bili
// @namespace    https://github.com/BBDXF/andyplayer
// @version      0.1.4
// @description  访问 https://www.bilibili.com/andyplayer 打开极简 B 站音频播放器
// @match        https://www.bilibili.com/andyplayer*
// @run-at       document-start
// @grant        GM_setValue
// @grant        GM_getValue
// @noframes
// ==/UserScript==
'use strict';

/* ================= 纯函数（可在 node 中测试） ================= */
const MIXIN_TAB = [46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13,37,48,7,16,24,55,40,61,26,17,0,1,60,51,30,4,22,25,54,21,56,59,6,63,57,62,11,36,20,34,44,52];

function md5(text) {
  const data = unescape(encodeURIComponent(String(text))), length = data.length;
  const padded = (((length + 8) >>> 6) + 1) * 16, w = [];
  let i, j;
  for (i = 0; i < padded; i++) w[i] = 0;
  for (i = 0; i < length; i++) w[i >>> 2] |= data.charCodeAt(i) << ((i % 4) * 8);
  w[length >>> 2] |= 128 << ((length % 4) * 8);
  w[padded - 2] = (length * 8) | 0; w[padded - 1] = Math.floor(length / 536870912);
  const st = [0x67452301, -0x10325477, -0x67452302, 0x10325476];
  const sh = [[7,12,17,22],[5,9,14,20],[4,11,16,23],[6,10,15,21]];
  for (i = 0; i < w.length; i += 16) {
    let [a, b, c, d] = st;
    for (j = 0; j < 64; j++) {
      let f, g; const r = j >>> 4;
      if (r === 0) { f = (b & c) | (~b & d); g = j; }
      else if (r === 1) { f = (d & b) | (~d & c); g = (5 * j + 1) % 16; }
      else if (r === 2) { f = b ^ c ^ d; g = (3 * j + 5) % 16; }
      else { f = c ^ (b | ~d); g = (7 * j) % 16; }
      const sum = (a + f + w[i + g] + (Math.floor(Math.abs(Math.sin(j + 1)) * 4294967296) | 0)) | 0;
      const s = sh[r][j % 4], rot = (sum << s) | (sum >>> (32 - s));
      a = d; d = c; c = b; b = (b + rot) | 0;
    }
    st[0] = (st[0] + a) | 0; st[1] = (st[1] + b) | 0; st[2] = (st[2] + c) | 0; st[3] = (st[3] + d) | 0;
  }
  let out = '';
  for (i = 0; i < 4; i++) for (j = 0; j < 4; j++) out += ('0' + ((st[i] >>> (j * 8)) & 255).toString(16)).slice(-2);
  return out;
}
function mixinKey(img, sub) {
  const key = img + sub; let r = '';
  for (const n of MIXIN_TAB) r += key.charAt(n);
  return r.slice(0, 32);
}
function wbiSign(params, img, sub, now) {
  const p = {};
  for (const k of Object.keys(params)) if (k !== 'w_rid' && k !== 'wts') p[k] = params[k];
  p.wts = now === undefined ? Math.floor(Date.now() / 1000) : now;
  const q = Object.keys(p).sort().map(k => encodeURIComponent(k) + '=' + encodeURIComponent(String(p[k]).replace(/[!'()*]/g, ''))).join('&');
  return q + '&w_rid=' + md5(q + mixinKey(img, sub));
}
function plainQuery(params) {
  return Object.keys(params).map(k => encodeURIComponent(k) + '=' + encodeURIComponent(params[k])).join('&');
}
function cleanText(t) {
  return String(t || '').replace(/<[^>]*>/g, '').replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>');
}
function fixPic(p) { p = String(p || ''); return p.indexOf('//') === 0 ? 'https:' + p : p.replace(/^http:/, 'https:'); }
function parseDur(v) {
  if (typeof v === 'string' && /^\d+(:\d+)+$/.test(v)) return v.split(':').reduce((t, x) => t * 60 + Number(x), 0);
  return Number(v) || 0;
}
function fmtTime(s) {
  s = Math.max(0, Math.floor(s || 0));
  const m = Math.floor(s / 60), ss = String(s % 60).padStart(2, '0');
  return m >= 60 ? Math.floor(m / 60) + ':' + String(m % 60).padStart(2, '0') + ':' + ss : m + ':' + ss;
}
function fmtCount(n) { n = Number(n) || 0; return n >= 1e4 ? (n / 1e4).toFixed(1) + '万' : String(n); }
function normalizeResult(v) {
  return { bvid: v.bvid, title: cleanText(v.title), up: cleanText(v.author), pic: fixPic(v.pic), duration: parseDur(v.duration), play: Number(v.play) || 0 };
}
// 排行榜/热门接口的视频对象（owner、stat 字段）
function normalizeArchive(v) {
  return { bvid: v.bvid, title: cleanText(v.title), up: cleanText(v.owner && v.owner.name), pic: fixPic(v.pic), duration: Number(v.duration) || 0, play: Number(v.stat && v.stat.view) || 0 };
}
function pickAudio(data) {
  const d = data && data.dash;
  if (d) {
    const list = [].concat(d.audio || [], (d.flac && d.flac.audio) || [], (d.dolby && d.dolby.audio) || []).filter(Boolean);
    if (list.length) {
      const best = list.reduce((a, b) => ((b.bandwidth || 0) > (a.bandwidth || 0) ? b : a));
      const url = best.baseUrl || best.base_url || (best.backupUrl || best.backup_url || [])[0];
      if (url) return url;
    }
  }
  const du = data && data.durl && data.durl[0];
  return du ? du.url : '';
}
function friendlyError(e) {
  if (e && e.status === 412) return 'B 站风控拦截（412）：请先正常打开一次 bilibili.com 首页（最好登录），再回来重试';
  if (e && e.code === -101) return '未登录：可播放普通音质，登录 B 站后可获得更高音质';
  return (e && e.message) || '请求失败';
}

if (typeof module !== 'undefined') {
  module.exports = { md5, mixinKey, wbiSign, normalizeResult, normalizeArchive, pickAudio, cleanText, fixPic, fmtTime, parseDur };
}

/* ================= 浏览器端 ================= */
if (typeof window !== 'undefined' && typeof document !== 'undefined' && typeof module === 'undefined') boot();

// 用解析好的新 <html> 替换整个文档根节点（同步生效，不依赖 document.write）
function mountPage(inner) {
  const doc = new DOMParser().parseFromString('<!doctype html><html lang="zh-CN">' + inner + '</html>', 'text/html');
  const root = document.adoptNode(doc.documentElement);
  if (document.documentElement) document.replaceChild(root, document.documentElement);
  else document.appendChild(root);
  // 若原页面解析器仍在运行，移除它后续插入的节点
  const mo = new MutationObserver(() => {
    if (document.documentElement !== root) { document.documentElement && document.documentElement.remove(); document.appendChild(root); }
  });
  mo.observe(document, { childList: true });
  addEventListener('load', () => mo.disconnect(), { once: true });
}

function boot() {
  // 注意：不能调用 window.stop()，在 document-start 调用会让 Chrome 永远不渲染页面
  try { bootInner(); } catch (e) {
    console.error('[AndyPlayer] 启动失败', e);
    try { document.body && (document.body.textContent = 'AndyPlayer 启动失败：' + e); } catch (_) {}
  }
}

function bootInner() {

  // ---- 存储 ----
  const store = {
    get(k, d) {
      try {
        const raw = typeof GM_getValue === 'function' ? GM_getValue('ap_' + k, null) : localStorage.getItem('ap_' + k);
        return raw == null ? d : JSON.parse(raw);
      } catch (e) { return d; }
    },
    set(k, v) {
      const raw = JSON.stringify(v);
      try { typeof GM_setValue === 'function' ? GM_setValue('ap_' + k, raw) : localStorage.setItem('ap_' + k, raw); } catch (e) {}
    },
  };

  // ---- API（串行 + 最小间隔 300ms） ----
  let chain = Promise.resolve(), lastAt = 0;
  function throttled(fn) {
    const run = chain.then(async () => {
      const wait = lastAt + 300 - Date.now();
      if (wait > 0) await new Promise(r => setTimeout(r, wait));
      try { return await fn(); } finally { lastAt = Date.now(); }
    });
    chain = run.catch(() => {});
    return run;
  }
  async function rawGet(path, query) {
    const res = await fetch('https://api.bilibili.com' + path + '?' + query, { credentials: 'include' });
    if (res.status !== 200) { const e = new Error('HTTP ' + res.status); e.status = res.status; throw e; }
    const j = await res.json();
    if (j.code !== 0) {
      const e = new Error('B站 ' + j.code + '：' + (j.message || j.msg || '请求失败'));
      e.code = j.code; e.risk = j.code === -352 || j.code === -403; e.data = j.data; throw e;
    }
    return j.data;
  }
  const stem = u => String(u).split('?')[0].split('/').pop().split('.')[0];
  let nav = null;
  async function loadNav() {
    let data;
    try { data = await rawGet('/x/web-interface/nav', ''); }
    catch (e) { if (e.code === -101 && e.data && e.data.wbi_img) data = e.data; else throw e; }
    nav = data;
    const k = { img: stem(data.wbi_img.img_url), sub: stem(data.wbi_img.sub_url), time: Date.now() };
    store.set('wbi', k);
    return k;
  }
  async function getWbi(force) {
    const k = store.get('wbi', null);
    if (!force && k && k.img && k.sub && Date.now() - k.time < 12 * 3600e3) return k;
    return throttled(loadNav);
  }
  function api(path, params, signed) {
    return throttled(async () => {
      const once = async force => {
        const query = signed ? (k => wbiSign(params, k.img, k.sub))(await (force ? loadNav() : getWbiInner())) : plainQuery(params);
        return rawGet(path, query);
      };
      try { return await once(false); }
      catch (e) { if (!e.risk || !signed) throw e; return once(true); }
    });
  }
  // 在 throttled 内部使用，不再次排队
  async function getWbiInner() {
    const k = store.get('wbi', null);
    if (k && k.img && k.sub && Date.now() - k.time < 12 * 3600e3) return k;
    return loadNav();
  }
  const search = (keyword, page) => api('/x/web-interface/wbi/search/type', { search_type: 'video', keyword, page }, true)
    .then(d => ({ items: (d.result || []).map(normalizeResult), more: page < (d.numPages || 1) }));
  // 推荐：音乐区排行（一次性列表），全站热门（分页）
  async function rankMusic() {
    let list;
    try { list = (await api('/x/web-interface/ranking/v2', { rid: 1003, type: 'all' }, false)).list; }
    catch (e) { list = (await api('/x/web-interface/ranking/v2', { rid: 3, type: 'all' }, false)).list; }
    return { items: (list || []).map(normalizeArchive), more: false };
  }
  const popular = page => api('/x/web-interface/popular', { pn: page, ps: 20 }, false)
    .then(d => ({ items: (d.list || []).map(normalizeArchive), more: !d.no_more }));
  const view = bvid => api('/x/web-interface/view', { bvid }, false);
  const playurl = (bvid, cid) => api('/x/player/wbi/playurl', { bvid, cid, fnval: 16, fnver: 0, fourk: 1 }, true);

  // ---- 页面骨架 ----
  mountPage(`<head><meta charset="utf-8"><title>AndyPlayer · Bili</title>
<meta name="viewport" content="width=device-width,initial-scale=1"><style>
*{box-sizing:border-box}html,body{margin:0;height:100%}
body{background:#0d0d10;color:#e8e8ee;font:14px/1.4 system-ui,-apple-system,"Segoe UI","PingFang SC","Microsoft YaHei",sans-serif;display:flex;flex-direction:column;overflow:hidden}
button{font:inherit;color:inherit;background:#1d1d24;border:1px solid #2b2b35;border-radius:6px;padding:5px 10px;cursor:pointer}
button:hover{border-color:#ff5c7a;color:#ff5c7a}button.pri{background:#ff5c7a;border-color:#ff5c7a;color:#fff}
input{font:inherit;color:inherit;background:#16161b;border:1px solid #2b2b35;border-radius:6px;padding:6px 10px;outline:none}input:focus{border-color:#ff5c7a}
header{display:flex;gap:12px;align-items:center;padding:10px 16px;background:#131318;border-bottom:1px solid #22222a;flex-wrap:wrap}
.logo{font-weight:700;color:#ff5c7a;font-size:18px;cursor:pointer}.tabs{display:flex;gap:8px;padding:4px 0 8px}#q{flex:1;min-width:140px;max-width:480px}#login{margin-left:auto;color:#9a9aa8;font-size:12px}
#hist{padding:4px 16px;display:flex;gap:6px;flex-wrap:wrap}#hist button{font-size:12px;padding:2px 8px;border-radius:99px}
main{flex:1;display:flex;min-height:0}#res{flex:1;overflow:auto;padding:8px 16px}
#queue{width:320px;overflow:auto;background:#101014;border-left:1px solid #22222a;padding:8px}
.row{display:flex;gap:10px;align-items:center;padding:6px;border-radius:8px}.row:hover{background:#18181e}.row.cur{background:#2a1820;color:#ff5c7a}
.row img{width:80px;height:50px;object-fit:cover;border-radius:4px;background:#222;flex:none}.info{flex:1;min-width:0;cursor:pointer}
.t{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.m{color:#8a8a98;font-size:12px}
.parts{margin:0 0 6px 40px;border-left:2px solid #ff5c7a;padding-left:8px}.parts .row{padding:3px 6px}
.msg{padding:8px 16px;color:#ff9db0;font-size:13px}.more{display:block;margin:10px auto}
footer{display:flex;gap:14px;align-items:center;padding:8px 16px;background:#131318;border-top:1px solid #22222a;flex-wrap:wrap}
#bc{width:44px;height:44px;border-radius:4px;object-fit:cover;background:#222}#bt{width:180px;min-width:100px}
#seek{flex:1;min-width:140px;display:flex;align-items:center;gap:8px}#seek input,#vol{padding:0;accent-color:#ff5c7a}#seek input{flex:1}
#qtoggle{display:none}
@media(max-width:760px){#queue{position:fixed;right:0;top:0;bottom:0;width:80%;transform:translateX(100%);transition:.2s;z-index:5}#queue.open{transform:none}#qtoggle{display:inline-block}}
</style></head><body>
<header><span class="logo">AndyPlayer</span><input id="q" placeholder="搜索 B 站视频音频…"><button id="go" class="pri">搜索</button><span id="login">检查登录…</span></header>
<div id="hist"></div><div id="msg" class="msg" hidden></div>
<main><div id="res"></div><aside id="queue"></aside></main>
<footer><img id="bc" alt=""><div id="bt" class="t">未播放</div>
<span><button id="prev">⏮</button> <button id="pp" class="pri">▶</button> <button id="next">⏭</button></span>
<div id="seek"><span id="tc">0:00</span><input id="sk" type="range" min="0" max="1000" value="0"><span id="td">0:00</span></div>
<input id="vol" type="range" min="0" max="100" title="音量"><button id="mode"></button><button id="qtoggle">队列</button></footer>
<audio id="au"></audio></body>`);
  const $ = id => document.getElementById(id);
  // 安全构建节点：文本一律走 textContent
  function h(tag, props, ...kids) {
    const n = document.createElement(tag);
    for (const k in props || {}) {
      if (k === 'on') for (const ev in props.on) n.addEventListener(ev, props.on[ev]);
      else if (k === 'class') n.className = props[k];
      else if (k === 'src') { if (/^https?:/.test(props[k])) n.src = props[k]; }
      else n.setAttribute(k, props[k]);
    }
    for (const c of kids) if (c != null) n.append(c);
    return n;
  }
  function say(t) { $('msg').hidden = !t; $('msg').textContent = t || ''; }

  // ---- 状态 ----
  const MODES = ['列表循环', '单曲循环', '随机'];
  let queue = store.get('queue', []), idx = store.get('idx', -1), mode = store.get('mode', 0), vol = store.get('vol', 80);
  let hist = store.get('hist', []), kw = '', page = 1;
  const au = $('au');
  au.volume = vol / 100;
  const persist = () => { store.set('queue', queue); store.set('idx', idx); store.set('mode', mode); store.set('vol', vol); store.set('hist', hist); };

  // ---- 播放 ----
  let retried = false, token = 0;
  async function playIndex(i, isRetry) {
    if (i < 0 || i >= queue.length) return;
    idx = i; const t = queue[i], my = ++token; if (!isRetry) retried = false;
    persist(); renderQueue(); updateBar(); say('');
    try {
      let cid = t.cid;
      if (!cid) { const v = await view(t.bvid); cid = v.pages[0].cid; t.cid = cid; }
      const url = pickAudio(await playurl(t.bvid, cid));
      if (my !== token) return;
      if (!url) throw new Error('未获取到音频地址');
      au.src = url; await au.play();
    } catch (e) {
      if (my !== token) return;
      if (e.name === 'NotAllowedError') return;
      say(friendlyError(e)); onFail();
    }
  }
  function onFail() {
    if (!retried) { retried = true; playIndex(idx, true); }
    else if (queue.length > 1) { retried = false; step(1, true); }
  }
  function step(dir, auto) {
    if (!queue.length) return;
    let n;
    if (mode === 2 && queue.length > 1) { do { n = Math.floor(Math.random() * queue.length); } while (n === idx); }
    else if (mode === 1 && auto) n = idx;
    else n = (idx + dir + queue.length) % queue.length;
    playIndex(n);
  }
  function toggle() {
    if (!au.src && idx >= 0) return playIndex(idx);
    au.paused ? au.play().catch(() => {}) : au.pause();
  }
  au.addEventListener('error', () => { if (au.src) onFail(); });
  au.addEventListener('ended', () => step(1, true));
  au.addEventListener('play', syncPP); au.addEventListener('pause', syncPP);
  au.addEventListener('timeupdate', () => {
    $('tc').textContent = fmtTime(au.currentTime);
    if (isFinite(au.duration)) { $('td').textContent = fmtTime(au.duration); if (!seeking) $('sk').value = au.currentTime / au.duration * 1000; }
  });
  function syncPP() { $('pp').textContent = au.paused ? '▶' : '⏸'; if ('mediaSession' in navigator) navigator.mediaSession.playbackState = au.paused ? 'paused' : 'playing'; }
  let seeking = false;
  $('sk').addEventListener('input', () => { seeking = true; });
  $('sk').addEventListener('change', e => { seeking = false; if (isFinite(au.duration)) au.currentTime = e.target.value / 1000 * au.duration; });
  $('vol').value = vol;
  $('vol').addEventListener('input', e => { vol = +e.target.value; au.volume = vol / 100; persist(); });
  $('mode').addEventListener('click', () => { mode = (mode + 1) % 3; $('mode').textContent = MODES[mode]; persist(); });
  $('mode').textContent = MODES[mode];
  $('prev').onclick = () => step(-1); $('next').onclick = () => step(1); $('pp').onclick = toggle;
  $('qtoggle').onclick = () => $('queue').classList.toggle('open');

  function updateBar() {
    const t = queue[idx];
    $('bt').textContent = t ? t.title : '未播放';
    $('bc').removeAttribute('src'); if (t && /^https?:/.test(t.pic)) $('bc').src = t.pic;
    if (t && 'mediaSession' in navigator) {
      navigator.mediaSession.metadata = new MediaMetadata({ title: t.title, artist: t.up, artwork: t.pic ? [{ src: t.pic }] : [] });
    }
  }
  if ('mediaSession' in navigator) {
    const ms = navigator.mediaSession;
    const set = (a, f) => { try { ms.setActionHandler(a, f); } catch (e) {} };
    set('play', () => au.play()); set('pause', () => au.pause());
    set('previoustrack', () => step(-1)); set('nexttrack', () => step(1));
    set('seekto', d => { if (d.seekTime != null) au.currentTime = d.seekTime; });
  }
  document.addEventListener('keydown', e => {
    const tg = e.target.tagName;
    if (tg === 'INPUT' && e.target.type !== 'range' || tg === 'TEXTAREA') return;
    if (e.code === 'Space') { e.preventDefault(); toggle(); }
    else if (e.code === 'ArrowLeft') au.currentTime = Math.max(0, au.currentTime - 5);
    else if (e.code === 'ArrowRight') au.currentTime += 5;
  });

  // ---- 队列 ----
  function addQueue(tracks, playNow) {
    const start = queue.length;
    queue.push(...tracks); persist(); renderQueue();
    if (playNow) playIndex(start);
  }
  function renderQueue() {
    const box = $('queue');
    box.replaceChildren(h('div', { class: 'row' }, h('b', { class: 'info' }, '播放队列 (' + queue.length + ')'),
      h('button', { on: { click: () => { queue = []; idx = -1; token++; au.pause(); au.removeAttribute('src'); persist(); renderQueue(); updateBar(); } } }, '清空')));
    queue.forEach((t, i) => {
      box.append(h('div', { class: 'row' + (i === idx ? ' cur' : '') },
        h('div', { class: 'info', on: { click: () => playIndex(i) } }, h('div', { class: 't' }, t.title), h('div', { class: 'm t' }, t.up + ' · ' + fmtTime(t.duration))),
        h('button', { title: '移除', on: { click: () => {
          queue.splice(i, 1);
          if (i < idx) idx--; else if (i === idx) { idx = Math.min(idx, queue.length - 1); token++; au.pause(); au.removeAttribute('src'); }
          persist(); renderQueue(); updateBar(); } } }, '✕')));
    });
  }

  // ---- 搜索与结果 ----
  function renderHist() {
    $('hist').replaceChildren(...hist.map(k => h('button', { on: { click: () => { $('q').value = k; doSearch(); } } }, k)));
  }
  const toTrack = (v, p) => ({ bvid: v.bvid, cid: p && p.cid, title: p && p.part && v.partsCount > 1 ? v.title + ' · ' + p.part : v.title, up: v.up, pic: v.pic, duration: p ? p.duration : v.duration });
  function row(v, extra) {
    return h('div', { class: 'row' },
      h('img', { src: v.pic, referrerpolicy: 'no-referrer' }),
      h('div', { class: 'info', on: { click: () => extra.open() } }, h('div', { class: 't' }, v.title),
        h('div', { class: 'm t' }, [v.up, v.duration ? fmtTime(v.duration) : '', v.play ? '▶ ' + fmtCount(v.play) : ''].filter(Boolean).join(' · '))),
      h('button', { title: '立即播放', on: { click: () => extra.play() } }, '▶'),
      h('button', { title: '加入队列', on: { click: () => extra.add() } }, '＋'));
  }
  async function expand(v, rowEl) {
    if (rowEl.nextSibling && rowEl.nextSibling.className === 'parts') { rowEl.nextSibling.remove(); return; }
    const box = h('div', { class: 'parts' }, h('div', { class: 'm' }, '加载中…')); rowEl.after(box);
    try {
      const d = await view(v.bvid), items = [];
      const owner = d.owner.name, pic = fixPic(d.pic);
      const eps = d.ugc_season ? d.ugc_season.sections.flatMap(s => s.episodes) : [];
      if (eps.length > 1) eps.forEach(e => items.push({ bvid: e.bvid, cid: e.cid || (e.page && e.page.cid), title: cleanText(e.title), up: owner, pic: fixPic((e.arc && e.arc.pic) || pic), duration: (e.arc && e.arc.duration) || (e.page && e.page.duration) || 0 }));
      else d.pages.forEach(p => items.push({ bvid: d.bvid, cid: p.cid, title: d.pages.length > 1 ? 'P' + p.page + ' ' + cleanText(p.part) : cleanText(d.title), up: owner, pic, duration: p.duration }));
      if (items.length < 2) { box.remove(); addQueue(items, true); return; }
      box.replaceChildren(h('button', { on: { click: () => addQueue(items.slice(), false) } }, '全部加入队列 (' + items.length + ')'),
        ...items.map(t => h('div', { class: 'row' },
          h('div', { class: 'info t', on: { click: () => addQueue([t], true) } }, t.title + ' · ' + fmtTime(t.duration)),
          h('button', { on: { click: () => addQueue([t], true) } }, '▶'), h('button', { on: { click: () => addQueue([t], false) } }, '＋'))));
    } catch (e) { box.replaceChildren(h('div', { class: 'msg' }, friendlyError(e))); }
  }
  function appendResults(items) {
    for (const v of items) {
      const r = row(v, {
        open: () => expand(v, r),
        play: () => addQueueLazy(v, true),
        add: () => addQueueLazy(v, false),
      });
      $('res').insertBefore(r, $('more'));
    }
  }
  function addQueueLazy(v, now) { addQueue([{ bvid: v.bvid, cid: 0, title: v.title, up: v.up, pic: v.pic, duration: v.duration }], now); }
  let loading = false;
  async function loadPage() {
    if (loading) return; loading = true; say('');
    try {
      const r = kw ? await search(kw, page) : rec === 'rank' ? await rankMusic() : await popular(page);
      appendResults(r.items); page++;
      $('more').hidden = !r.more;
      if (!r.items.length && page === 2) say('没有结果');
    } catch (e) { say(friendlyError(e)); }
    loading = false;
  }
  function doSearch() {
    kw = $('q').value.trim(); if (!kw) return;
    hist = [kw, ...hist.filter(x => x !== kw)].slice(0, 10); persist(); renderHist();
    page = 1; $('res').replaceChildren(h('button', { id: 'more', class: 'more', hidden: '', on: { click: loadPage } }, '加载更多'));
    loadPage();
  }
  // 推荐（默认页）
  let rec = store.get('rec', 'rank');
  function showRec(which) {
    rec = which || rec; store.set('rec', rec); kw = ''; $('q').value = ''; page = 1;
    const tab = (id, label) => h('button', { class: rec === id ? 'pri' : '', on: { click: () => showRec(id) } }, label);
    $('res').replaceChildren(h('div', { class: 'tabs' }, tab('rank', '音乐排行'), tab('hot', '全站热门')),
      h('button', { id: 'more', class: 'more', hidden: '', on: { click: loadPage } }, '加载更多'));
    loadPage();
  }
  $('go').onclick = doSearch;
  document.querySelector('.logo').onclick = () => showRec();
  $('q').addEventListener('keydown', e => { if (e.key === 'Enter') doSearch(); });

  // ---- 初始化 ----
  renderHist(); renderQueue(); updateBar(); syncPP(); showRec();
  getWbi(false).then(() => {
    return nav || throttled(loadNav);
  }).then(n => {
    $('login').textContent = n.isLogin ? '已登录：' + n.uname : '未登录（高音质需登录 B 站）';
  }).catch(e => { $('login').textContent = friendlyError(e); });
}
