/* SupportFlow Customer Floating Chat Widget */
(function () {
  const SF = window.SupportFlow;
  const currentUser = window.SF_USER;
  if (!currentUser) return;

  const EMOJIS = ['😊', '👍', '❤️', '🙏', '😄', '😢', '🔥', '✅', '📦', '🎉', '🤔', '👌'];

  let conversations = [];
  let activeConvId = null;
  let messages = [];
  let seenClientIds = new Set();
  let seenIds = new Set();
  let lastMessageId = 0;
  let widgetOpen = false;
  let viewMode = 'list'; // 'list' | 'new' | 'chat'
  let typingTimer = null;
  let remoteTypingTimer = null;
  let isSendingTyping = false;
  let onlineAgentCount = 0;
  let selectedScore = 5;
  let page = 0;
  let hasMore = false;

  // DOM refs
  const launcherBtn = document.getElementById('chat-launcher');
  const launcherBadge = document.getElementById('launcher-badge');
  const widget = document.getElementById('chat-widget');
  const connPill = document.getElementById('cw-conn-pill');
  const agentStatusText = document.getElementById('cw-agent-status');
  const viewList = document.getElementById('cw-view-list');
  const viewNew = document.getElementById('cw-view-new');
  const viewChat = document.getElementById('cw-view-chat');
  const convListEl = document.getElementById('cw-conv-list');
  const messagesEl = document.getElementById('cw-messages');
  const typingEl = document.getElementById('cw-typing');
  const chatTitleEl = document.getElementById('cw-chat-title');
  const chatSubtitleEl = document.getElementById('cw-chat-subtitle');
  const composerWrap = document.getElementById('cw-composer-wrap');
  const closedBanner = document.getElementById('cw-closed-banner');
  const msgInput = document.getElementById('cw-msg-input');
  const sendBtn = document.getElementById('cw-send-btn');
  const emojiPanel = document.getElementById('cw-emoji-panel');
  const loadMoreBtn = document.getElementById('cw-load-more');
  const closeConvBtn = document.getElementById('cw-close-conv-btn');
  const backBtn = document.getElementById('cw-back-btn');
  const headerTitle = document.getElementById('cw-header-title');

  // Build emoji panel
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
      const disabled = state !== 'connected';
      if (sendBtn && activeConvId) {
        const conv = findConv(activeConvId);
        sendBtn.disabled = disabled || !conv || conv.status === 'CLOSED';
      }
    },
    onConnected(sub) {
      sub.subscribe('/user/queue/messages', onIncomingMessage);
      sub.subscribe('/user/queue/typing', onIncomingTyping);
      sub.subscribe('/user/queue/receipts', onIncomingReceipt);
      sub.subscribe('/user/queue/conversations', onConversationEvent);
      sub.subscribe('/user/queue/errors', err => {
        SF.showToast(err.message || 'Đã xảy ra lỗi khi gửi tin nhắn.', 'error');
      });
      sub.subscribe('/topic/presence', onPresenceEvent);

      // Sync missed messages if reconnected inside an active conversation
      if (activeConvId && lastMessageId > 0) {
        syncMissedMessages(activeConvId);
      }
      refreshPresence();
    }
  });

  function findConv(id) {
    return conversations.find(c => c.id === id) || null;
  }

  function updateLauncherBadge() {
    const unread = conversations.reduce((sum, c) => sum + (c.unreadCustomerCount || 0), 0);
    if (unread > 0 && !widgetOpen) {
      launcherBadge.textContent = unread > 99 ? '99+' : unread;
      launcherBadge.classList.remove('hidden');
    } else {
      launcherBadge.classList.add('hidden');
    }
  }

  function updateAgentStatusText() {
    if (!agentStatusText) return;
    if (onlineAgentCount > 0) {
      agentStatusText.textContent = `${onlineAgentCount} nhân viên đang trực tuyến`;
    } else {
      agentStatusText.textContent = 'Chưa có nhân viên online';
    }
  }

  async function refreshPresence() {
    try {
      const p = await SF.apiFetch('/api/auth/presence');
      onlineAgentCount = p.onlineAgentCount || 0;
      updateAgentStatusText();
    } catch (_) {}
  }

  function onPresenceEvent(evt) {
    if (typeof evt.onlineAgentCount === 'number') {
      onlineAgentCount = evt.onlineAgentCount;
      updateAgentStatusText();
    }
  }

  async function loadConversations() {
    try {
      conversations = await SF.apiFetch('/api/conversations');
      renderConversationList();
      updateLauncherBadge();
    } catch (e) {
      SF.showToast('Không thể tải danh sách hội thoại: ' + e.message, 'error');
    }
  }

  function renderConversationList() {
    if (!conversations.length) {
      convListEl.innerHTML = `
        <div class="empty-state" style="padding: 24px 12px;">
          <div class="fw-600" style="color: var(--text);">Chào ${SF.escapeHtml(currentUser.fullName)}!</div>
          <div class="text-sm">Bạn chưa có cuộc hội thoại nào. Hãy bắt đầu trò chuyện để được hỗ trợ ngay.</div>
        </div>`;
      return;
    }
    convListEl.innerHTML = conversations.map(c => {
      const unread = c.unreadCustomerCount || 0;
      return `
        <button type="button" class="conv-item" style="background: var(--surface); border-color: var(--border);" data-id="${c.id}">
          <div class="conv-item-main">
            <div class="conv-item-top">
              <span class="fw-600 truncate">${SF.escapeHtml(c.subject)}</span>
              <span class="text-xs text-muted">${SF.formatTime(c.lastMessageAt)}</span>
            </div>
            <div class="conv-item-preview truncate">${SF.escapeHtml(c.lastMessagePreview || '')}</div>
            <div class="flex items-center justify-between" style="margin-top: 6px;">
              <span class="badge ${SF.statusBadgeClass(c.status)}">${SF.statusLabel(c.status)}</span>
              ${unread > 0 ? `<span class="badge badge-unread">${unread}</span>` : ''}
            </div>
          </div>
        </button>`;
    }).join('');
  }

  function switchView(mode) {
    viewMode = mode;
    viewList.classList.toggle('hidden', mode !== 'list');
    viewNew.classList.toggle('hidden', mode !== 'new');
    viewChat.classList.toggle('hidden', mode !== 'chat');
    backBtn.classList.toggle('hidden', mode === 'list');
    closeConvBtn.classList.toggle('hidden', mode !== 'chat' || !activeConvId || findConv(activeConvId)?.status === 'CLOSED');
    if (mode === 'list') {
      headerTitle.textContent = 'Hỗ trợ SupportFlow';
    } else if (mode === 'new') {
      headerTitle.textContent = 'Yêu cầu hỗ trợ mới';
    } else if (mode === 'chat') {
      const conv = findConv(activeConvId);
      headerTitle.textContent = conv ? conv.subject : 'Cuộc hội thoại';
    }
  }

  async function openConversation(id) {
    activeConvId = id;
    messages = [];
    seenClientIds = new Set();
    seenIds = new Set();
    lastMessageId = 0;
    page = 0;
    hasMore = false;
    typingEl.textContent = '';

    let conv = findConv(id);
    if (!conv) {
      await loadConversations();
      conv = findConv(id);
    }
    if (!conv) return;

    updateChatHeader(conv);
    switchView('chat');
    messagesEl.innerHTML = `<div class="empty-state text-sm">Đang tải tin nhắn...</div>`;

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
      markReadIfVisible(id);
    } catch (e) {
      messagesEl.innerHTML = `<div class="empty-state text-sm" style="color: var(--danger);">${SF.escapeHtml(e.message)}</div>`;
    }
  }

  async function loadOlderMessages() {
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
        markReadIfVisible(convId);
      }
    } catch (_) {}
  }

  function updateChatHeader(conv) {
    chatTitleEl.textContent = conv.subject;
    if (conv.status === 'WAITING') {
      chatSubtitleEl.textContent = 'Đang chờ nhân viên tiếp nhận...';
    } else if (conv.status === 'ACTIVE' && conv.agent) {
      chatSubtitleEl.textContent = `Đang hỗ trợ bởi: ${conv.agent.fullName}`;
    } else {
      chatSubtitleEl.textContent = 'Cuộc hội thoại đã kết thúc';
    }
    const isClosed = conv.status === 'CLOSED';
    composerWrap.classList.toggle('hidden', isClosed);
    closedBanner.classList.toggle('hidden', !isClosed);
    closeConvBtn.classList.toggle('hidden', isClosed || viewMode !== 'chat');
    if (sendBtn) {
      sendBtn.disabled = isClosed || !stomp.isConnected();
    }
    if (isClosed) {
      renderRatingSection(conv);
    }
  }

  function renderRatingSection(conv) {
    const ratingBox = document.getElementById('cw-rating-box');
    if (!ratingBox) return;
    if (conv.rating) {
      ratingBox.innerHTML = `<div class="text-sm fw-600" style="color: var(--success);">Cảm ơn bạn đã đánh giá ${'★'.repeat(conv.rating.score)}!</div>`;
    } else {
      selectedScore = 5;
      ratingBox.innerHTML = `
        <div class="text-sm fw-600" style="margin-bottom:4px;">Bạn hài lòng với hỗ trợ chứ?</div>
        <div id="cw-stars" class="flex justify-center gap-1">
          ${[1,2,3,4,5].map(s => `<button type="button" class="star-btn active" data-score="${s}">★</button>`).join('')}
        </div>
        <div class="flex gap-2" style="margin-top:8px;">
          <input id="cw-rating-comment" class="input" style="padding:6px 10px;font-size:12.5px;" placeholder="Nhận xét thêm (tùy chọn)">
          <button type="button" id="cw-rating-submit" class="btn btn-primary btn-sm">Gửi</button>
        </div>`;
    }
  }

  function renderMessages(scrollToBottom) {
    if (!messages.length) {
      messagesEl.innerHTML = `<div class="empty-state text-sm">Chưa có tin nhắn.</div>`;
      return;
    }
    const nearBottom = messagesEl.scrollHeight - messagesEl.scrollTop - messagesEl.clientHeight < 120;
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
          <div>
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

  function onIncomingMessage(msg) {
    const conv = findConv(msg.conversationId);
    if (conv) {
      conv.lastMessagePreview = msg.messageType === 'IMAGE' ? '📷 ' + msg.content : msg.content;
      conv.lastMessageAt = msg.createdAt;
      if (msg.senderUsername !== currentUser.username && (!widgetOpen || activeConvId !== msg.conversationId)) {
        conv.unreadCustomerCount = (conv.unreadCustomerCount || 0) + 1;
      }
      conversations.sort((a, b) => new Date(b.lastMessageAt) - new Date(a.lastMessageAt));
      renderConversationList();
      updateLauncherBadge();
    } else {
      loadConversations();
    }

    if (activeConvId === msg.conversationId && viewMode === 'chat') {
      upsertMessage(msg);
      renderMessages(true);
      if (msg.senderUsername !== currentUser.username && widgetOpen) {
        markReadIfVisible(activeConvId);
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
    const dto = evt.conversation;
    if (!dto) return;
    const idx = conversations.findIndex(c => c.id === dto.id);
    if (idx >= 0) conversations[idx] = dto;
    else conversations.unshift(dto);
    conversations.sort((a, b) => new Date(b.lastMessageAt) - new Date(a.lastMessageAt));
    renderConversationList();
    updateLauncherBadge();

    if (activeConvId === dto.id) {
      updateChatHeader(dto);
    }
    if (evt.eventType === 'ACCEPTED') {
      SF.showToast(`Nhân viên ${dto.agent?.fullName || ''} đã nhận hỗ trợ!`, 'success');
    }
  }

  function markReadIfVisible(convId) {
    if (!widgetOpen || document.hidden || activeConvId !== convId) return;
    const conv = findConv(convId);
    if (conv) conv.unreadCustomerCount = 0;
    updateLauncherBadge();
    renderConversationList();
    stomp.publish('/app/chat.read', { conversationId: convId });
  }

  function sendCurrentMessage() {
    if (!activeConvId) return;
    const content = msgInput.value.trim();
    if (!content) {
      SF.showToast('Vui lòng nhập nội dung tin nhắn.', 'error');
      return;
    }
    if (content.length > 2000) {
      SF.showToast('Tin nhắn tối đa 2000 ký tự.', 'error');
      return;
    }
    const clientMessageId = SF.uuid();
    const ok = stomp.publish('/app/chat.send', {
      conversationId: activeConvId,
      content,
      clientMessageId
    });
    if (!ok) {
      SF.showToast('Đang mất kết nối WebSocket. Vui lòng đợi kết nối lại.', 'error');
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
  launcherBtn.addEventListener('click', () => {
    widgetOpen = !widgetOpen;
    widget.classList.toggle('hidden', !widgetOpen);
    updateLauncherBadge();
    if (widgetOpen && activeConvId && viewMode === 'chat') {
      markReadIfVisible(activeConvId);
    }
  });

  document.getElementById('cw-minimize-btn').addEventListener('click', () => {
    widgetOpen = false;
    widget.classList.add('hidden');
    updateLauncherBadge();
  });

  document.getElementById('cw-new-btn').addEventListener('click', () => {
    switchView('new');
  });

  backBtn.addEventListener('click', () => {
    activeConvId = null;
    switchView('list');
    loadConversations();
  });

  convListEl.addEventListener('click', ev => {
    const item = ev.target.closest('.conv-item');
    if (item) openConversation(Number(item.dataset.id));
  });

  loadMoreBtn.addEventListener('click', loadOlderMessages);

  document.getElementById('cw-new-form').addEventListener('submit', async ev => {
    ev.preventDefault();
    const btn = ev.target.querySelector('button[type="submit"]');
    const subject = document.getElementById('cw-subject').value.trim();
    const orderCode = document.getElementById('cw-order-code').value.trim();
    const initialMessage = document.getElementById('cw-first-msg').value.trim();
    if (!subject || !initialMessage) return;

    btn.disabled = true;
    try {
      const created = await SF.apiFetch('/api/conversations', {
        method: 'POST',
        body: JSON.stringify({ subject, orderCode: orderCode || null, initialMessage, clientMessageId: SF.uuid() })
      });
      ev.target.reset();
      conversations.unshift(created);
      renderConversationList();
      await openConversation(created.id);
      SF.showToast('Đã gửi yêu cầu hỗ trợ!', 'success');
    } catch (e) {
      SF.showToast(e.message, 'error');
    } finally {
      btn.disabled = false;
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

  document.getElementById('cw-emoji-btn').addEventListener('click', () => {
    emojiPanel.classList.toggle('hidden');
  });

  document.getElementById('cw-upload-btn').addEventListener('click', () => {
    document.getElementById('cw-file-input').click();
  });

  document.getElementById('cw-file-input').addEventListener('change', async ev => {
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

  closeConvBtn.addEventListener('click', async () => {
    if (!activeConvId) return;
    const ok = await SF.confirmModal('Kết thúc cuộc hội thoại', 'Bạn có chắc muốn kết thúc cuộc hội thoại này? Sau khi đóng sẽ không thể gửi thêm tin nhắn.', 'Kết thúc', true);
    if (!ok) return;
    try {
      const dto = await SF.apiFetch(`/api/conversations/${activeConvId}/close`, { method: 'POST' });
      const idx = conversations.findIndex(c => c.id === dto.id);
      if (idx >= 0) conversations[idx] = dto;
      renderConversationList();
      updateChatHeader(dto);
      SF.showToast('Đã kết thúc cuộc hội thoại.', 'info');
    } catch (e) {
      SF.showToast(e.message, 'error');
    }
  });

  document.addEventListener('visibilitychange', () => {
    if (!document.hidden && widgetOpen && activeConvId && viewMode === 'chat') {
      markReadIfVisible(activeConvId);
    }
  });

  // Rating delegation
  closedBanner.addEventListener('click', async ev => {
    const star = ev.target.closest('.star-btn');
    if (star) {
      selectedScore = Number(star.dataset.score);
      closedBanner.querySelectorAll('.star-btn').forEach(b => {
        b.classList.toggle('active', Number(b.dataset.score) <= selectedScore);
      });
      return;
    }
    if (ev.target.id === 'cw-rating-submit' && activeConvId) {
      const comment = document.getElementById('cw-rating-comment')?.value || '';
      try {
        const rating = await SF.apiFetch(`/api/conversations/${activeConvId}/rating`, {
          method: 'POST',
          body: JSON.stringify({ score: selectedScore, comment })
        });
        const conv = findConv(activeConvId);
        if (conv) conv.rating = rating;
        renderRatingSection(conv || { rating });
        SF.showToast('Cảm ơn bạn đã đánh giá!', 'success');
      } catch (e) {
        SF.showToast(e.message, 'error');
      }
    }
  });

  // Allow storefront buttons to pre-open a support inquiry
  window.openSupportForProduct = function (productName) {
    widgetOpen = true;
    widget.classList.remove('hidden');
    switchView('new');
    document.getElementById('cw-subject').value = `Tư vấn sản phẩm: ${productName}`;
    document.getElementById('cw-first-msg').value = `Chào bạn, mình muốn hỏi thêm thông tin về ${productName}.`;
    document.getElementById('cw-first-msg').focus();
  };

  // Init
  loadConversations();
  refreshPresence();
  stomp.activate();
})();
