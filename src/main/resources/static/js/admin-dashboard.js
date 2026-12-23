/* SupportFlow Admin Dashboard */
(function () {
  const SF = window.SupportFlow;

  async function loadStats() {
    try {
      const s = await SF.apiFetch('/api/admin/stats');
      document.getElementById('st-total').textContent = s.totalConversations;
      document.getElementById('st-waiting').textContent = s.waitingConversations;
      document.getElementById('st-active').textContent = s.activeConversations;
      document.getElementById('st-messages').textContent = s.totalMessages;
      document.getElementById('st-agents').textContent = `${s.onlineAgents} / ${s.totalAgents}`;
      document.getElementById('st-avg-reply').textContent = s.averageFirstResponseSeconds > 0 ? `${s.averageFirstResponseSeconds}s` : '—';
      document.getElementById('st-rating').textContent = s.averageRating > 0 ? `${s.averageRating} / 5` : '—';

      const total = Math.max(s.totalConversations || 0, 1);
      document.getElementById('bar-waiting').style.width = `${Math.round((s.waitingConversations * 100) / total)}%`;
      document.getElementById('bar-active').style.width = `${Math.round((s.activeConversations * 100) / total)}%`;
      document.getElementById('bar-closed').style.width = `${Math.round((s.closedConversations * 100) / total)}%`;
      document.getElementById('bar-waiting-val').textContent = s.waitingConversations;
      document.getElementById('bar-active-val').textContent = s.activeConversations;
      document.getElementById('bar-closed-val').textContent = s.closedConversations;
    } catch (e) {
      SF.showToast(e.message, 'error');
    }
  }

  async function loadAgents() {
    try {
      const agents = await SF.apiFetch('/api/admin/agents');
      const tbody = document.getElementById('agents-tbody');
      if (!agents.length) {
        tbody.innerHTML = `<tr><td colspan="5" class="text-muted">Chưa có nhân viên nào.</td></tr>`;
        return;
      }
      tbody.innerHTML = agents.map(a => `
        <tr>
          <td class="fw-600">${SF.escapeHtml(a.fullName)}</td>
          <td>${SF.escapeHtml(a.username)}</td>
          <td>${SF.escapeHtml(a.email)}</td>
          <td>
            <span class="badge ${a.online ? 'badge-active' : 'badge-closed'}">${a.online ? 'Online' : 'Offline'}</span>
            ${!a.active ? '<span class="badge" style="background:var(--danger-soft);color:var(--danger);">Đã khóa</span>' : ''}
          </td>
          <td>
            <button type="button" class="btn btn-secondary btn-sm toggle-active-btn" data-id="${a.id}" data-active="${!a.active}">
              ${a.active ? 'Khóa' : 'Mở khóa'}
            </button>
          </td>
        </tr>`).join('');
    } catch (e) {
      SF.showToast(e.message, 'error');
    }
  }

  async function loadRecentConversations() {
    try {
      const convs = await SF.apiFetch('/api/conversations');
      const tbody = document.getElementById('convs-tbody');
      if (!convs.length) {
        tbody.innerHTML = `<tr><td colspan="6" class="text-muted">Chưa có cuộc hội thoại nào.</td></tr>`;
        return;
      }
      tbody.innerHTML = convs.slice(0, 20).map(c => `
        <tr>
          <td>#${c.id}</td>
          <td class="fw-600">${SF.escapeHtml(c.subject)}</td>
          <td>${SF.escapeHtml(c.customer.fullName)}</td>
          <td>${c.agent ? SF.escapeHtml(c.agent.fullName) : '<span class="text-muted">Chưa nhận</span>'}</td>
          <td><span class="badge ${SF.statusBadgeClass(c.status)}">${SF.statusLabel(c.status)}</span></td>
          <td class="text-muted">${SF.formatDateTime(c.lastMessageAt)}</td>
        </tr>`).join('');
    } catch (e) {
      SF.showToast(e.message, 'error');
    }
  }

  document.getElementById('agents-tbody').addEventListener('click', async ev => {
    const btn = ev.target.closest('.toggle-active-btn');
    if (!btn) return;
    const id = Number(btn.dataset.id);
    const active = btn.dataset.active === 'true';
    try {
      await SF.apiFetch(`/api/admin/users/${id}/active`, {
        method: 'PATCH',
        body: JSON.stringify({ active })
      });
      SF.showToast(active ? 'Đã mở khóa tài khoản nhân viên.' : 'Đã khóa tài khoản nhân viên.', 'success');
      loadAgents();
    } catch (e) {
      SF.showToast(e.message, 'error');
    }
  });

  document.getElementById('create-agent-form').addEventListener('submit', async ev => {
    ev.preventDefault();
    const body = {
      username: document.getElementById('new-agent-username').value.trim(),
      fullName: document.getElementById('new-agent-fullname').value.trim(),
      email: document.getElementById('new-agent-email').value.trim(),
      password: document.getElementById('new-agent-password').value
    };
    try {
      await SF.apiFetch('/api/admin/agents', { method: 'POST', body: JSON.stringify(body) });
      ev.target.reset();
      SF.showToast('Đã tạo tài khoản nhân viên mới!', 'success');
      loadAgents();
      loadStats();
    } catch (e) {
      SF.showToast(e.message, 'error');
    }
  });

  document.getElementById('admin-refresh-btn').addEventListener('click', () => {
    loadStats();
    loadAgents();
    loadRecentConversations();
  });

  loadStats();
  loadAgents();
  loadRecentConversations();
})();
