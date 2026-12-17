import React, { useState, useEffect, useRef, useCallback } from 'react';
import {
  XMarkIcon,
  PaperAirplaneIcon,
  PhotoIcon,
  MapPinIcon,
  ChevronLeftIcon,
} from '@heroicons/react/24/outline';
import { UserIcon } from '@heroicons/react/24/solid';
import { useAuth } from '../../context/AuthContext';
import {
  getChatMessagesApi,
  sendChatMessageApi,
  uploadChatMediaApi,
  markChatAsReadApi,
  requestTripBookingApi,
  acceptTripBookingApi,
  rejectTripBookingApi,
} from '../../services/api';
import { stompService } from '../../services/stompService';

// ─── Helpers ──────────────────────────────────────────────────────────────────
const formatTime = (isoStr) => {
  if (!isoStr) return '';
  const d = new Date(isoStr);
  return `${d.getHours().toString().padStart(2, '0')}:${d.getMinutes().toString().padStart(2, '0')}`;
};

// ─── Message Bubble Components ─────────────────────────────────────────────────
function TextBubble({ msg, isMine }) {
  return (
    <div className={`flex ${isMine ? 'justify-end' : 'justify-start'}`}>
      <div className={`max-w-[75%] px-4 py-2.5 rounded-2xl text-sm leading-relaxed ${
        isMine
          ? 'bg-[#79d6b1] text-[#050d0b] rounded-tr-sm'
          : 'bg-[#0f1f1a] text-gray-100 border border-white/10 rounded-tl-sm'
      }`}>
        <p className="whitespace-pre-wrap break-words">{msg.content}</p>
        <p className={`text-[10px] mt-1 text-right ${isMine ? 'text-[#050d0b]/60' : 'text-gray-500'}`}>
          {formatTime(msg.sentAt)}
        </p>
      </div>
    </div>
  );
}

function ImageBubble({ msg, isMine }) {
  const [expanded, setExpanded] = useState(false);
  const baseUrl = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';
  const src = msg.mediaUrl?.startsWith('http') ? msg.mediaUrl : `${baseUrl}${msg.mediaUrl}`;

  return (
    <>
      <div className={`flex ${isMine ? 'justify-end' : 'justify-start'}`}>
        <div className={`max-w-[70%] rounded-2xl overflow-hidden border ${isMine ? 'border-[#79d6b1]/40' : 'border-white/10'} cursor-pointer`}
          onClick={() => setExpanded(true)}>
          <img src={src} alt="Ảnh chat" className="w-full max-h-60 object-cover" />
          <p className={`text-[10px] px-3 py-1 text-right ${isMine ? 'bg-[#79d6b1]/20 text-[#79d6b1]' : 'bg-black/30 text-gray-500'}`}>
            {formatTime(msg.sentAt)}
          </p>
        </div>
      </div>
      {/* Lightbox */}
      {expanded && (
        <div className="fixed inset-0 z-[100] flex items-center justify-center bg-black/90" onClick={() => setExpanded(false)}>
          <img src={src} alt="Ảnh lớn" className="max-w-[90vw] max-h-[90vh] object-contain rounded-xl" />
        </div>
      )}
    </>
  );
}

