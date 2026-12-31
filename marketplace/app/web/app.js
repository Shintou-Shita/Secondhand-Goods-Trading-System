/* 拾光集市前端（原生 JS 单页应用，无外部依赖） */
(function () {
  'use strict';

  const STORAGE_KEY = 'shiguang_market_token';
  const state = {
    ready: null,
    meta: null,
    token: localStorage.getItem(STORAGE_KEY) || '',
    user: null,
    view: 'market',
    authTab: 'login',
    market: { keyword: '', category: '', campus: '', condition: '', minPrice: '', maxPrice: '', sort: 'newest', page: 1 },
    marketData: { items: [], total: 0, page: 1, pageSize: 12 },
    reservations: [],
    seller: { products: [], stats: null, reservations: [], tab: 'products' },
    admin: { tab: 'review', stats: null, products: [], reports: [], accounts: [], logs: { items: [], total: 0, page: 1, pageSize: 20 }, logKeyword: '', productStatus: '', reportStatus: '' },
    notifications: { items: [], unread: 0 }
  };

  const $ = (id) => document.getElementById(id);
  const main = () => $('main');

  function esc(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }
  function yuan(cents) {
    const n = Number(cents || 0) / 100;
    return '¥' + n.toFixed(2);
  }
  function fmtTime(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return String(iso).replace('T', ' ').slice(0, 19);
    const p = (x) => String(x).padStart(2, '0');
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`;
  }
  function toast(message, type) {
    const root = $('toastRoot');
    const el = document.createElement('div');
    el.className = 'toast' + (type ? ' ' + type : '');
    el.textContent = message;
    root.appendChild(el);
    setTimeout(() => { el.remove(); }, 3600);
  }
  function statusTag(status) {
    const map = {
      '草稿': 'gray', '待审核': 'yellow', '审核未通过': 'red', '已发布': 'green', '已预约': 'blue',
      '已售出': 'purple', '已下架': 'gray', '违规下架': 'red', '待确认': 'yellow', '已确认': 'blue',
      '已完成': 'green', '已取消': 'gray', '待处理': 'yellow', '已驳回': 'gray', '已确认违规': 'red'
    };
    return `<span class="tag tag-${map[status] || 'gray'}">${esc(status)}</span>`;
  }
  function roleLabel(role) { return { buyer: '买家', seller: '卖家', admin: '管理员' }[role] || role; }
  function roleTag(role) {
    const cls = { buyer: 'green', seller: 'orange', admin: 'purple' }[role] || 'gray';
    return `<span class="tag tag-${cls}">${esc(roleLabel(role))}</span>`;
  }
  function categoryEmoji(category) {
    return { '教材图书': '📚', '数码电子': '💻', '生活用品': '🧺', '运动户外': '🏀', '服饰鞋包': '🎒', '其他': '📦' }[category] || '📦';
  }
  function categoryCover(category) {
    const idx = (state.meta ? state.meta.categories : []).indexOf(category);
    return 'cover-' + (idx >= 0 ? idx % 6 : 5);
  }
  function options(list, selected) {
    return (list || []).map((item) => `<option value="${esc(item)}" ${item === selected ? 'selected' : ''}>${esc(item)}</option>`).join('');
  }

  class HttpError extends Error {
    constructor(message, status, code) { super(message); this.status = status; this.code = code; }
  }

  async function request(path, opts) {
    opts = opts || {};
    const headers = { 'Accept': 'application/json' };
    if (opts.body !== undefined) headers['Content-Type'] = 'application/json';
    const token = opts.token !== undefined ? opts.token : state.token;
    if (token) headers['Authorization'] = 'Bearer ' + token;
    let response;
    try {
      response = await fetch(path, {
        method: opts.method || 'GET',
        headers,
        body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined
      });
    } catch (err) {
      throw new HttpError('网络连接失败，请确认服务正在运行', 0, 'NETWORK');
    }
    let data = null;
    const ct = response.headers.get('content-type') || '';
    if (ct.includes('application/json')) {
      try { data = await response.json(); } catch (e) { data = null; }
    }
    if (!response.ok) {
      const message = (data && data.message) || `请求失败（HTTP ${response.status}）`;
      const error = new HttpError(message, response.status, data && data.code);
      if (response.status === 401 && !opts.noAuthReset && state.user) {
        clearSession();
        toast('登录状态已失效，请重新登录', 'error');
        closeModal();
        state.view = 'market';
        refresh();
      }
      throw error;
    }
    return data;
  }

  function saveSession(result) {
    state.token = result.accessToken;
    state.user = result.user;
    localStorage.setItem(STORAGE_KEY, result.accessToken);
  }
  function clearSession() {
    state.token = '';
    state.user = null;
    state.notifications = { items: [], unread: 0 };
    localStorage.removeItem(STORAGE_KEY);
  }
  function openModal(html) {
    $('modalRoot').innerHTML = `<div class="modal-backdrop" data-action="backdrop-close"><div class="modal ${html.large ? 'modal-lg' : ''}" role="dialog" aria-modal="true">${html.body}</div></div>`;
  }
  function closeModal() { $('modalRoot').innerHTML = ''; }

  // ------------------------------------------------------------------ 启动
  async function boot() {
    try {
      state.ready = await request('/v1/ready', { token: null, noAuthReset: true });
      state.meta = await request('/api/meta', { token: null, noAuthReset: true });
    } catch (err) {
      main().innerHTML = `<div class="panel"><div class="empty"><div class="empty-icon">⚠️</div><h3>无法连接服务</h3><p>${esc(err.message)}</p><button class="btn btn-primary" onclick="location.reload()">重新加载</button></div></div>`;
      return;
    }
    if (state.token) {
      try {
        state.user = await request('/v1/me', { noAuthReset: true });
      } catch (e) {
        clearSession();
      }
    }
    renderShell();
    if (!state.ready.initialized) {
      renderSetup();
      return;
    }
    if (state.user) refreshNotifications();
    await refresh();
  }

  async function refresh() {
    try {
      state.ready = await request('/v1/ready', { token: null, noAuthReset: true });
    } catch (e) { /* ignore */ }
    if (!state.ready || !state.ready.initialized) {
      renderShell();
      renderSetup();
      return;
    }
    renderShell();
    if (!state.user) {
      state.view = 'market';
      await loadMarket();
      renderMarket();
      return;
    }
    if (state.view === 'market') {
      await loadMarket();
      renderMarket();
    } else if (state.view === 'reservations') {
      if (state.user.role !== 'buyer') { state.view = 'market'; return refresh(); }
      await loadReservations();
      renderReservations();
    } else if (state.view === 'seller') {
      if (state.user.role !== 'seller') { state.view = 'market'; return refresh(); }
      await loadSeller();
      renderSeller();
    } else if (state.view === 'admin') {
      if (state.user.role !== 'admin') { state.view = 'market'; return refresh(); }
      await loadAdmin();
      renderAdmin();
    } else if (state.view === 'notifications') {
      await loadNotifications();
      renderNotifications();
    } else {
      state.view = 'market';
      await loadMarket();
      renderMarket();
    }
  }

  // ------------------------------------------------------------------ 顶部导航
  function renderShell() {
    document.body.classList.toggle('role-admin', !!(state.user && state.user.role === 'admin'));
    const nav = $('mainNav');
    const links = [];
    if (state.ready && state.ready.initialized) {
      links.push({ view: 'market', label: '二手市场' });
      if (state.user) {
        if (state.user.role === 'buyer') links.push({ view: 'reservations', label: '我的预约' });
        if (state.user.role === 'seller') links.push({ view: 'seller', label: '卖家工作台' });
        if (state.user.role === 'admin') links.push({ view: 'admin', label: '管理后台' });
        links.push({ view: 'notifications', label: '消息通知' });
      }
    }
    nav.innerHTML = links.map((l) => `<button class="nav-link ${state.view === l.view ? 'active' : ''}" data-action="nav" data-view="${l.view}" type="button">${esc(l.label)}</button>`).join('');
    const chip = $('userChip');
    if (state.user) {
      const initial = (state.user.displayName || state.user.username || '?').trim().charAt(0).toUpperCase();
      chip.innerHTML = `<div class="user-chip"><div class="avatar">${esc(initial)}</div><div class="user-meta"><strong>${esc(state.user.displayName)}</strong><small>${esc(roleLabel(state.user.role))}</small></div><button class="btn btn-ghost btn-sm" data-action="logout" type="button">退出</button></div>`;
    } else {
      chip.innerHTML = `<button class="btn btn-ghost btn-sm" data-action="open-auth" data-tab="login" type="button">登录</button><button class="btn btn-primary btn-sm" data-action="open-auth" data-tab="register" type="button">注册</button>`;
    }
    const bell = $('bellBtn');
    const badge = $('unreadBadge');
    if (state.user) {
      bell.classList.remove('hidden');
      badge.textContent = state.notifications.unread > 99 ? '99+' : String(state.notifications.unread);
      badge.classList.toggle('hidden', !state.notifications.unread);
    } else {
      bell.classList.add('hidden');
    }
  }

  // ------------------------------------------------------------------ 首次初始化
  function renderSetup() {
    main().innerHTML = `
      <div class="auth-wrap">
        <div class="panel auth-card">
          <div class="hero" style="padding:22px 22px 20px;margin-bottom:18px;border-radius:16px;">
            <div class="hero-kicker">🚀 首次启动</div>
            <h1 style="font-size:22px;">初始化拾光集市</h1>
            <p style="font-size:13px;">空库启动需要先创建唯一的业务管理员账号。请填写容器启动时配置的初始化令牌 <code>COURSE_BOOTSTRAP_TOKEN</code>。</p>
          </div>
          <form data-form="setupForm" autocomplete="off">
            <div class="field"><label>初始化令牌</label><input class="input" id="setupToken" type="password" placeholder="启动容器时设置的 COURSE_BOOTSTRAP_TOKEN" required></div>
            <div class="field"><label>管理员用户名</label><input class="input" id="setupUsername" value="course_admin" pattern="[a-z][a-z0-9_.-]{2,31}" required><div class="hint">3–32 位，小写字母开头，可含小写字母、数字和 _.-</div></div>
            <div class="form-row">
              <div class="field"><label>管理员密码</label><input class="input" id="setupPassword" type="password" minlength="8" maxlength="128" placeholder="≥ 8 位" required></div>
              <div class="field"><label>确认密码</label><input class="input" id="setupPassword2" type="password" minlength="8" maxlength="128" placeholder="再次输入" required></div>
            </div>
            <div class="form-error error-text" id="setupError"></div>
            <button class="btn btn-primary btn-lg btn-block" type="submit">创建管理员并进入系统</button>
          </form>
        </div>
      </div>`;
  }

  // ------------------------------------------------------------------ 登录/注册弹窗
  function openAuthModal(tab) {
    state.authTab = tab || 'login';
    const isLogin = state.authTab === 'login';
    openModal({
      body: `
        <div class="modal-head"><h3>${isLogin ? '登录拾光集市' : '注册新账号'}</h3><button class="modal-close" data-action="close-modal" type="button">×</button></div>
        <div class="modal-body">
          <div class="auth-tabs">
            <button type="button" class="${isLogin ? 'active' : ''}" data-action="auth-tab" data-tab="login">登录</button>
            <button type="button" class="${!isLogin ? 'active' : ''}" data-action="auth-tab" data-tab="register">注册</button>
          </div>
          ${isLogin ? `
          <form data-form="loginForm">
            <div class="field"><label>用户名</label><input class="input" id="loginUsername" autocomplete="username" required></div>
            <div class="field"><label>密码</label><input class="input" id="loginPassword" type="password" autocomplete="current-password" required></div>
            <button class="btn btn-primary btn-block btn-lg" type="submit">登录</button>
          </form>` : `
          <form data-form="registerForm">
            <div class="field"><label>用户名</label><input class="input" id="regUsername" pattern="[a-z][a-z0-9_.-]{2,31}" autocomplete="username" required><div class="hint">3–32 位，小写字母开头，可含小写字母、数字和 _.-</div></div>
            <div class="field"><label>显示名（可选）</label><input class="input" id="regDisplayName" maxlength="80" placeholder="默认与用户名相同"></div>
            <div class="form-row">
              <div class="field"><label>密码</label><input class="input" id="regPassword" type="password" minlength="8" maxlength="128" autocomplete="new-password" required></div>
              <div class="field"><label>确认密码</label><input class="input" id="regPassword2" type="password" minlength="8" maxlength="128" autocomplete="new-password" required></div>
            </div>
            <div class="notice notice-info">自助注册默认为<strong>买家</strong>角色。如需发布商品，请让管理员在“管理后台 → 账号管理”中把角色调整为卖家。</div>
            <button class="btn btn-primary btn-block btn-lg" type="submit">注册并登录</button>
          </form>`}
        </div>`
    });
  }

  // ------------------------------------------------------------------ 市场
  async function loadMarket() {
    const params = new URLSearchParams();
    const m = state.market;
    if (m.keyword) params.set('keyword', m.keyword);
    if (m.category) params.set('category', m.category);
    if (m.campus) params.set('campus', m.campus);
    if (m.condition) params.set('condition', m.condition);
    if (m.minPrice !== '' && Number.isFinite(Number(m.minPrice))) params.set('minPrice', String(Math.round(Number(m.minPrice) * 100)));
    if (m.maxPrice !== '' && Number.isFinite(Number(m.maxPrice))) params.set('maxPrice', String(Math.round(Number(m.maxPrice) * 100)));
    params.set('sort', m.sort);
    params.set('page', String(m.page));
    params.set('pageSize', '12');
    try {
      state.marketData = await request('/api/products?' + params.toString(), { noAuthReset: true });
    } catch (e) {
      toast(e.message, 'error');
      state.marketData = { items: [], total: 0, page: 1, pageSize: 12 };
    }
    if (state.meta) state.meta.categories = state.meta.categories || [];
  }

  function renderMarket() {
    const meta = state.meta || { categories: [], campuses: [], conditions: [] };
    const m = state.market;
    const data = state.marketData;
    const chips = [`<button class="chip ${!m.category ? 'active' : ''}" data-action="market-category" data-value="" type="button">全部</button>`]
      .concat(meta.categories.map((c) => `<button class="chip ${m.category === c ? 'active' : ''}" data-action="market-category" data-value="${esc(c)}" type="button">${categoryEmoji(c)} ${esc(c)}</button>`)).join('');
    const cards = data.items.length ? data.items.map((p) => `
      <article class="product-card" data-action="product-detail" data-id="${esc(p.id)}">
        <div class="product-cover ${categoryCover(p.category)}">
          <span class="tag" style="background:rgba(255,255,255,.2);color:#fff;">${esc(p.category)}</span>
          <span class="emoji">${categoryEmoji(p.category)}</span>
          <span class="tag" style="background:rgba(255,255,255,.2);color:#fff;">${esc(p.condition)}</span>
        </div>
        <div class="product-body">
          <h3 class="product-title">${esc(p.title)}</h3>
          <div class="product-desc">${esc(p.description || '卖家很懒，还没有填写商品描述～')}</div>
          <div class="product-price">${yuan(p.value)}</div>
          <div class="product-meta"><span>📍 ${esc(p.campus)}</span><span>👤 ${esc(p.sellerName || '同学')}</span></div>
        </div>
      </article>`).join('') : `
      <div class="empty" style="grid-column:1/-1;">
        <div class="empty-icon">🛍️</div>
        <h3>暂时没有找到合适的商品</h3>
        <p>${m.keyword || m.category || m.campus || m.condition || m.minPrice !== '' || m.maxPrice !== '' ? '换一个关键词或筛选条件试试吧。' : '还没有卖家上架商品，快登录卖家账号发布第一件闲置吧！'}</p>
        ${state.user && state.user.role === 'seller' ? '<button class="btn btn-primary" data-action="open-product-form" type="button">发布商品</button>' : ''}
      </div>`;
    const totalPages = Math.max(1, Math.ceil(data.total / data.pageSize));
    main().innerHTML = `
      <section class="hero">
        <div class="hero-kicker">✨ 校园闲置循环计划</div>
        <h1>让每一件闲置，都被新的同学看见</h1>
        <p>拾光集市是面向校园的二手交易平台：卖家发布闲置并经过管理员审核，买家浏览预约，线下见面确认交易。真实账号、真实流程、数据持久保存。</p>
        <div class="hero-stats">
          <div class="hero-stat"><strong>${data.total}</strong><span>在售商品</span></div>
          <div class="hero-stat"><strong>${meta.categories.length}</strong><span>商品分类</span></div>
          <div class="hero-stat"><strong>${state.user ? esc(roleLabel(state.user.role)) : '游客'}</strong><span>当前身份</span></div>
        </div>
      </section>
      <section class="panel">
        <div class="chips">${chips}</div>
        <form class="filters" data-form="marketFilterForm">
          <div class="search-input"><input class="input" id="marketKeyword" placeholder="搜索商品名称或描述…" value="${esc(m.keyword)}"></div>
          <select class="input" id="marketCampus"><option value="">全部校区</option>${options(meta.campuses, m.campus)}</select>
          <select class="input" id="marketCondition"><option value="">全部成色</option>${options(meta.conditions, m.condition)}</select>
          <input class="input" id="marketMin" type="number" min="0" step="1" placeholder="最低价（元）" value="${esc(m.minPrice)}">
          <input class="input" id="marketMax" type="number" min="0" step="1" placeholder="最高价（元）" value="${esc(m.maxPrice)}">
          <select class="input" id="marketSort">
            <option value="newest" ${m.sort === 'newest' ? 'selected' : ''}>最新发布</option>
            <option value="price_asc" ${m.sort === 'price_asc' ? 'selected' : ''}>价格从低到高</option>
            <option value="price_desc" ${m.sort === 'price_desc' ? 'selected' : ''}>价格从高到低</option>
          </select>
          <div style="grid-column:1/-1;display:flex;gap:8px;flex-wrap:wrap;">
            <button class="btn btn-primary" type="submit">🔍 应用筛选</button>
            <button class="btn btn-ghost" type="button" data-action="market-reset">重置条件</button>
          </div>
        </form>
        ${!state.user ? `<div class="notice notice-info">你正在以游客身份浏览。想预约商品？请先点击右上角<strong>登录 / 注册</strong>。</div>` : ''}
        <div class="product-grid">${cards}</div>
        ${data.total > data.pageSize ? `
        <div class="pagination">
          <button class="btn btn-ghost btn-sm" data-action="market-page" data-page="${data.page - 1}" ${data.page <= 1 ? 'disabled' : ''} type="button">上一页</button>
          <span>第 ${data.page} / ${totalPages} 页 · 共 ${data.total} 件</span>
          <button class="btn btn-ghost btn-sm" data-action="market-page" data-page="${data.page + 1}" ${data.page >= totalPages ? 'disabled' : ''} type="button">下一页</button>
        </div>` : ''}
      </section>`;
  }

  async function openProductModal(id) {
    try {
      const p = await request('/api/products/' + encodeURIComponent(id), { noAuthReset: true });
      const isOwner = state.user && state.user.id === p.sellerId;
      const isAdmin = state.user && state.user.role === 'admin';
      let actions = '';
      if (p.status === '已发布' && state.user && state.user.role === 'buyer' && !isOwner) {
        actions += `<button class="btn btn-primary" data-action="open-reserve-modal" data-id="${esc(p.id)}" type="button">立即预约</button>`;
      }
      if (p.status === '已发布' && !state.user) {
        actions += `<button class="btn btn-primary" data-action="open-auth" data-tab="login" type="button">登录后预约</button>`;
      }
      if (state.user && !isAdmin && !isOwner && !p.violation) {
        actions += `<button class="btn btn-danger" data-action="open-report-modal" data-id="${esc(p.id)}" type="button">举报商品</button>`;
      }
      if (state.user && state.user.role === 'seller' && isOwner) {
        actions += `<button class="btn btn-ghost" data-action="seller-edit" data-id="${esc(p.id)}" type="button">编辑商品</button>`;
      }
      openModal({
        body: `
          <div class="modal-head"><h3>商品详情</h3><button class="modal-close" data-action="close-modal" type="button">×</button></div>
          <div class="modal-body">
            <div class="product-cover ${categoryCover(p.category)}" style="border-radius:14px;height:110px;align-items:center;justify-content:center;margin-bottom:14px;">
              <span class="emoji" style="font-size:52px;">${categoryEmoji(p.category)}</span>
            </div>
            <div style="display:flex;align-items:flex-start;justify-content:space-between;gap:12px;">
              <h2 style="margin:0 0 8px;font-size:20px;">${esc(p.title)}</h2>
              <div class="product-price" style="font-size:24px;">${yuan(p.value)}</div>
            </div>
            <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:10px;">${statusTag(p.status)}<span class="tag tag-gray">${esc(p.category)}</span><span class="tag tag-gray">${esc(p.condition)}</span><span class="tag tag-gray">📍 ${esc(p.campus)}</span></div>
            <dl class="detail-grid">
              <div><dt>卖家</dt><dd>${esc(p.sellerName || '—')}</dd></div>
              <div><dt>发布时间</dt><dd>${fmtTime(p.createdAt)}</dd></div>
              <div><dt>商品编号</dt><dd>${esc(p.id)}</dd></div>
              <div><dt>最近更新</dt><dd>${fmtTime(p.updatedAt)}</dd></div>
            </dl>
            <div class="detail-desc">${esc(p.description || '卖家很懒，还没有填写商品描述～')}</div>
            <div class="modal-foot">${actions}<button class="btn btn-ghost" data-action="close-modal" type="button">关闭</button></div>
          </div>`
      });
    } catch (e) { toast(e.message, 'error'); }
  }

  function openReserveModal(id) {
    openModal({
      body: `
        <div class="modal-head"><h3>预约商品</h3><button class="modal-close" data-action="close-modal" type="button">×</button></div>
        <div class="modal-body">
          <form data-form="reserveForm" data-id="${esc(id)}">
            <div class="field"><label>给卖家留言（可选）</label><textarea class="input" id="reserveNote" maxlength="200" placeholder="例如：周六下午在鼓楼校区当面交易可以吗？"></textarea></div>
            <div class="notice notice-info">提交预约后商品将为您保留，等待卖家确认；卖家确认后请线下完成交易并在“我的预约”中确认完成。</div>
            <div class="modal-foot"><button class="btn btn-ghost" data-action="close-modal" type="button">再想想</button><button class="btn btn-primary" type="submit">提交预约</button></div>
          </form>
        </div>`
    });
  }

  function openReportModal(id) {
    const reasons = (state.meta && state.meta.reportReasons) || ['虚假信息', '违禁物品', '价格欺诈', '恶意骚扰', '其他'];
    openModal({
      body: `
        <div class="modal-head"><h3>举报商品</h3><button class="modal-close" data-action="close-modal" type="button">×</button></div>
        <div class="modal-body">
          <form data-form="reportForm" data-id="${esc(id)}">
            <div class="field"><label>举报原因</label><select class="input" id="reportReason">${options(reasons, reasons[0])}</select></div>
            <div class="field"><label>补充说明（可选）</label><textarea class="input" id="reportDetail" maxlength="500" placeholder="请描述发现的问题，便于管理员核实"></textarea></div>
            <div class="modal-foot"><button class="btn btn-ghost" data-action="close-modal" type="button">取消</button><button class="btn btn-danger" type="submit">提交举报</button></div>
          </form>
        </div>`
    });
  }

  // ------------------------------------------------------------------ 买家预约与通知
  async function loadReservations() {
    try {
      const res = await request('/api/reservations');
      state.reservations = res.items || [];
    } catch (e) { toast(e.message, 'error'); state.reservations = []; }
  }
  function renderReservations() {
    const list = state.reservations;
    const cards = list.length ? list.map((r) => {
      let actions = '';
      if (state.user.role === 'buyer') {
        if (r.status === '待确认' || r.status === '已确认') actions += `<button class="btn btn-ghost btn-sm" data-action="res-cancel-buyer" data-id="${esc(r.id)}" type="button">取消预约</button>`;
        if (r.status === '已确认') actions += `<button class="btn btn-primary btn-sm" data-action="res-complete" data-id="${esc(r.id)}" type="button">确认已完成交易</button>`;
      }
      return `
        <div class="item-card">
          <div class="item-icon">${statusTag(r.status)}</div>
          <div class="item-body">
            <div class="item-title">${esc(r.productTitle || r.productId)}</div>
            <div class="item-meta">预约编号 ${esc(r.id)} · 价格 ${yuan(r.productValue)} · 卖家 ${esc(r.sellerName || '—')}</div>
            <div class="item-meta">${r.note ? '留言：' + esc(r.note) + ' · ' : ''}创建于 ${fmtTime(r.createdAt)}${r.cancelReason ? ' · ' + esc(r.cancelReason) : ''}</div>
          </div>
          <div class="item-actions">${actions}</div>
        </div>`;
    }).join('') : `<div class="empty"><div class="empty-icon">📭</div><h3>还没有预约记录</h3><p>去市场逛逛，遇到心仪的闲置就预约它吧。</p><button class="btn btn-primary" data-action="nav" data-view="market" type="button">去逛市场</button></div>`;
    main().innerHTML = `
      <div class="panel">
        <div class="panel-head"><div><h2>我的预约</h2><div class="sub">共 ${list.length} 条预约记录；待确认/已确认预约可取消，卖家确认后可确认完成交易。</div></div><button class="btn btn-ghost" data-action="nav" data-view="market" type="button">继续逛逛</button></div>
        ${cards}
      </div>`;
  }

  async function loadNotifications() {
    try {
      const data = await request('/api/notifications');
      state.notifications = { items: data.items || [], unread: data.unread || 0 };
    } catch (e) { state.notifications = { items: [], unread: 0 }; }
    renderShell();
  }
  async function refreshNotifications() {
    if (!state.user) return;
    try {
      const data = await request('/api/notifications', { noAuthReset: true });
      state.notifications = { items: data.items || [], unread: data.unread || 0 };
    } catch (e) { /* ignore */ }
    renderShell();
  }
  function renderNotifications() {
    const data = state.notifications;
    const items = data.items.length ? data.items.map((n) => `
      <div class="notification-item ${n.isRead ? 'read' : 'unread'}" data-action="notification-read" data-id="${esc(n.id)}">
        <span class="notification-dot"></span>
        <div style="flex:1;min-width:0;">
          <div class="notification-title">${esc(n.title)} <span class="tag tag-gray" style="margin-left:4px;">${esc(n.type)}</span></div>
          <div class="notification-body">${esc(n.body)}</div>
          <div class="notification-time">${fmtTime(n.createdAt)}${n.isRead ? '' : ' · 点击标记已读'}</div>
        </div>
      </div>`).join('') : `<div class="empty"><div class="empty-icon">🔔</div><h3>暂无消息通知</h3><p>审核结果、预约状态和交易进展都会通知到这里。</p></div>`;
    main().innerHTML = `
      <div class="panel">
        <div class="panel-head">
          <div><h2>消息通知</h2><div class="sub">${data.unread ? `有 ${data.unread} 条未读消息` : '所有消息都已读'}</div></div>
          ${data.unread ? '<button class="btn btn-ghost btn-sm" data-action="notifications-read-all" type="button">全部标为已读</button>' : ''}
        </div>
        ${items}
      </div>`;
  }

  // ------------------------------------------------------------------ 卖家工作台
  async function loadSeller() {
    try {
      const [products, stats, reservations] = await Promise.all([
        request('/api/seller/products'),
        request('/api/seller/stats'),
        request('/api/reservations')
      ]);
      state.seller.products = products.items || [];
      state.seller.stats = stats;
      state.seller.reservations = reservations.items || [];
    } catch (e) { toast(e.message, 'error'); }
  }
  function renderSeller() {
    const s = state.seller;
    const stats = s.stats || { productsByStatus: {}, reservationsByStatus: {}, totalProducts: 0, totalReservations: 0, activeReservations: 0, completedReservations: 0, completedSalesCents: 0 };
    const ps = stats.productsByStatus || {};
    const tab = s.tab || 'products';
    let content = '';
    if (tab === 'products') {
      if (!s.products.length) {
        content = `<div class="empty"><div class="empty-icon">📦</div><h3>还没有发布商品</h3><p>把闲置物品拍照描述后发布，通过管理员审核就能出现在市场里。</p><button class="btn btn-primary" data-action="open-product-form" type="button">发布第一件商品</button></div>`;
      } else {
        content = `<div class="table-wrap"><table class="table"><thead><tr><th>商品</th><th>价格</th><th>分类 / 成色 / 校区</th><th>状态</th><th>操作</th></tr></thead><tbody>` +
          s.products.map((p) => {
            const actions = [];
            const editable = ['草稿', '审核未通过', '已下架', '已发布'].includes(p.status);
            if (editable) actions.push(`<button class="btn btn-ghost btn-sm" data-action="seller-edit" data-id="${esc(p.id)}" type="button">编辑</button>`);
            if (['草稿', '审核未通过', '已下架'].includes(p.status)) actions.push(`<button class="btn btn-primary btn-sm" data-action="seller-submit" data-id="${esc(p.id)}" type="button">提交审核</button>`);
            if (['草稿', '审核未通过'].includes(p.status)) actions.push(`<button class="btn btn-danger btn-sm" data-action="seller-delete" data-id="${esc(p.id)}" type="button">删除</button>`);
            if (p.status === '已发布') actions.push(`<button class="btn btn-ghost btn-sm" data-action="seller-withdraw" data-id="${esc(p.id)}" type="button">下架</button>`);
            if (p.status === '待审核') actions.push('<span class="tag tag-yellow">等待管理员审核</span>');
            if (p.status === '已预约') actions.push(`<button class="btn btn-ghost btn-sm" data-action="seller-tab" data-tab="reservations" type="button">查看预约</button>`);
            return `<tr>
              <td><div class="cell-main">${categoryEmoji(p.category)} ${esc(p.title)}</div><div class="cell-sub">${esc(p.id)} · ${fmtTime(p.createdAt)}${p.rejectReason ? `<br>驳回原因：${esc(p.rejectReason)}` : ''}</div></td>
              <td><strong>${yuan(p.value)}</strong></td>
              <td><div>${esc(p.category)}</div><div class="cell-sub">${esc(p.condition)} · ${esc(p.campus)}</div></td>
              <td>${statusTag(p.status)}</td>
              <td><div style="display:flex;gap:6px;flex-wrap:wrap;">${actions.join('') || '—'}</div></td>
            </tr>`;
          }).join('') + `</tbody></table></div>`;
      }
    } else {
      const list = s.reservations;
      const rs = stats.reservationsByStatus || {};
      content = list.length ? list.map((r) => {
        let actions = '';
        if (r.status === '待确认') {
          actions += `<button class="btn btn-primary btn-sm" data-action="res-confirm" data-id="${esc(r.id)}" type="button">确认预约</button>`;
          actions += `<button class="btn btn-danger btn-sm" data-action="res-seller-reject" data-id="${esc(r.id)}" type="button">拒绝</button>`;
        }
        if (r.status === '已确认') {
          actions += `<button class="btn btn-ghost btn-sm" data-action="res-seller-cancel" data-id="${esc(r.id)}" type="button">取消预约</button>`;
        }
        return `<div class="item-card">
          <div class="item-icon">${statusTag(r.status)}</div>
          <div class="item-body">
            <div class="item-title">${esc(r.productTitle || r.productId)} · ${yuan(r.productValue)}</div>
            <div class="item-meta">预约 ${esc(r.id)} · 买家 ${esc(r.buyerName || '—')} · ${fmtTime(r.createdAt)}</div>
            <div class="item-meta">${r.note ? '买家留言：' + esc(r.note) + ' · ' : ''}${r.cancelReason ? '原因：' + esc(r.cancelReason) : ''}</div>
          </div>
          <div class="item-actions">${actions}</div>
        </div>`;
      }).join('') : `<div class="empty"><div class="empty-icon">📭</div><h3>暂无预约</h3><p>商品被买家预约后，会显示在这里等待您确认。</p></div>`;
      content = `<div class="notice notice-info">当前待确认 ${rs['待确认'] || 0} 条、已确认 ${rs['已确认'] || 0} 条、已完成 ${rs['已完成'] || 0} 条。</div>` + content;
    }
    main().innerHTML = `
      <div class="stats-grid">
        <div class="stat-card"><div class="label">商品总数</div><div class="value">${stats.totalProducts}</div><div class="sub">在售 ${ps['已发布'] || 0} · 待审核 ${ps['待审核'] || 0}</div></div>
        <div class="stat-card"><div class="label">有效预约</div><div class="value">${stats.activeReservations}</div><div class="sub">共 ${stats.totalReservations} 条预约</div></div>
        <div class="stat-card"><div class="label">已完成交易</div><div class="value">${stats.completedReservations}</div><div class="sub">确认完成的订单</div></div>
        <div class="stat-card"><div class="label">累计成交额</div><div class="value accent">${yuan(stats.completedSalesCents)}</div><div class="sub">按商品当前标价统计</div></div>
      </div>
      <div class="panel">
        <div class="panel-head">
          <div><h2>卖家工作台</h2><div class="sub">管理商品草稿、审核状态与预约；已发布商品修改关键信息前需先下架。</div></div>
          <button class="btn btn-primary" data-action="open-product-form" type="button">＋ 发布新商品</button>
        </div>
        <div class="tabs">
          <button class="tab ${tab === 'products' ? 'active' : ''}" data-action="seller-tab" data-tab="products" type="button">商品管理（${s.products.length}）</button>
          <button class="tab ${tab === 'reservations' ? 'active' : ''}" data-action="seller-tab" data-tab="reservations" type="button">预约管理（${s.reservations.length}）</button>
        </div>
        ${content}
      </div>`;
  }

  function openProductForm(product) {
    const meta = state.meta || { categories: [], conditions: [], campuses: [] };
    const editing = !!product;
    const locked = editing && product.status === '已发布';
    const p = product || { title: '', description: '', value: 0, category: meta.categories[0] || '其他', condition: meta.conditions[0] || '全新', campus: meta.campuses[0] || '鼓楼校区' };
    openModal({
      large: true,
      body: `
        <div class="modal-head"><h3>${editing ? '编辑商品' : '发布新商品'}</h3><button class="modal-close" data-action="close-modal" type="button">×</button></div>
        <div class="modal-body">
          <form data-form="productForm" data-id="${editing ? esc(product.id) : ''}">
            ${locked ? '<div class="notice notice-warn">该商品当前已发布：只能修改商品描述；如需修改标题、价格、分类、成色或校区，请先下架商品后再编辑并重新提交审核。</div>' : ''}
            <div class="field"><label>商品标题</label><input class="input" id="pfTitle" maxlength="80" value="${esc(p.title)}" ${locked ? 'readonly' : ''} required></div>
            <div class="form-row-3">
              <div class="field"><label>售价（元）</label><input class="input" id="pfPrice" type="number" min="0" max="10000" step="0.01" value="${(Number(p.value || 0) / 100).toFixed(2)}" ${locked ? 'readonly' : ''} required></div>
              <div class="field"><label>分类</label><select class="input" id="pfCategory" ${locked ? 'disabled' : ''}>${options(meta.categories, p.category)}</select></div>
              <div class="field"><label>成色</label><select class="input" id="pfCondition" ${locked ? 'disabled' : ''}>${options(meta.conditions, p.condition)}</select></div>
            </div>
            <div class="form-row">
              <div class="field"><label>交易校区</label><select class="input" id="pfCampus" ${locked ? 'disabled' : ''}>${options(meta.campuses, p.campus)}</select></div>
              <div class="field"><label>提示</label><div class="hint" style="padding-top:8px;">价格单位为元，支持两位小数；0 元表示免费赠送。提交审核后由管理员审核发布。</div></div>
            </div>
            <div class="field"><label>商品描述</label><textarea class="input" id="pfDescription" maxlength="1000" placeholder="描述一下商品的使用情况、配件、交易方式等">${esc(p.description || '')}</textarea></div>
            <div class="modal-foot">
              <button class="btn btn-ghost" data-action="close-modal" type="button">取消</button>
              ${editing ? `<button class="btn btn-primary" type="submit" value="save">保存修改</button>` : `<button class="btn btn-ghost" type="submit" name="action" value="draft">保存草稿</button><button class="btn btn-primary" type="submit" name="action" value="submit">提交审核</button>`}
            </div>
          </form>
        </div>`
    });
  }

  function openReservationActionModal(action, id, title, required) {
    openModal({
      body: `
        <div class="modal-head"><h3>${esc(title)}</h3><button class="modal-close" data-action="close-modal" type="button">×</button></div>
        <div class="modal-body">
          <form data-form="reservationActionForm" data-action-type="${esc(action)}" data-id="${esc(id)}" data-required="${required ? '1' : '0'}">
            <div class="field"><label>${required ? '取消理由（必填）' : '备注 / 理由（可选）'}</label><textarea class="input" id="raReason" maxlength="200" placeholder="${required ? '请说明取消已确认预约的原因' : '可以填写留言或原因'}"></textarea></div>
            <div class="modal-foot"><button class="btn btn-ghost" data-action="close-modal" type="button">取消</button><button class="btn btn-primary" type="submit">确认${esc(title)}</button></div>
          </form>
        </div>`
    });
  }

  // ------------------------------------------------------------------ 管理后台
  async function loadAdmin() {
    try {
      state.admin.stats = await request('/api/admin/stats');
    } catch (e) { toast(e.message, 'error'); }
    await loadAdminTab(state.admin.tab, true);
  }
  async function loadAdminTab(tab, skipStats) {
    try {
      if (tab === 'review') {
        const res = await request('/api/admin/products?status=' + encodeURIComponent('待审核'));
        state.admin.products = res.items || [];
      } else if (tab === 'products') {
        const q = state.admin.productStatus ? '?status=' + encodeURIComponent(state.admin.productStatus) : '';
        const res = await request('/api/admin/products' + q);
        state.admin.products = res.items || [];
      } else if (tab === 'reports') {
        const q = state.admin.reportStatus ? '?status=' + encodeURIComponent(state.admin.reportStatus) : '';
        const res = await request('/api/reports' + q);
        state.admin.reports = res.items || [];
      } else if (tab === 'accounts') {
        const res = await request('/v1/accounts');
        state.admin.accounts = res.items || [];
      } else if (tab === 'logs') {
        const params = new URLSearchParams();
        if (state.admin.logKeyword) params.set('keyword', state.admin.logKeyword);
        params.set('page', String((state.admin.logs && state.admin.logs.page) || 1));
        params.set('pageSize', '20');
        state.admin.logs = await request('/api/admin/logs?' + params.toString());
      }
    } catch (e) { toast(e.message, 'error'); }
  }
  function renderAdmin() {
    const a = state.admin;
    const stats = a.stats || { totalAccounts: 0, totalProducts: 0, productsByStatus: {}, pendingReports: 0, activeReservations: 0 };
    const ps = stats.productsByStatus || {};
    const tabs = [
      ['review', '商品审核'], ['products', '全部商品'], ['reports', '举报处理'],
      ['accounts', '账号管理'], ['logs', '操作日志']
    ];
    let content = '';
    if (a.tab === 'review') {
      content = a.products.length ? `<div class="table-wrap"><table class="table"><thead><tr><th>商品</th><th>卖家 / 时间</th><th>价格</th><th>信息</th><th>操作</th></tr></thead><tbody>` +
        a.products.map((p) => `<tr>
          <td><div class="cell-main">${categoryEmoji(p.category)} ${esc(p.title)}</div><div class="cell-sub">${esc(p.id)} · ${esc(p.description || '无描述').slice(0, 60)}</div></td>
          <td>${esc(p.sellerName || p.sellerId)}<div class="cell-sub">${fmtTime(p.createdAt)}</div></td>
          <td><strong>${yuan(p.value)}</strong></td>
          <td><div class="cell-sub">${esc(p.category)} · ${esc(p.condition)} · ${esc(p.campus)}</div></td>
          <td><div style="display:flex;gap:6px;flex-wrap:wrap;"><button class="btn btn-primary btn-sm" data-action="admin-approve" data-id="${esc(p.id)}" type="button">通过</button><button class="btn btn-danger btn-sm" data-action="admin-reject" data-id="${esc(p.id)}" type="button">驳回</button></div></td>
        </tr>`).join('') + `</tbody></table></div>` : `<div class="empty"><div class="empty-icon">✅</div><h3>暂无待审核商品</h3><p>卖家提交的新商品会出现在这里等待审核。</p></div>`;
    } else if (a.tab === 'products') {
      const statusList = ['', '草稿', '待审核', '审核未通过', '已发布', '已预约', '已售出', '已下架', '违规下架'];
      content = `
        <div style="display:flex;gap:10px;margin-bottom:14px;flex-wrap:wrap;">
          <select class="input" id="adminProductStatusSel" style="max-width:220px;"><option value="">全部状态</option>${statusList.filter(Boolean).map((s) => `<option value="${esc(s)}" ${a.productStatus === s ? 'selected' : ''}>${esc(s)}</option>`).join('')}</select>
          <span class="hint" style="align-self:center;">共 ${a.products.length} 件商品（仅展示通过 Web 卖家发布的商品）</span>
        </div>` + (a.products.length ? `<div class="table-wrap"><table class="table"><thead><tr><th>商品</th><th>卖家</th><th>价格</th><th>状态</th><th>最近更新</th></tr></thead><tbody>` +
          a.products.map((p) => `<tr><td><div class="cell-main">${categoryEmoji(p.category)} ${esc(p.title)}</div><div class="cell-sub">${esc(p.id)} · ${esc(p.category)} · ${esc(p.campus)}</div></td><td>${esc(p.sellerName || p.sellerId)}</td><td><strong>${yuan(p.value)}</strong></td><td>${statusTag(p.status)}${p.rejectReason ? `<div class="cell-sub">${esc(p.rejectReason)}</div>` : ''}</td><td class="cell-sub">${fmtTime(p.updatedAt)}</td></tr>`).join('') + `</tbody></table></div>` : `<div class="empty"><div class="empty-icon">📦</div><h3>暂无商品</h3></div>`);
    } else if (a.tab === 'reports') {
      const statusList = ['', '待处理', '已驳回', '已确认违规'];
      content = `
        <div style="display:flex;gap:10px;margin-bottom:14px;flex-wrap:wrap;">
          <select class="input" id="adminReportStatusSel" style="max-width:220px;"><option value="">全部状态</option>${statusList.filter(Boolean).map((s) => `<option value="${esc(s)}" ${a.reportStatus === s ? 'selected' : ''}>${esc(s)}</option>`).join('')}</select>
          <span class="hint" style="align-self:center;">共 ${a.reports.length} 条举报记录</span>
        </div>` + (a.reports.length ? a.reports.map((r) => `
          <div class="item-card">
            <div class="item-icon">${statusTag(r.status)}</div>
            <div class="item-body">
              <div class="item-title">${esc(r.productTitle || r.productId)} <span class="tag tag-red">${esc(r.reason)}</span></div>
              <div class="item-meta">举报编号 ${esc(r.id)} · 举报人 ${esc(r.reporterName || '—')} · ${fmtTime(r.createdAt)}</div>
              <div class="item-meta">${r.detail ? '说明：' + esc(r.detail) : '未填写补充说明'}${r.handlerName ? ` · 处理人 ${esc(r.handlerName)}${r.handleNote ? '（' + esc(r.handleNote) + '）' : ''}` : ''}</div>
            </div>
            <div class="item-actions">${r.status === '待处理' ? `<button class="btn btn-ghost btn-sm" data-action="report-dismiss" data-id="${esc(r.id)}" type="button">驳回举报</button><button class="btn btn-danger btn-sm" data-action="report-violation" data-id="${esc(r.id)}" type="button">确认违规</button>` : ''}</div>
          </div>`).join('') : `<div class="empty"><div class="empty-icon">🛡️</div><h3>暂无举报记录</h3><p>买家或卖家提交的举报会出现在这里。</p></div>`);
    } else if (a.tab === 'accounts') {
      content = `<div class="table-wrap"><table class="table"><thead><tr><th>账号</th><th>角色</th><th>状态</th><th>操作</th></tr></thead><tbody>` +
        a.accounts.map((acc) => {
          const self = state.user && acc.id === state.user.id;
          const initialAdmin = acc.displayName === '课程业务管理员';
          const locked = self || initialAdmin;
          return `<tr class="account-row" data-id="${esc(acc.id)}">
            <td><div class="cell-main">${esc(acc.displayName)} ${self ? '<span class="tag tag-blue">当前账号</span>' : ''}</div><div class="cell-sub">@${esc(acc.username)} · ${esc(acc.id)}</div></td>
            <td><select class="input acc-role" ${locked ? 'disabled' : ''}>${['buyer', 'seller', 'admin'].map((r) => `<option value="${r}" ${acc.role === r ? 'selected' : ''}>${roleLabel(r)}（${r}）</option>`).join('')}</select></td>
            <td><select class="input acc-status" ${locked ? 'disabled' : ''}><option value="active" ${acc.status === 'active' ? 'selected' : ''}>启用</option><option value="disabled" ${acc.status === 'disabled' ? 'selected' : ''}>停用</option></select></td>
            <td>${locked ? '<span class="tag tag-gray">受保护</span>' : `<button class="btn btn-primary btn-sm" data-action="account-save" data-id="${esc(acc.id)}" type="button">保存</button>`}</td>
          </tr>`;
        }).join('') + `</tbody></table></div>
        <div class="notice notice-info" style="margin-top:14px;">提示：将账号角色调整为 <strong>卖家（seller）</strong> 后，对方即可登录卖家工作台发布商品；停用卖家会级联下架其在售/待审核商品并取消有效预约。初始管理员和当前登录账号不可修改。</div>`;
    } else if (a.tab === 'logs') {
      const logs = a.logs || { items: [], total: 0, page: 1, pageSize: 20 };
      const totalPages = Math.max(1, Math.ceil(logs.total / logs.pageSize));
      content = `
        <form data-form="logFilterForm" style="display:flex;gap:8px;margin-bottom:14px;flex-wrap:wrap;">
          <input class="input" id="logKeyword" style="max-width:280px;" placeholder="搜索操作人、动作、对象或详情…" value="${esc(state.admin.logKeyword)}">
          <button class="btn btn-primary" type="submit">搜索</button>
          <button class="btn btn-ghost" type="button" data-action="log-reset">重置</button>
        </form>
        ${logs.items.length ? `<div class="table-wrap"><table class="table"><thead><tr><th>时间</th><th>操作人</th><th>动作</th><th>对象</th><th>详情</th></tr></thead><tbody>` +
          logs.items.map((l) => `<tr><td class="cell-sub">${fmtTime(l.createdAt)}</td><td>${esc(l.actorName)}</td><td><span class="tag tag-blue">${esc(l.action)}</span></td><td>${esc(l.targetType)} ${esc(l.targetId || '')}</td><td class="cell-sub">${esc(l.detail)}</td></tr>`).join('') + `</tbody></table></div>` : `<div class="empty"><div class="empty-icon">📝</div><h3>暂无操作日志</h3></div>`}
        ${logs.total > logs.pageSize ? `<div class="pagination"><button class="btn btn-ghost btn-sm" data-action="admin-log-page" data-page="${logs.page - 1}" ${logs.page <= 1 ? 'disabled' : ''} type="button">上一页</button><span>第 ${logs.page} / ${totalPages} 页 · 共 ${logs.total} 条</span><button class="btn btn-ghost btn-sm" data-action="admin-log-page" data-page="${logs.page + 1}" ${logs.page >= totalPages ? 'disabled' : ''} type="button">下一页</button></div>` : ''}`;
    }
    main().innerHTML = `
      <div class="stats-grid">
        <div class="stat-card"><div class="label">账号总数</div><div class="value">${stats.totalAccounts}</div><div class="sub">启用 ${(stats.accountsByStatus || {})['active'] || 0} 个</div></div>
        <div class="stat-card"><div class="label">Web 商品总数</div><div class="value">${stats.totalProducts}</div><div class="sub">已发布 ${ps['已发布'] || 0} · 已售出 ${ps['已售出'] || 0}</div></div>
        <div class="stat-card"><div class="label">待审核商品</div><div class="value accent">${ps['待审核'] || 0}</div><div class="sub">等待管理员处理</div></div>
        <div class="stat-card"><div class="label">待处理举报</div><div class="value accent">${stats.pendingReports}</div><div class="sub">有效预约 ${stats.activeReservations} 条</div></div>
      </div>
      <div class="panel">
        <div class="panel-head"><div><h2>管理后台</h2><div class="sub">审核商品、处理举报、管理账号与查看只追加的操作日志。</div></div></div>
        <div class="tabs">${tabs.map(([key, label]) => `<button class="tab ${a.tab === key ? 'active' : ''}" data-action="admin-tab" data-tab="${key}" type="button">${label}</button>`).join('')}</div>
        ${content}
      </div>`;
  }

  function openRejectModal(id) {
    openModal({
      body: `<div class="modal-head"><h3>驳回商品审核</h3><button class="modal-close" data-action="close-modal" type="button">×</button></div>
      <div class="modal-body"><form data-form="reviewRejectForm" data-id="${esc(id)}">
        <div class="field"><label>驳回理由（必填，卖家可见）</label><textarea class="input" id="reviewRejectReason" maxlength="200" required placeholder="例如：商品描述不完整，请补充图片与成色说明"></textarea></div>
        <div class="modal-foot"><button class="btn btn-ghost" data-action="close-modal" type="button">取消</button><button class="btn btn-danger" type="submit">确认驳回</button></div>
      </form></div>`
    });
  }
  function openReportHandleModal(id, action) {
    const isViolation = action === 'violation';
    openModal({
      body: `<div class="modal-head"><h3>${isViolation ? '确认违规并处理商品' : '驳回举报'}</h3><button class="modal-close" data-action="close-modal" type="button">×</button></div>
      <div class="modal-body">
        <div class="notice ${isViolation ? 'notice-danger' : 'notice-info'}">${isViolation ? '确认违规后：未售出商品将变为“违规下架”并取消有效预约；已售出商品只增加违规标记并隐藏。该操作会通知买卖双方并写入操作日志。' : '驳回举报后，商品保持当前状态不变，并通知举报人。'}</div>
        <form data-form="reportHandleForm" data-id="${esc(id)}" data-action-type="${esc(action)}">
          <div class="field"><label>处理说明（可选）</label><textarea class="input" id="reportHandleNote" maxlength="200" placeholder="填写处理备注"></textarea></div>
          <div class="modal-foot"><button class="btn btn-ghost" data-action="close-modal" type="button">取消</button><button class="btn ${isViolation ? 'btn-danger' : 'btn-primary'}" type="submit">确认</button></div>
        </form>
      </div>`
    });
  }

  // ------------------------------------------------------------------ 事件：点击
  document.addEventListener('click', async (event) => {
    const backdrop = event.target.closest('.modal-backdrop');
    if (backdrop && event.target === backdrop) { closeModal(); return; }
    const el = event.target.closest('[data-action]');
    if (!el) return;
    const action = el.dataset.action;
    if (action === 'backdrop-close') return;
    if (action === 'close-modal') { closeModal(); return; }
    try {
      if (action === 'nav') {
        closeModal();
        state.view = el.dataset.view || 'market';
        await refresh();
      } else if (action === 'open-auth') {
        openAuthModal(el.dataset.tab || 'login');
      } else if (action === 'auth-tab') {
        openAuthModal(el.dataset.tab);
      } else if (action === 'logout') {
        try { await request('/v1/auth/logout', { method: 'POST' }); } catch (e) { /* 忽略 */ }
        clearSession();
        closeModal();
        state.view = 'market';
        toast('已退出登录');
        await refresh();
      } else if (action === 'market-category') {
        state.market.category = el.dataset.value || '';
        state.market.page = 1;
        await loadMarket(); renderMarket(); renderShell();
      } else if (action === 'market-reset') {
        state.market = { keyword: '', category: '', campus: '', condition: '', minPrice: '', maxPrice: '', sort: 'newest', page: 1 };
        await loadMarket(); renderMarket();
      } else if (action === 'market-page') {
        const page = Number(el.dataset.page || 1);
        if (page >= 1) { state.market.page = page; await loadMarket(); renderMarket(); }
      } else if (action === 'product-detail') {
        await openProductModal(el.dataset.id);
      } else if (action === 'open-reserve-modal') {
        openReserveModal(el.dataset.id);
      } else if (action === 'open-report-modal') {
        openReportModal(el.dataset.id);
      } else if (action === 'open-product-form') {
        openProductForm(null);
      } else if (action === 'seller-tab') {
        state.seller.tab = el.dataset.tab || 'products';
        await loadSeller();
        renderSeller();
      } else if (action === 'seller-edit') {
        let product = state.seller.products.find((p) => p.id === el.dataset.id);
        if (!product) {
          try { product = await request('/api/products/' + encodeURIComponent(el.dataset.id)); } catch (e) { toast(e.message, 'error'); return; }
        }
        openProductForm(product);
      } else if (action === 'seller-submit') {
        await request('/api/products/' + encodeURIComponent(el.dataset.id) + '/submit', { method: 'POST' });
        toast('已提交审核，请等待管理员处理', 'success');
        await loadSeller(); renderSeller();
      } else if (action === 'seller-withdraw') {
        await request('/api/products/' + encodeURIComponent(el.dataset.id) + '/withdraw', { method: 'POST' });
        toast('商品已下架', 'success');
        await loadSeller(); renderSeller();
      } else if (action === 'seller-delete') {
        if (!window.confirm('确定删除该商品吗？删除后不可恢复。')) return;
        await request('/api/products/' + encodeURIComponent(el.dataset.id), { method: 'DELETE' });
        toast('商品已删除', 'success');
        await loadSeller(); renderSeller();
      } else if (action === 'res-confirm') {
        await request('/api/reservations/' + encodeURIComponent(el.dataset.id) + '/confirm', { method: 'POST' });
        toast('已确认预约，请与买家完成线下交易', 'success');
        await loadSeller(); renderSeller(); refreshNotifications();
      } else if (action === 'res-seller-reject') {
        openReservationActionModal('reject', el.dataset.id, '拒绝预约', false);
      } else if (action === 'res-seller-cancel') {
        openReservationActionModal('cancel', el.dataset.id, '取消预约', true);
      } else if (action === 'res-cancel-buyer') {
        openReservationActionModal('cancel', el.dataset.id, '取消预约', false);
      } else if (action === 'res-complete') {
        if (!window.confirm('确认已经完成线下交易吗？确认后商品将标记为已售出。')) return;
        await request('/api/reservations/' + encodeURIComponent(el.dataset.id) + '/complete', { method: 'POST' });
        toast('交易已完成，感谢使用拾光集市！', 'success');
        await loadReservations(); renderReservations(); refreshNotifications();
      } else if (action === 'admin-tab') {
        state.admin.tab = el.dataset.tab || 'review';
        await loadAdminTab(state.admin.tab);
        renderAdmin();
      } else if (action === 'admin-approve') {
        await request('/api/admin/products/' + encodeURIComponent(el.dataset.id) + '/review', { method: 'POST', body: { decision: 'approve', reason: '' } });
        toast('商品审核通过并已上架', 'success');
        await loadAdmin(); renderAdmin(); refreshNotifications();
      } else if (action === 'admin-reject') {
        openRejectModal(el.dataset.id);
      } else if (action === 'report-dismiss') {
        openReportHandleModal(el.dataset.id, 'dismiss');
      } else if (action === 'report-violation') {
        openReportHandleModal(el.dataset.id, 'violation');
      } else if (action === 'account-save') {
        const row = el.closest('.account-row');
        const role = row.querySelector('.acc-role').value;
        const status = row.querySelector('.acc-status').value;
        await request('/v1/accounts/' + encodeURIComponent(el.dataset.id) + '/access', { method: 'PUT', body: { role, status } });
        toast('账号权限已更新', 'success');
        await loadAdminTab('accounts'); renderAdmin();
      } else if (action === 'notification-read') {
        await request('/api/notifications/' + encodeURIComponent(el.dataset.id) + '/read', { method: 'POST' });
        await loadNotifications(); renderNotifications();
      } else if (action === 'notifications-read-all') {
        await request('/api/notifications/read-all', { method: 'POST' });
        await loadNotifications(); renderNotifications();
      } else if (action === 'admin-log-page') {
        state.admin.logs.page = Number(el.dataset.page || 1);
        await loadAdminTab('logs'); renderAdmin();
      } else if (action === 'log-reset') {
        state.admin.logKeyword = '';
        state.admin.logs.page = 1;
        await loadAdminTab('logs'); renderAdmin();
      }
    } catch (err) {
      toast(err.message || '操作失败', 'error');
    }
  });

  // 下拉筛选联动
  document.addEventListener('change', async (event) => {
    const target = event.target;
    if (!target) return;
    try {
      if (target.id === 'adminProductStatusSel') {
        state.admin.productStatus = target.value;
        await loadAdminTab('products'); renderAdmin();
      } else if (target.id === 'adminReportStatusSel') {
        state.admin.reportStatus = target.value;
        await loadAdminTab('reports'); renderAdmin();
      }
    } catch (e) { toast(e.message, 'error'); }
  });

  // ------------------------------------------------------------------ 事件：表单提交
  document.addEventListener('submit', async (event) => {
    event.preventDefault();
    const form = event.target;
    const kind = form.dataset.form;
    if (!kind) return;
    const val = (id) => { const el = $(id); return el ? el.value : ''; };
    try {
      if (kind === 'setupForm') {
        const token = val('setupToken').trim();
        const username = val('setupUsername').trim();
        const password = val('setupPassword');
        if (password !== val('setupPassword2')) { toast('两次输入的密码不一致', 'error'); return; }
        await request('/v1/bootstrap', { method: 'POST', token, body: { username, password }, noAuthReset: true });
        const result = await request('/v1/auth/login', { method: 'POST', token: null, body: { username, password }, noAuthReset: true });
        saveSession(result);
        state.ready = await request('/v1/ready', { token: null, noAuthReset: true });
        toast('初始化成功，欢迎使用拾光集市！', 'success');
        state.view = 'market';
        await refresh();
        refreshNotifications();
      } else if (kind === 'loginForm') {
        const username = val('loginUsername').trim();
        const password = val('loginPassword');
        const result = await request('/v1/auth/login', { method: 'POST', token: null, body: { username, password }, noAuthReset: true });
        saveSession(result);
        closeModal();
        toast('登录成功，欢迎回来 ' + result.user.displayName, 'success');
        state.view = 'market';
        await refresh();
        refreshNotifications();
      } else if (kind === 'registerForm') {
        const username = val('regUsername').trim();
        const password = val('regPassword');
        if (password !== val('regPassword2')) { toast('两次输入的密码不一致', 'error'); return; }
        const body = { username, password };
        const displayName = val('regDisplayName').trim();
        if (displayName) body.displayName = displayName;
        await request('/v1/accounts', { method: 'POST', token: null, body, noAuthReset: true });
        const result = await request('/v1/auth/login', { method: 'POST', token: null, body: { username, password }, noAuthReset: true });
        saveSession(result);
        closeModal();
        toast('注册成功，已自动登录（当前角色：买家）', 'success');
        state.view = 'market';
        await refresh();
        refreshNotifications();
      } else if (kind === 'marketFilterForm') {
        const m = state.market;
        m.keyword = val('marketKeyword').trim();
        m.campus = val('marketCampus');
        m.condition = val('marketCondition');
        m.minPrice = val('marketMin').trim();
        m.maxPrice = val('marketMax').trim();
        m.sort = val('marketSort') || 'newest';
        if (m.minPrice !== '' && m.maxPrice !== '' && Number(m.minPrice) > Number(m.maxPrice)) { toast('最低价不能高于最高价', 'error'); return; }
        m.page = 1;
        await loadMarket(); renderMarket();
      } else if (kind === 'productForm') {
        const id = form.dataset.id;
        const editing = !!id;
        const existing = editing ? state.seller.products.find((p) => p.id === id) : null;
        const locked = editing && existing && existing.status === '已发布';
        const priceRaw = Number(val('pfPrice'));
        if (!Number.isFinite(priceRaw) || priceRaw < 0 || priceRaw > 10000) { toast('请输入 0～10000 元之间的有效价格', 'error'); return; }
        const value = Math.round(priceRaw * 100);
        const description = val('pfDescription');
        if (editing) {
          const payload = locked ? { description } : {
            title: val('pfTitle').trim(), value, category: val('pfCategory'),
            condition: val('pfCondition'), campus: val('pfCampus'), description
          };
          await request('/api/products/' + encodeURIComponent(id), { method: 'PATCH', body: payload });
          toast('商品信息已保存', 'success');
        } else {
          const action = (event.submitter && event.submitter.value) || 'submit';
          await request('/api/products', {
            method: 'POST',
            body: {
              title: val('pfTitle').trim(), value, category: val('pfCategory'),
              condition: val('pfCondition'), campus: val('pfCampus'), description, action
            }
          });
          toast(action === 'draft' ? '草稿已保存' : '已提交审核，请等待管理员处理', 'success');
        }
        closeModal();
        await loadSeller(); renderSeller();
      } else if (kind === 'reserveForm') {
        const id = form.dataset.id;
        const note = val('reserveNote').trim();
        await request('/api/products/' + encodeURIComponent(id) + '/reservations', { method: 'POST', body: { note } });
        closeModal();
        toast('预约成功！请在“我的预约”中查看进度', 'success');
        await refresh();
        refreshNotifications();
      } else if (kind === 'reportForm') {
        const id = form.dataset.id;
        await request('/api/products/' + encodeURIComponent(id) + '/reports', {
          method: 'POST', body: { reason: val('reportReason'), detail: val('reportDetail').trim() }
        });
        closeModal();
        toast('举报已提交，感谢您维护校园交易环境', 'success');
      } else if (kind === 'reservationActionForm') {
        const actionType = form.dataset.actionType;
        const id = form.dataset.id;
        const required = form.dataset.required === '1';
        const reason = val('raReason').trim();
        if (required && !reason) { toast('请填写理由', 'error'); return; }
        await request('/api/reservations/' + encodeURIComponent(id) + '/' + actionType, { method: 'POST', body: { reason } });
        closeModal();
        toast(actionType === 'reject' ? '已拒绝预约' : '预约已取消', 'success');
        if (state.view === 'seller') { await loadSeller(); renderSeller(); }
        else if (state.view === 'reservations') { await loadReservations(); renderReservations(); }
        refreshNotifications();
      } else if (kind === 'reviewRejectForm') {
        const reason = val('reviewRejectReason').trim();
        if (!reason) { toast('请填写驳回理由', 'error'); return; }
        await request('/api/admin/products/' + encodeURIComponent(form.dataset.id) + '/review', { method: 'POST', body: { decision: 'reject', reason } });
        closeModal();
        toast('已驳回商品审核', 'success');
        await loadAdmin(); renderAdmin(); refreshNotifications();
      } else if (kind === 'reportHandleForm') {
        const note = val('reportHandleNote').trim();
        await request('/api/reports/' + encodeURIComponent(form.dataset.id) + '/handle', {
          method: 'POST', body: { action: form.dataset.actionType, note }
        });
        closeModal();
        toast('举报处理完成', 'success');
        await loadAdmin(); renderAdmin(); refreshNotifications();
      } else if (kind === 'logFilterForm') {
        state.admin.logKeyword = val('logKeyword').trim();
        state.admin.logs.page = 1;
        await loadAdminTab('logs'); renderAdmin();
      }
    } catch (err) {
      toast(err.message || '操作失败', 'error');
    }
  });

  window.addEventListener('DOMContentLoaded', boot);
})();
