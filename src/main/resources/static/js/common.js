/* SupportFlow Shared Utilities: CSRF API, XSS-safe rendering, VN timezone, STOMP client with reconnect */
window.SupportFlow = (function () {
  const VN_TZ = 'Asia/Ho_Chi_Minh';
  const timeFmt = new Intl.DateTimeFormat('vi-VN', {
    timeZone: VN_TZ,
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  });
  const dateTimeFmt = new Intl.DateTimeFormat('vi-VN', {
    timeZone: VN_TZ,
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  });

  function getCookie(name) {
    const match = document.cookie.match(new RegExp('(?:^|; )' + name + '=([^;]*)'));
    return match ? decodeURIComponent(match[1]) : null;
  }

  function getCsrfToken() {
    return getCookie('XSRF-TOKEN') || document.querySelector('meta[name="_csrf"]')?.content || '';
  }

  async function apiFetch(url, options = {}) {
    const headers = new Headers(options.headers || {});
    const method = (options.method || 'GET').toUpperCase();
    if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
      const csrf = getCsrfToken();
      if (csrf) headers.set('X-XSRF-TOKEN', csrf);
    }
    if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
      headers.set('Content-Type', 'application/json');
    }
    const resp = await fetch(url, { ...options, headers, credentials: 'same-origin' });
    if (!resp.ok) {
      let msg = `Lỗi HTTP ${resp.status}`;
      try {
        const err = await resp.json();
        if (err && err.message) msg = err.message;
      } catch (_) {}
      const e = new Error(msg);
      e.status = resp.status;
      throw e;
    }
    const ct = resp.headers.get('content-type') || '';
    if (ct.includes('application/json')) return resp.json();
    return resp.text();
  }

  function escapeHtml(str) {
    if (str == null) return '';
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function formatTime(iso) {
    if (!iso) return '';
    try { return timeFmt.format(new Date(iso)); } catch { return ''; }
  }

  function formatDateTime(iso) {
    if (!iso) return '';
    try { return dateTimeFmt.format(new Date(iso)); } catch { return ''; }
  }

  function initials(fullName) {
    if (!fullName) return '?';
    const parts = fullName.trim().split(/\s+/);
    if (parts.length === 1) return parts[0].substring(0, 2).toUpperCase();
    return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
  }

  function uuid() {
    if (window.crypto && crypto.randomUUID) return crypto.randomUUID();
    return 'msg-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10);
  }

  function statusLabel(status) {
    switch (status) {
      case 'WAITING': return 'Đang chờ';
      case 'ACTIVE': return 'Đang hỗ trợ';
      case 'CLOSED': return 'Đã kết thúc';
      default: return status || '';
    }
  }

  function statusBadgeClass(status) {
    switch (status) {
      case 'WAITING': return 'badge-waiting';
      case 'ACTIVE': return 'badge-active';
      default: return 'badge-closed';
    }
  }

  function showToast(message, type = 'info') {
    let container = document.getElementById('sf-toast-container');
    if (!container) {
      container = document.createElement('div');
      container.id = 'sf-toast-container';
      container.className = 'toast-container';
      document.body.appendChild(container);
    }
    const toast = document.createElement('div');
    toast.className = `toast toast-${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => {
      toast.style.opacity = '0';
      toast.style.transition = 'opacity 0.25s ease';
      setTimeout(() => toast.remove(), 260);
    }, 3600);
  }

  function initTheme() {
    const saved = localStorage.getItem('sf-theme') || 'light';
    document.documentElement.setAttribute('data-theme', saved);
  }

  function toggleTheme() {
    const current = document.documentElement.getAttribute('data-theme') || 'light';
    const next = current === 'dark' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', next);
    localStorage.setItem('sf-theme', next);
  }

  /**
   * Creates a managed STOMP-over-WebSocket client with heartbeat, auto-reconnect,
   * and clean re-subscription on reconnect (prevents duplicate subscriptions).
   */
  function createStompManager({ onStateChange, onConnected }) {
    const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const brokerURL = `${proto}//${window.location.host}/ws`;
    let activeSubs = [];

    const client = new StompJs.Client({
      brokerURL,
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      debug: () => {}
    });

    function clearSubs() {
      activeSubs.forEach(s => {
        try { s.unsubscribe(); } catch (_) {}
      });
      activeSubs = [];
    }

    client.onConnect = () => {
      clearSubs();
      onStateChange && onStateChange('connected');
      onConnected && onConnected({
        subscribe(dest, cb) {
          const sub = client.subscribe(dest, frame => {
            let body = null;
            try { body = JSON.parse(frame.body); } catch (_) { body = frame.body; }
            cb(body, frame);
          });
          activeSubs.push(sub);
          return sub;
        }
      });
    };

    client.onWebSocketClose = () => {
      clearSubs();
      onStateChange && onStateChange('reconnecting');
    };

    client.onStompError = frame => {
      console.error('STOMP error:', frame.headers['message']);
      onStateChange && onStateChange('disconnected');
    };

    client.onDisconnect = () => {
      clearSubs();
      onStateChange && onStateChange('disconnected');
    };

    return {
      activate: () => client.activate(),
      deactivate: () => client.deactivate(),
      publish: (destination, payload) => {
        if (!client.connected) return false;
        client.publish({ destination, body: JSON.stringify(payload) });
        return true;
      },
      isConnected: () => client.connected
    };
  }

  function updateConnPill(el, state) {
    if (!el) return;
    el.classList.remove('connected', 'reconnecting', 'disconnected');
    el.classList.add(state);
    const label = el.querySelector('.conn-label');
    if (!label) return;
    if (state === 'connected') label.textContent = 'Trực tuyến';
    else if (state === 'reconnecting') label.textContent = 'Đang kết nối lại...';
    else label.textContent = 'Mất kết nối';
  }

  function confirmModal(title, message, confirmLabel = 'Xác nhận', isDanger = true) {
    return new Promise(resolve => {
      const backdrop = document.createElement('div');
      backdrop.className = 'modal-backdrop';
      backdrop.innerHTML = `
        <div class="modal-card" role="dialog" aria-modal="true">
          <div class="fw-700" style="font-size:16px;margin-bottom:8px;">${escapeHtml(title)}</div>
          <div class="text-sm text-muted" style="margin-bottom:18px;">${escapeHtml(message)}</div>
          <div class="flex justify-end gap-2" style="justify-content:flex-end;">
            <button type="button" class="btn btn-secondary btn-sm" data-action="cancel">Hủy</button>
            <button type="button" class="btn ${isDanger ? 'btn-danger' : 'btn-primary'} btn-sm" data-action="ok">${escapeHtml(confirmLabel)}</button>
          </div>
        </div>`;
      const cleanup = val => {
        backdrop.remove();
        resolve(val);
      };
      backdrop.addEventListener('click', ev => {
        const action = ev.target.closest('button')?.dataset.action;
        if (action === 'ok') cleanup(true);
        else if (action === 'cancel' || ev.target === backdrop) cleanup(false);
      });
      document.body.appendChild(backdrop);
    });
  }

  initTheme();

  return {
    apiFetch,
    escapeHtml,
    formatTime,
    formatDateTime,
    initials,
    uuid,
    statusLabel,
    statusBadgeClass,
    showToast,
    confirmModal,
    toggleTheme,
    createStompManager,
    updateConnPill
  };
})();