function LocationBubble({ msg, isMine }) {
  const mapsUrl = `https://www.google.com/maps?q=${msg.latitude},${msg.longitude}`;
  return (
    <div className={`flex ${isMine ? 'justify-end' : 'justify-start'}`}>
      <a href={mapsUrl} target="_blank" rel="noopener noreferrer"
        className={`max-w-[75%] rounded-2xl overflow-hidden border flex items-center gap-3 px-4 py-3 ${
          isMine ? 'bg-[#79d6b1] border-[#79d6b1] text-[#050d0b]' : 'bg-[#0f1f1a] border-white/10 text-gray-200'
        }`}>
        <MapPinIcon className="w-6 h-6 flex-shrink-0" />
        <div>
          <p className="text-sm font-semibold">Vị trí chia sẻ</p>
          <p className={`text-xs mt-0.5 ${isMine ? 'text-[#050d0b]/70' : 'text-gray-400'}`}>
            {msg.latitude?.toFixed(5)}, {msg.longitude?.toFixed(5)}
          </p>
          <p className={`text-xs mt-0.5 underline ${isMine ? 'text-[#050d0b]/80' : 'text-[#79d6b1]'}`}>
            Xem trên Google Maps
          </p>
        </div>
        <p className={`text-[10px] self-end ml-2 ${isMine ? 'text-[#050d0b]/60' : 'text-gray-500'}`}>
          {formatTime(msg.sentAt)}
        </p>
      </a>
    </div>
  );
}

function SystemBubble({ msg, isDriver, onAcceptBooking, onRejectBooking }) {
  const label = {
    BOOKING_REQUEST: '📋 Yêu cầu đặt chỗ',
    BOOKING_ACCEPTED: '✅ Yêu cầu đặt chỗ được chấp nhận',
    BOOKING_REJECTED: '❌ Yêu cầu đặt chỗ bị từ chối',
  }[msg.messageType] || msg.content;
  
  return (
    <div className="flex justify-center w-full my-2">
      <div className="flex flex-col items-center bg-white/5 px-4 py-2 rounded-lg border border-white/10 max-w-[80%]">
        <span className="text-sm text-gray-300 mb-1">{label}</span>
        {msg.content && msg.messageType === 'BOOKING_REQUEST' && (
          <span className="text-xs text-gray-400 text-center mb-2">{msg.content}</span>
        )}
        {msg.messageType === 'BOOKING_REQUEST' && isDriver && (
          <div className="flex gap-2 mt-1">
            <button
              onClick={() => onAcceptBooking(msg.bookingId)}
              className="px-3 py-1 bg-[#79d6b1] text-gray-900 text-xs font-semibold rounded hover:bg-[#68bd9b] transition-colors"
            >
              Đồng ý
            </button>
            <button
              onClick={() => onRejectBooking(msg.bookingId)}
              className="px-3 py-1 bg-red-500/20 text-red-400 text-xs font-semibold rounded hover:bg-red-500/30 transition-colors"
            >
              Từ chối
            </button>
          </div>
        )}
      </div>
    </div>
  );
}

function MessageItem({ msg, currentUserId, isDriver, onAcceptBooking, onRejectBooking }) {
  const isMine = msg.senderId === currentUserId;
  const type = msg.messageType;
  if (type === 'TEXT') return <TextBubble msg={msg} isMine={isMine} />;
  if (type === 'IMAGE' || type === 'VIDEO') return <ImageBubble msg={msg} isMine={isMine} />;
  if (type === 'LOCATION') return <LocationBubble msg={msg} isMine={isMine} />;
  return <SystemBubble msg={msg} isDriver={isDriver} onAcceptBooking={onAcceptBooking} onRejectBooking={onRejectBooking} />;
}

// ─── Main Component ────────────────────────────────────────────────────────────
const PAGE_SIZE = 50;

