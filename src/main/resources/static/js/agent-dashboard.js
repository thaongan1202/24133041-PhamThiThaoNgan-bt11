/* SupportFlow 3-Column Agent Dashboard */
(function () {
  const SF = window.SupportFlow;
  const currentUser = window.SF_USER;
  if (!currentUser) return;

  const EMOJIS = ['😊', '👍', '❤️', '🙏', '✅', '📦', '🎉', '👌', '😄', '💬'];

  let conversations = [];
  let quickReplies = [];
  let activeConvId = null;
  let messages = [];
  let seenIds = new Set();
  let seenClientIds = new Set();
  let lastMessageId = 0;
  let statusFilter = 'ALL';
  let searchQuery = '';
  let page = 0;
  let hasMore = false;
  let typingTimer = null;
  let remoteTypingTimer = null;
  let isSendingTyping = false;
  let onlineUsernames = new Set();

  // DOM refs
  const shellEl = document.getElementById('agent-shell');
  const connPill = document.getElementById('ag-conn-pill');
  const convListEl = document.getElementById('ag-conv-list');
  const waitingCountEl = document.getElementById('ag-waiting-count');
  const searchInput = document.getElementById('ag-search');
  const workspaceEmpty = document.getElementById('ag-empty');
  const workspaceActive = document.getElementById('ag-workspace-active');
  const wsTitle = document.getElementById('ag-ws-title');
  const wsSubtitle = document.getElementById('ag-ws-subtitle');
  const wsStatusBadge = document.getElementById('ag-ws-status');
  const acceptBtn = document.getElementById('ag-accept-btn');
  const closeBtn = document.getElementById('ag-close-btn');
  const exportBtn = document.getElementById('ag-export-btn');
  const messagesEl = document.getElementById('ag-messages');
  const loadMoreBtn = document.getElementById('ag-load-more');
  const typingEl = document.getElementById('ag-typing');
  const composerWrap = document.getElementById('ag-composer-wrap');
  const acceptNotice = document.getElementById('ag-accept-notice');
  const closedNotice = document.getElementById('ag-closed-notice');
  const msgInput = document.getElementById('ag-msg-input');
  const sendBtn = document.getElementById('ag-send-btn');
  const qrPopover = document.getElementById('ag-qr-popover');
  const emojiPanel = document.getElementById('ag-emoji-panel');
  const infoPanel = document.getElementById('ag-info-panel');

  if (emojiPanel) {
    emojiPanel.innerHTML = EMOJIS.map(e => `<button type="button" class="emoji-btn" data-emoji="${e}">${e}</button>`).join('');
    emojiPanel.addEventListener('click', ev => {
      const btn = ev.target.closest('.emoji-btn');
      if (!btn) return;
      msgInput.value += btn.dataset.emoji;
      msgInput.focus();
      emojiPanel.classList.add('hidden');
    });
  }

  const stomp = SF.createStompManager({
    onStateChange(state) {
      SF.updateConnPill(connPill, state);
      sendBtn.disabled = state !== 'connected';
    },
    onConnected(sub) {
      sub.subscribe('/user/queue/messages', onIncomingMessage);
      sub.subscribe('/user/queue/typing', onIncomingTyping);
      sub.subscribe('/user/queue/receipts', onIncomingReceipt);
      sub.subscribe('/user/queue/conversations', onConversationEvent);
      sub.subscribe('/user/queue/errors', err => SF.showToast(err.message || 'Lỗi gửi tin nhắn', 'error'));
      sub.subscribe('/topic/agent.queue', onAgentQueueEvent);
      sub.subscribe('/topic/presence', onPresenceEvent);

      if (activeConvId && lastMessageId > 0) {
        syncMissedMessages(activeConvId);
      }
      refreshPresence();
    }
  });

  function findConv(id) {
    return conversations.find(c => c.id === id) || null;
  }

  async function refreshPresence() {
    try {
      const p = await SF.apiFetch('/api/auth/presence');
      onlineUsernames = new Set(p.onlineUsernames || []);
      renderConversationList();
      if (activeConvId) renderInfoPanel(findConv(activeConvId));
    } catch (_) {}
  }

  function onPresenceEvent(evt) {
    onlineUsernames = new Set(evt.onlineUsernames || []);
    conversations.forEach(c => {
      c.customer.online = onlineUsernames.has(c.customer.username);
      if (c.agent) c.agent.online = onlineUsernames.has(c.agent.username);
    });
    renderConversationList();
    if (activeConvId) renderInfoPanel(findConv(activeConvId));
  }

  async function loadConversations() {
    const params = new URLSearchParams();
    if (statusFilter !== 'ALL') params.set('status', statusFilter);
    if (searchQuery) params.set('search', searchQuery);
    try {
      conversations = await SF.apiFetch(`/api/conversations?${params.toString()}`);
      renderConversationList();
      updateWaitingCounter();
    } catch (e) {
      SF.showToast(e.message, 'error');
    }
  }

  async function loadQuickReplies() {
    try {
      quickReplies = await SF.apiFetch('/api/quick-replies');
      renderQuickReplies();
    } catch (_) {}
  }

  function renderQuickReplies() {
    if (!quickReplies.length) {
      qrPopover.innerHTML = `<div class="text-sm text-muted" style="padding:8px;">Chưa có mẫu trả lời nhanh.</div>`;
      return;
    }
    qrPopover.innerHTML = quickReplies.map(q => `
      <button type="button" class="popover-item" data-content="${SF.escapeHtml(q.content)}">
        <div class="flex justify-between items-center">
          <span class="fw-600 text-sm">${SF.escapeHtml(q.title)}</span>
          <span class="text-xs text-muted">${SF.escapeHtml(q.shortcut)}</span>
        </div>
        <div class="text-xs text-muted truncate">${SF.escapeHtml(q.content)}</div>
      </button>`).join('');
  }

  function updateWaitingCounter() {
    const count = conversations.filter(c => c.status === 'WAITING').length;
    waitingCountEl.textContent = count;
    waitingCountEl.classList.toggle('hidden', count === 0);
  }

  function renderConversationList() {
    const filtered = conversations.filter(c => {
      if (statusFilter !== 'ALL' && c.status !== statusFilter) return false;
      if (searchQuery) {
        const q = searchQuery.toLowerCase();
        const hay = `${c.subject} ${c.orderCode || ''} ${c.customer.fullName} ${c.lastMessagePreview || ''}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });

    if (!filtered.length) {
      convListEl.innerHTML = `<div class="empty-state text-sm">Không có cuộc hội thoại nào.</div>`;
      return;
    }

    convListEl.innerHTML = filtered.map(c => {
      const online = onlineUsernames.has(c.customer.username) || c.customer.online;
      const unread = c.unreadAgentCount || 0;
      const isActive = c.id === activeConvId;
      return `
        <button type="button" class="conv-item ${isActive ? 'active' : ''}" data-id="${c.id}">
          <div class="avatar" style="background:${SF.escapeHtml(c.customer.avatarColor)}">
            ${SF.escapeHtml(SF.initials(c.customer.fullName))}
            <span class="presence-dot ${online ? 'online' : ''}"></span>
          </div>
          <div class="conv-item-main">
            <div class="conv-item-top">
              <span class="fw-600 truncate">${SF.escapeHtml(c.customer.fullName)}</span>
              <span class="text-xs text-muted">${SF.formatTime(c.lastMessageAt)}</span>
            </div>
            <div class="text-xs fw-600 truncate" style="color: var(--text-secondary);">${SF.escapeHtml(c.subject)}</div>
            <div class="conv-item-preview truncate">${SF.escapeHtml(c.lastMessagePreview || '')}</div>
            <div class="flex items-center justify-between" style="margin-top:4px;">
              <span class="badge ${SF.statusBadgeClass(c.status)}">${SF.statusLabel(c.status)}</span>
              ${unread > 0 ? `<span class="badge badge-unread">${unread}</span>` : ''}
            </div>
          </div>
        </button>`;
    }).join('');
  }

  async function selectConversation(id) {
    activeConvId = id;
    shellEl.classList.add('has-active');
    messages = [];
    seenIds = new Set();
    seenClientIds = new Set();
    lastMessageId = 0;
    page = 0;
    hasMore = false;
    typingEl.textContent = '';

    const conv = findConv(id);
    if (!conv) return;

    workspaceEmpty.classList.add('hidden');
    workspaceActive.classList.remove('hidden');
    renderConversationList();
    updateWorkspaceHeader(conv);
    renderInfoPanel(conv);

    messagesEl.innerHTML = `<div class="empty-state text-sm">Đang tải lịch sử hội thoại...</div>`;
    try {
      const res = await SF.apiFetch(`/api/conversations/${id}/messages?page=0&size=30`);
      messages = res.messages || [];
      hasMore = !!res.hasMore;
      loadMoreBtn.classList.toggle('hidden', !hasMore);
      messages.forEach(m => {
        seenIds.add(m.id);
        if (m.clientMessageId) seenClientIds.add(m.clientMessageId);
        if (m.id > lastMessageId) lastMessageId = m.id;
      });
      renderMessages(true);
      if (conv.status === 'ACTIVE') {
        markRead(id);
      }
    } catch (e) {
      messagesEl.innerHTML = `<div class="empty-state text-sm" style="color:var(--danger);">${SF.escapeHtml(e.message)}</div>`;
    }
  }

  function updateWorkspaceHeader(conv) {
    wsTitle.textContent = conv.customer.fullName;
    wsSubtitle.textContent = `${conv.subject}${conv.orderCode ? ' · ' + conv.orderCode : ''}`;
    wsStatusBadge.className = `badge ${SF.statusBadgeClass(conv.status)}`;
    wsStatusBadge.textContent = SF.statusLabel(conv.status);

    const isWaiting = conv.status === 'WAITING';
    const isClosed = conv.status === 'CLOSED';
    const isMyActive = conv.status === 'ACTIVE' && (conv.agent?.username === currentUser.username || currentUser.role === 'ADMIN');

    acceptBtn.classList.toggle('hidden', !isWaiting);
    closeBtn.classList.toggle('hidden', !isMyActive);
    acceptNotice.classList.toggle('hidden', !isWaiting);
    closedNotice.classList.toggle('hidden', !isClosed);
    composerWrap.classList.toggle('hidden', !isMyActive);
    sendBtn.disabled = !isMyActive || !stomp.isConnected();
  }

  function renderInfoPanel(conv) {
    if (!conv) {
      infoPanel.innerHTML = `<div class="empty-state text-sm">Chọn cuộc hội thoại để xem chi tiết khách hàng.</div>`;
      return;
    }
    const online = onlineUsernames.has(conv.customer.username) || conv.customer.online;
    infoPanel.innerHTML = `
      <div class="flex flex-col items-center" style="text-align:center;">
        <div class="avatar avatar-lg" style="background:${SF.escapeHtml(conv.customer.avatarColor)}">
          ${SF.escapeHtml(SF.initials(conv.customer.fullName))}
          <span class="presence-dot ${online ? 'online' : ''}"></span>
        </div>
        <div class="fw-700" style="margin-top:10px;font-size:15px;">${SF.escapeHtml(conv.customer.fullName)}</div>
        <div class="text-xs text-muted">${online ? 'Đang trực tuyến' : 'Ngoại tuyến'}</div>
      </div>

      <div class="info-section">
        <div class="fw-600 text-xs text-muted" style="margin-bottom:8px;text-transform:uppercase;">Thông tin khách hàng</div>
        <div class="info-row"><span class="text-muted">Tài khoản</span><span class="fw-600">${SF.escapeHtml(conv.customer.username)}</span></div>
        <div class="info-row"><span class="text-muted">Email</span><span class="truncate">${SF.escapeHtml(conv.customer.email)}</span></div>
        ${conv.customer.phone ? `<div class="info-row"><span class="text-muted">SĐT</span><span>${SF.escapeHtml(conv.customer.phone)}</span></div>` : ''}
      </div>

      <div class="info-section">
        <div class="fw-600 text-xs text-muted" style="margin-bottom:8px;text-transform:uppercase;">Chi tiết yêu cầu</div>
        <div class="info-row"><span class="text-muted">Mã hội thoại</span><span class="fw-600">#${conv.id}</span></div>
        <div class="info-row"><span class="text-muted">Trạng thái</span><span class="badge ${SF.statusBadgeClass(conv.status)}">${SF.statusLabel(conv.status)}</span></div>
        ${conv.orderCode ? `<div class="info-row"><span class="text-muted">Mã đơn hàng</span><span class="fw-600">${SF.escapeHtml(conv.orderCode)}</span></div>` : ''}
        <div class="info-row"><span class="text-muted">Phụ trách</span><span>${conv.agent ? SF.escapeHtml(conv.agent.fullName) : 'Chưa phân công'}</span></div>
        <div class="info-row"><span class="text-muted">Tạo lúc</span><span>${SF.formatDateTime(conv.createdAt)}</span></div>
        ${conv.acceptedAt ? `<div class="info-row"><span class="text-muted">Nhận lúc</span><span>${SF.formatDateTime(conv.acceptedAt)}</span></div>` : ''}
        ${conv.closedAt ? `<div class="info-row"><span class="text-muted">Đóng lúc</span><span>${SF.formatDateTime(conv.closedAt)}</span></div>` : ''}
      </div>

      ${conv.rating ? `
      <div class="info-section">
        <div class="fw-600 text-xs text-muted" style="margin-bottom:6px;text-transform:uppercase;">Đánh giá khách hàng</div>
        <div style="color:#f59e0b;font-size:16px;">${'★'.repeat(conv.rating.score)}${'☆'.repeat(5 - conv.rating.score)}</div>
        ${conv.rating.comment ? `<div class="text-sm text-muted" style="margin-top:4px;">${SF.escapeHtml(conv.rating.comment)}</div>` : ''}
      </div>` : ''}
    `;
  }

  function renderMessages(scrollToBottom) {
    if (!messages.length) {
      messagesEl.innerHTML = `<div class="empty-state text-sm">Chưa có tin nhắn.</div>`;
      return;
    }
    const nearBottom = messagesEl.scrollHeight - messagesEl.scrollTop - messagesEl.clientHeight < 140;
    messagesEl.innerHTML = messages.map(m => {
      if (m.messageType === 'SYSTEM') {
        return `<div class="msg-row system"><div class="msg-system">${SF.escapeHtml(m.content)}</div></div>`;
      }
      const mine = m.senderUsername === currentUser.username;
      const tickHtml = mine
        ? (m.status === 'READ' ? '<span class="tick-read" title="Đã đọc">✓✓</span>' : '<span class="tick-saved" title="Đã lưu">✓</span>')
        : '';
      const imgHtml = m.attachment
        ? `<img src="${SF.escapeHtml(m.attachment.url)}" alt="${SF.escapeHtml(m.attachment.originalFilename)}" class="msg-image" onclick="window.open(this.src,'_blank')">`
        : '';
      return `
        <div class="msg-row ${mine ? 'mine' : 'theirs'}">
          ${!mine ? `<div class="avatar avatar-sm" style="background:${SF.escapeHtml(m.senderAvatarColor)}">${SF.escapeHtml(SF.initials(m.senderFullName))}</div>` : ''}
          <div>
            ${!mine ? `<div class="text-xs text-muted" style="margin-bottom:2px;">${SF.escapeHtml(m.senderFullName)}</div>` : ''}
            <div class="msg-bubble">${imgHtml}${SF.escapeHtml(m.content)}</div>
            <div class="msg-meta tabular-nums">
              <span>${SF.formatTime(m.createdAt)}</span>
              ${tickHtml}
            </div>
          </div>
        </div>`;
    }).join('');
    if (scrollToBottom || nearBottom) {
      messagesEl.scrollTop = messagesEl.scrollHeight;
    }
  }

  function upsertMessage(msg) {
    if (msg.id && seenIds.has(msg.id)) return;
    if (msg.clientMessageId && seenClientIds.has(msg.clientMessageId)) {
      const idx = messages.findIndex(x => x.clientMessageId === msg.clientMessageId);
      if (idx !== -1) {
        messages[idx] = msg;
        if (msg.id) seenIds.add(msg.id);
        if (msg.id > lastMessageId) lastMessageId = msg.id;
        return;
      }
    }
    messages.push(msg);
    if (msg.id) seenIds.add(msg.id);
    if (msg.clientMessageId) seenClientIds.add(msg.clientMessageId);
    if (msg.id && msg.id > lastMessageId) lastMessageId = msg.id;
  }

  async function syncMissedMessages(convId) {
    try {
      const missed = await SF.apiFetch(`/api/conversations/${convId}/messages/missed?afterId=${lastMessageId}`);
      let added = false;
      (missed || []).forEach(m => {
        if (!seenIds.has(m.id)) {
          upsertMessage(m);
          added = true;
        }
      });
      if (added) {
        renderMessages(true);
        markRead(convId);
      }
    } catch (_) {}
  }

  function sortConversations() {
    conversations.sort((a, b) => {
      const rank = s => s === 'WAITING' ? 0 : (s === 'ACTIVE' ? 1 : 2);
      const diff = rank(a.status) - rank(b.status);
      if (diff !== 0) return diff;
      return new Date(b.lastMessageAt) - new Date(a.lastMessageAt);
    });
  }

  function onIncomingMessage(msg) {
    const conv = findConv(msg.conversationId);
    if (conv) {
      conv.lastMessagePreview = msg.messageType === 'IMAGE' ? '📷 ' + msg.content : msg.content;
      conv.lastMessageAt = msg.createdAt;
      if (msg.senderUsername !== currentUser.username && (activeConvId !== msg.conversationId || document.hidden)) {
        conv.unreadAgentCount = (conv.unreadAgentCount || 0) + 1;
      }
      sortConversations();
      renderConversationList();
    } else {
      loadConversations();
    }

    if (activeConvId === msg.conversationId) {
      upsertMessage(msg);
      renderMessages(true);
      if (msg.senderUsername !== currentUser.username && conv && conv.status === 'ACTIVE' && !document.hidden) {
        markRead(activeConvId);
      }
    } else if (msg.senderUsername !== currentUser.username) {
      SF.showToast(`Tin nhắn mới từ ${msg.senderFullName}`, 'info');
    }
  }

  function onIncomingTyping(evt) {
    if (evt.conversationId !== activeConvId || evt.username === currentUser.username) return;
    clearTimeout(remoteTypingTimer);
    if (evt.typing) {
      typingEl.innerHTML = `<span class="typing-indicator"><span>${SF.escapeHtml(evt.fullName)} đang nhập</span><span class="typing-dots"><span></span><span></span><span></span></span></span>`;
      remoteTypingTimer = setTimeout(() => { typingEl.innerHTML = ''; }, 3500);
    } else {
      typingEl.innerHTML = '';
    }
  }

  function onIncomingReceipt(evt) {
    if (evt.conversationId !== activeConvId) return;
    messages.forEach(m => {
      if (m.senderUsername === currentUser.username && m.status !== 'READ') {
        m.status = 'READ';
        m.readAt = evt.readAt;
      }
    });
    renderMessages(false);
  }

  function onConversationEvent(evt) {
    applyConversationUpdate(evt.conversation, evt.eventType);
  }

  function onAgentQueueEvent(evt) {
    const dto = evt.conversation;
    if (!dto) return;
    if (evt.eventType === 'CREATED') {
      SF.showToast(`Khách hàng mới đang chờ: ${dto.customer.fullName}`, 'info');
    }
    // If another agent claimed it, remove it from this agent's list (unless ADMIN)
    if (evt.eventType === 'ACCEPTED' && dto.agent?.username !== currentUser.username && currentUser.role !== 'ADMIN') {
      conversations = conversations.filter(c => c.id !== dto.id);
      if (activeConvId === dto.id) {
        activeConvId = null;
        workspaceActive.classList.add('hidden');
        workspaceEmpty.classList.remove('hidden');
        infoPanel.innerHTML = `<div class="empty-state text-sm">Cuộc hội thoại vừa được tiếp nhận bởi ${SF.escapeHtml(dto.agent?.fullName || 'nhân viên khác')}.</div>`;
      }
      renderConversationList();
      updateWaitingCounter();
      return;
    }
    applyConversationUpdate(dto, evt.eventType);
  }

  function applyConversationUpdate(dto, eventType) {
    if (!dto) return;
    const idx = conversations.findIndex(c => c.id === dto.id);
    if (idx >= 0) conversations[idx] = dto;
    else conversations.unshift(dto);

    sortConversations();

    renderConversationList();
    updateWaitingCounter();
    if (activeConvId === dto.id) {
      updateWorkspaceHeader(dto);
      renderInfoPanel(dto);
    }
  }

  function markRead(convId) {
    const conv = findConv(convId);
    if (conv) conv.unreadAgentCount = 0;
    renderConversationList();
    stomp.publish('/app/chat.read', { conversationId: convId });
  }

  function sendCurrentMessage() {
    if (!activeConvId) return;
    const content = msgInput.value.trim();
    if (!content) {
      SF.showToast('Nội dung tin nhắn không được để trống.', 'error');
      return;
    }
    const ok = stomp.publish('/app/chat.send', {
      conversationId: activeConvId,
      content,
      clientMessageId: SF.uuid()
    });
    if (!ok) {
      SF.showToast('Mất kết nối WebSocket. Vui lòng chờ...', 'error');
      return;
    }
    msgInput.value = '';
    msgInput.style.height = 'auto';
    stopTypingNow();
  }

  function stopTypingNow() {
    clearTimeout(typingTimer);
    if (isSendingTyping && activeConvId) {
      isSendingTyping = false;
      stomp.publish('/app/chat.typing', { conversationId: activeConvId, typing: false });
    }
  }

  // Event bindings
  convListEl.addEventListener('click', ev => {
    const item = ev.target.closest('.conv-item');
    if (item) selectConversation(Number(item.dataset.id));
  });

  document.querySelectorAll('.filter-tab').forEach(tab => {
    tab.addEventListener('click', () => {
      document.querySelectorAll('.filter-tab').forEach(t => t.classList.remove('active'));
      tab.classList.add('active');
      statusFilter = tab.dataset.status;
      renderConversationList();
    });
  });

  searchInput.addEventListener('input', () => {
    searchQuery = searchInput.value.trim();
    renderConversationList();
  });

  document.getElementById('ag-mobile-back')?.addEventListener('click', () => {
    shellEl.classList.remove('has-active');
  });

  acceptBtn.addEventListener('click', async () => {
    if (!activeConvId) return;
    acceptBtn.disabled = true;
    try {
      const dto = await SF.apiFetch(`/api/conversations/${activeConvId}/accept`, { method: 'POST' });
      applyConversationUpdate(dto, 'ACCEPTED');
      markRead(dto.id);
      SF.showToast('Đã nhận hỗ trợ khách hàng!', 'success');
    } catch (e) {
      SF.showToast(e.message, 'error');
      loadConversations();
    } finally {
      acceptBtn.disabled = false;
    }
  });

  closeBtn.addEventListener('click', async () => {
    if (!activeConvId) return;
    const ok = await SF.confirmModal('Kết thúc cuộc hội thoại', 'Bạn có chắc muốn kết thúc cuộc hội thoại này?', 'Kết thúc', true);
    if (!ok) return;
    try {
      const dto = await SF.apiFetch(`/api/conversations/${activeConvId}/close`, { method: 'POST' });
      applyConversationUpdate(dto, 'CLOSED');
      SF.showToast('Đã kết thúc cuộc hội thoại.', 'info');
    } catch (e) {
      SF.showToast(e.message, 'error');
    }
  });

  document.addEventListener('visibilitychange', () => {
    if (!document.hidden && activeConvId) {
      const conv = findConv(activeConvId);
      if (conv && conv.status === 'ACTIVE' && (conv.unreadAgentCount || 0) > 0) {
        markRead(activeConvId);
      }
    }
  });

  exportBtn.addEventListener('click', () => {
    if (!activeConvId) return;
    window.open(`/api/conversations/${activeConvId}/export`, '_blank');
  });

  loadMoreBtn.addEventListener('click', async () => {
    if (!activeConvId || !hasMore) return;
    const prevHeight = messagesEl.scrollHeight;
    page += 1;
    try {
      const res = await SF.apiFetch(`/api/conversations/${activeConvId}/messages?page=${page}&size=30`);
      hasMore = !!res.hasMore;
      loadMoreBtn.classList.toggle('hidden', !hasMore);
      const older = (res.messages || []).filter(m => !seenIds.has(m.id));
      older.forEach(m => {
        seenIds.add(m.id);
        if (m.clientMessageId) seenClientIds.add(m.clientMessageId);
      });
      messages = [...older, ...messages];
      renderMessages(false);
      messagesEl.scrollTop = messagesEl.scrollHeight - prevHeight;
    } catch (e) {
      page -= 1;
      SF.showToast(e.message, 'error');
    }
  });

  sendBtn.addEventListener('click', sendCurrentMessage);

  msgInput.addEventListener('keydown', ev => {
    if (ev.key === 'Enter' && !ev.shiftKey) {
      ev.preventDefault();
      sendCurrentMessage();
    }
  });

  msgInput.addEventListener('input', () => {
    if (!activeConvId) return;
    if (!isSendingTyping) {
      isSendingTyping = true;
      stomp.publish('/app/chat.typing', { conversationId: activeConvId, typing: true });
    }
    clearTimeout(typingTimer);
    typingTimer = setTimeout(stopTypingNow, 2000);
  });

  document.getElementById('ag-qr-btn').addEventListener('click', () => {
    qrPopover.classList.toggle('hidden');
    emojiPanel.classList.add('hidden');
  });

  qrPopover.addEventListener('click', ev => {
    const item = ev.target.closest('.popover-item');
    if (!item) return;
    msgInput.value = item.dataset.content;
    qrPopover.classList.add('hidden');
    msgInput.focus();
  });

  document.getElementById('ag-emoji-btn').addEventListener('click', () => {
    emojiPanel.classList.toggle('hidden');
    qrPopover.classList.add('hidden');
  });

  document.getElementById('ag-upload-btn').addEventListener('click', () => {
    document.getElementById('ag-file-input').click();
  });

  document.getElementById('ag-file-input').addEventListener('change', async ev => {
    const file = ev.target.files?.[0];
    ev.target.value = '';
    if (!file || !activeConvId) return;
    const fd = new FormData();
    fd.append('file', file);
    fd.append('clientMessageId', SF.uuid());
    try {
      await SF.apiFetch(`/api/conversations/${activeConvId}/attachments`, { method: 'POST', body: fd });
      SF.showToast('Đã gửi hình ảnh!', 'success');
    } catch (e) {
      SF.showToast(e.message, 'error');
    }
  });

  // Init
  loadConversations();
  loadQuickReplies();
  refreshPresence();
  stomp.activate();
})();