export default function TripChatModal({
  conversationId,
  otherUserName,
  tripSummary,    // e.g. "Định Công → Trực Ninh"
  postId,
  postAuthorId,
  onClose,
}) {
  const { user } = useAuth();
  const currentUserId = user?.id;

  const [messages, setMessages] = useState([]);
  const [hasOlder, setHasOlder] = useState(false);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [loadingHistory, setLoadingHistory] = useState(true);
  const [text, setText] = useState('');
  const [sending, setSending] = useState(false);
  const [uploadingImg, setUploadingImg] = useState(false);
  const [locating, setLocating] = useState(false);
  const [stompReady, setStompReady] = useState(false);

  const isDriver = currentUserId === postAuthorId;

  const handleRequestBooking = async () => {
    if (!postId) return;
    try {
      await requestTripBookingApi({
        postId,
        conversationId,
        seatsBooked: 1,
        agreedPrice: 0 // Optional for now
      });
      alert('Đã gửi yêu cầu đặt chỗ thành công!');
    } catch (e) {
      alert('Gửi yêu cầu thất bại: ' + e.message);
    }
  };

  const handleAcceptBooking = async (bookingId) => {
    try {
      await acceptTripBookingApi(bookingId, conversationId);
      alert('Đã chấp nhận yêu cầu!');
    } catch (e) {
      alert('Lỗi: ' + e.message);
    }
  };

  const handleRejectBooking = async (bookingId) => {
    try {
      await rejectTripBookingApi(bookingId, conversationId);
      alert('Đã từ chối yêu cầu!');
    } catch (e) {
      alert('Lỗi: ' + e.message);
    }
  };

  const bottomRef = useRef(null);
  const scrollContainerRef = useRef(null);
  const fileInputRef = useRef(null);

  // Scroll to bottom - dùng scrollTop trực tiếp, chạy sau khi DOM paint xong
  const scrollToBottom = useCallback((smooth = true) => {
    requestAnimationFrame(() => {
      const container = scrollContainerRef.current;
      if (container) {
        container.scrollTop = container.scrollHeight;
      }
    });
  }, []);

  // Tự động kéo xuống khi có tin mới ở cuối (không kéo khi vừa nạp tin cũ phía trên)
  const lastMessageId = messages.length ? messages[messages.length - 1].id : null;
  useEffect(() => {
    scrollToBottom();
  }, [lastMessageId, scrollToBottom]);

  const messagesRef = useRef([]);
  // Keep ref in sync with state for use inside intervals/callbacks
  useEffect(() => { messagesRef.current = messages; }, [messages]);

  // Merge new messages without duplicates
  const mergeMessages = useCallback((incoming) => {
    if (!incoming || incoming.length === 0) return;
    const incomingArr = Array.isArray(incoming) ? incoming : [incoming];
    setMessages(prev => {
      const existingIds = new Set(prev.map(m => m.id));
      const newOnes = incomingArr.filter(m => m.id && !existingIds.has(m.id) && !String(m.id).startsWith('temp-'));
      if (newOnes.length === 0) return prev;
      return [...prev.filter(m => !String(m.id).startsWith('temp-')), ...prev.filter(m => String(m.id).startsWith('temp-')), ...newOnes]
        .sort((a, b) => new Date(a.sentAt || 0) - new Date(b.sentAt || 0));
    });
  }, []);

  // Older pages by sentAt cursor when the user scrolls to the top
  const loadOlder = useCallback(async () => {
    if (!conversationId || loadingOlder || !hasOlder) return;
    const oldest = messages.find(m => m.sentAt && !String(m.id).startsWith('temp-'));
    if (!oldest) return;
    const el = scrollContainerRef.current;
    const prevHeight = el ? el.scrollHeight : 0;
    setLoadingOlder(true);
    try {
      const data = await getChatMessagesApi(conversationId, { before: oldest.sentAt, limit: PAGE_SIZE });
      const older = Array.isArray(data) ? data : (data.data || []);
      setHasOlder(older.length >= PAGE_SIZE);
      mergeMessages(older);
      requestAnimationFrame(() => { if (el) el.scrollTop = el.scrollHeight - prevHeight; });
    } catch (e) {
      console.error('Lỗi tải tin nhắn cũ:', e);
    } finally {
      setLoadingOlder(false);
    }
  }, [conversationId, loadingOlder, hasOlder, messages, mergeMessages]);

  // Load history & connect STOMP + polling fallback
  useEffect(() => {
    if (!conversationId) return;
    let pollInterval = null;

    // Load full history on open
    const loadHistory = async () => {
      setLoadingHistory(true);
      try {
        const data = await getChatMessagesApi(conversationId);
        const msgs = Array.isArray(data) ? data : (data.data || []);
        setMessages(msgs);
        setHasOlder(msgs.length >= PAGE_SIZE);
        await markChatAsReadApi(conversationId);
      } catch (e) {
        console.error('Lỗi tải lịch sử chat:', e);
      } finally {
        setLoadingHistory(false);
      }
    };
    loadHistory();

    // STOMP: real-time (best effort)
    stompService.connect();
    stompService.subscribe(conversationId, (newMsg) => {
      mergeMessages([newMsg]);
      markChatAsReadApi(conversationId).catch(() => {});
    });
    setStompReady(true);

    // Polling fallback — kéo tin nhắn mới mỗi 3 giây
    // Đây là lưới an toàn nếu STOMP không kịp deliver
    pollInterval = setInterval(async () => {
      try {
        const data = await getChatMessagesApi(conversationId);
        const msgs = Array.isArray(data) ? data : (data.data || []);
        mergeMessages(msgs);
      } catch (_) { /* polling is best effort; the next tick retries */ }
    }, 3000);

    return () => {
      stompService.unsubscribe(conversationId);
      if (pollInterval) clearInterval(pollInterval);
    };
  }, [conversationId, mergeMessages]);

  // Send text message
  const handleSendText = useCallback(async () => {
    if (!text.trim() || sending) return;
    const content = text.trim();
    setText('');
    setSending(true);

    // Optimistic update (temp ID)
    const tempId = `temp-${Date.now()}`;
    const tempMsg = {
      id: tempId,
      conversationId,
      senderId: currentUserId,
      messageType: 'TEXT',
      content,
      sentAt: new Date().toISOString(),
    };
    setMessages(prev => [...prev, tempMsg]);

    try {
      const saved = await sendChatMessageApi({ conversationId, messageType: 'TEXT', content });
      const realMsg = saved.data || saved;
      // Xoá temp, thêm tin nhắn thật
      setMessages(prev => {
        const withoutTemp = prev.filter(m => m.id !== tempId);
        if (withoutTemp.some(m => m.id === realMsg.id)) return withoutTemp;
        return [...withoutTemp, realMsg];
      });
    } catch (e) {
      setMessages(prev => prev.filter(m => m.id !== tempId));
      setText(content);
      alert('Gửi tin nhắn thất bại!');
    } finally {
      setSending(false);
    }
  }, [text, sending, conversationId, currentUserId]);

  // Send image
  const handleImageSelect = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    e.target.value = '';

    setUploadingImg(true);
    try {
      const mediaUrl = await uploadChatMediaApi(conversationId, file);
      const saved = await sendChatMessageApi({ conversationId, messageType: 'IMAGE', mediaUrl });
      setMessages(prev => {
        const msg = saved.data || saved;
        if (prev.some(m => m.id === msg.id)) return prev;
        return [...prev, msg];
      });
    } catch (e) {
      alert('Gửi ảnh thất bại: ' + e.message);
    } finally {
      setUploadingImg(false);
    }
  };

  // Send location
  const handleSendLocation = () => {
    if (!navigator.geolocation) {
      alert('Trình duyệt không hỗ trợ chia sẻ vị trí.');
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        const { latitude, longitude } = pos.coords;
        try {
          const saved = await sendChatMessageApi({
            conversationId,
            messageType: 'LOCATION',
            latitude,
            longitude,
            content: `Vị trí: ${latitude.toFixed(5)}, ${longitude.toFixed(5)}`,
          });
          setMessages(prev => {
            const msg = saved.data || saved;
            if (prev.some(m => m.id === msg.id)) return prev;
            return [...prev, msg];
          });
        } catch {
          alert('Gửi vị trí thất bại!');
        } finally {
          setLocating(false);
        }
      },
      (err) => {
        setLocating(false);
        alert('Không thể lấy vị trí: ' + err.message);
      },
      { enableHighAccuracy: true, timeout: 10000 }
    );
  };

  const handleKeyDown = (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      handleSendText();
    }
  };

  if (!conversationId) return null;

  const latestBookingRequest = [...messages].reverse().find(m => m.messageType === 'BOOKING_REQUEST');
  const hasRequested = !!latestBookingRequest;
  const hasResponded = latestBookingRequest && messages.some(
    m => (m.messageType === 'BOOKING_ACCEPTED' || m.messageType === 'BOOKING_REJECTED') && m.bookingId === latestBookingRequest.bookingId
  );
  const isPendingBooking = latestBookingRequest && !hasResponded;

  return (
    <div className="fixed inset-0 z-[60] flex items-center justify-center p-4">
      <div className="absolute inset-0 bg-black/80 backdrop-blur-sm" onClick={onClose} />

      <div className="relative bg-[#050d0b] border border-[#79d6b1]/20 rounded-2xl w-full max-w-2xl flex flex-col shadow-2xl h-[85vh] md:h-[650px] overflow-hidden">

        {/* ── Header ───────────────────────────── */}
        <div className="flex items-center px-4 py-3 border-b border-white/10 bg-[#10241e]">
          <div className="w-9 h-9 rounded-full bg-[#10241e] border border-[#79d6b1]/40 flex items-center justify-center flex-shrink-0 mr-3">
            <UserIcon className="w-5 h-5 text-[#79d6b1]" />
          </div>
          <div className="flex-1 min-w-0 flex items-center justify-between mr-2">
            <div className="min-w-0 pr-2">
              <p className="text-white font-semibold text-sm truncate">{otherUserName || 'Tài xế'}</p>
              {tripSummary && <p className="text-gray-500 text-xs truncate">{tripSummary}</p>}
            </div>
            
            {/* Action Buttons in Header */}
            {!isDriver && postId && !hasRequested && (
              <button 
                onClick={handleRequestBooking} 
                className="px-3 py-1.5 bg-[#79d6b1] text-[#0d1f19] font-semibold text-xs rounded-full hover:bg-[#68bd9b] transition-colors shadow-[0_0_10px_rgba(121,214,177,0.2)] shrink-0"
              >
                Đặt chỗ ngay
              </button>
            )}
            {!isDriver && postId && hasRequested && (
              <span className="px-3 py-1.5 bg-white/10 text-gray-400 font-semibold text-xs rounded-full shrink-0">
                Đã gửi yêu cầu
              </span>
            )}
            
            {isDriver && isPendingBooking && (
              <div className="flex gap-2 shrink-0">
                <button
                  onClick={() => handleAcceptBooking(latestBookingRequest.bookingId)}
                  className="px-3 py-1.5 bg-[#79d6b1] text-[#0d1f19] font-bold text-xs rounded-full hover:bg-[#68bd9b] transition-colors shadow-[0_0_10px_rgba(121,214,177,0.2)]"
                >
                  Đồng ý
                </button>
                <button
                  onClick={() => handleRejectBooking(latestBookingRequest.bookingId)}
                  className="px-3 py-1.5 bg-red-500/10 text-red-400 font-semibold text-xs rounded-full hover:bg-red-500/20 transition-colors border border-red-500/30"
                >
                  Từ chối
                </button>
              </div>
            )}
          </div>
          <button onClick={onClose} className="w-8 h-8 flex items-center justify-center rounded-full hover:bg-white/10 transition-colors text-gray-400 shrink-0">
            <XMarkIcon className="w-5 h-5" />
          </button>
        </div>

        {/* ── Messages ───────────────────────────── */}
        <div ref={scrollContainerRef} onScroll={(e) => { if (e.currentTarget.scrollTop < 40) loadOlder(); }} className="flex-1 overflow-y-auto px-4 py-4 space-y-3 custom-scrollbar">
          {loadingOlder && <p className="text-center text-gray-500 text-xs">Đang tải tin nhắn cũ...</p>}
          {loadingHistory ? (
            <div className="flex flex-col items-center justify-center h-full gap-3">
              <div className="w-8 h-8 border-4 border-[#79d6b1] border-t-transparent rounded-full animate-spin" />
              <p className="text-gray-500 text-sm">Đang tải lịch sử chat...</p>
            </div>
          ) : messages.length === 0 ? (
            <div className="flex flex-col items-center justify-center h-full gap-3 text-center">
              <div className="w-16 h-16 rounded-full bg-[#0a1a16] border border-[#79d6b1]/20 flex items-center justify-center">
                <PaperAirplaneIcon className="w-8 h-8 text-[#79d6b1]" />
              </div>
              <p className="text-gray-400 font-medium">Bắt đầu cuộc trò chuyện</p>
              <p className="text-gray-600 text-sm max-w-xs">Hỏi thông tin thêm về chuyến đi hoặc xác nhận đặt chỗ ngay!</p>
            </div>
          ) : (
            messages.map((msg, idx) => (
              <MessageItem 
                key={msg.id || idx} 
                msg={msg} 
                currentUserId={currentUserId} 
                isDriver={isDriver}
                onAcceptBooking={handleAcceptBooking}
                onRejectBooking={handleRejectBooking}
              />
            ))
          )}
          <div ref={bottomRef} />
        </div>

        {/* ── Input Bar ──────────────────────────── */}
        <div className="shrink-0 border-t border-white/10 bg-[#0a1a16] px-3 py-3">
          <div className="flex items-end gap-2">
            {/* Action buttons */}
            <div className="flex gap-1 mb-1">
              <input
                type="file"
                accept="image/*,video/*"
                ref={fileInputRef}
                className="hidden"
                onChange={handleImageSelect}
              />
              <button
                onClick={() => fileInputRef.current?.click()}
                disabled={uploadingImg}
                className="w-9 h-9 flex items-center justify-center rounded-xl hover:bg-white/10 transition-colors text-gray-400 hover:text-[#79d6b1] disabled:opacity-50"
                title="Gửi ảnh/video"
              >
                {uploadingImg
                  ? <div className="w-4 h-4 border-2 border-[#79d6b1] border-t-transparent rounded-full animate-spin" />
                  : <PhotoIcon className="w-5 h-5" />
                }
              </button>
              <button
                onClick={handleSendLocation}
                disabled={locating}
                className="w-9 h-9 flex items-center justify-center rounded-xl hover:bg-white/10 transition-colors text-gray-400 hover:text-[#79d6b1] disabled:opacity-50"
                title="Chia sẻ vị trí"
              >
                {locating
                  ? <div className="w-4 h-4 border-2 border-[#79d6b1] border-t-transparent rounded-full animate-spin" />
                  : <MapPinIcon className="w-5 h-5" />
                }
              </button>
            </div>

            {/* Text input */}
            <textarea
              value={text}
              onChange={e => setText(e.target.value)}
              onKeyDown={handleKeyDown}
              placeholder="Nhập tin nhắn..."
              rows={1}
              className="flex-1 bg-[#050d0b] border border-white/10 rounded-xl px-3 py-2.5 text-white text-sm placeholder-gray-600 resize-none outline-none focus:border-[#79d6b1]/50 transition-colors max-h-28 overflow-y-auto"
              style={{ minHeight: '40px' }}
            />

            {/* Send button */}
            <button
              onClick={handleSendText}
              disabled={!text.trim() || sending}
              className="w-9 h-9 flex items-center justify-center rounded-xl bg-[#79d6b1] text-[#050d0b] hover:bg-white transition-all disabled:opacity-40 disabled:cursor-not-allowed flex-shrink-0 mb-1"
            >
              <PaperAirplaneIcon className="w-4 h-4" />
            </button>
          </div>
        </div>

      </div>
    </div>
  );
}
