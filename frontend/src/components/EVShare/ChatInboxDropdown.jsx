import React, { useEffect, useState } from 'react';
import { useAuth } from '../../context/AuthContext';
import { getMyConversationsApi } from '../../services/api';

export default function ChatInboxDropdown({ isOpen, onClose, unreadCount, setUnreadCount, onOpenChat, latestMessage }) {
  const { user } = useAuth();
  const [conversations, setConversations] = useState([]);
  const [loading, setLoading] = useState(false);

  // Lấy danh sách conversations khi mở dropdown
  useEffect(() => {
    if (isOpen && user) {
      fetchConversations();
    }
  }, [isOpen, user, latestMessage]);

  const fetchConversations = async () => {
    setLoading(true);
    try {
      const res = await getMyConversationsApi();
      const list = Array.isArray(res) ? res : res.data || [];
      // Sắp xếp theo updatedAt mới nhất
      list.sort((a, b) => new Date(b.updatedAt) - new Date(a.updatedAt));
      setConversations(list);
      
      // Update unread count tổng
      const totalUnread = list.reduce((sum, conv) => sum + (conv.unreadCount || 0), 0);
      setUnreadCount(totalUnread);
    } catch (e) {
      console.error('Lỗi tải danh sách tin nhắn:', e);
    } finally {
      setLoading(false);
    }
  };

  const handleOpenChat = (conv) => {
    onOpenChat(conv);
    onClose(); // Đóng dropdown
  };

  if (!isOpen) return null;

  return (
    <div className="absolute top-16 right-0 w-80 bg-[#0a1a16] border border-[#79d6b1]/20 rounded-2xl shadow-2xl overflow-hidden z-[100] animate-in fade-in slide-in-from-top-2">
      <div className="p-4 border-b border-white/10 flex items-center justify-between bg-[#050d0b]">
        <h3 className="text-[#79d6b1] font-bold">Tin nhắn</h3>
        <span className="text-xs text-gray-400">{conversations.length} cuộc trò chuyện</span>
      </div>

      <div className="max-h-96 overflow-y-auto custom-scrollbar">
        {loading ? (
          <div className="p-6 text-center text-gray-500 text-sm">Đang tải...</div>
        ) : conversations.length === 0 ? (
          <div className="p-6 text-center text-gray-500 text-sm">Chưa có tin nhắn nào</div>
        ) : (
          conversations.map(conv => (
            <div 
              key={conv.id} 
              onClick={() => handleOpenChat(conv)}
              className="p-3 border-b border-white/5 hover:bg-white/5 cursor-pointer transition-colors flex items-start gap-3"
            >
              <div className="w-10 h-10 rounded-full bg-[#10241e] flex items-center justify-center shrink-0 border border-[#79d6b1]/30 text-[#79d6b1] font-bold">
                {conv.otherUserName ? conv.otherUserName.charAt(0).toUpperCase() : '?'}
              </div>
              <div className="flex-1 min-w-0">
                <div className="flex justify-between items-baseline mb-0.5">
                  <p className={`text-sm truncate ${conv.unreadCount > 0 ? 'text-white font-bold' : 'text-gray-300'}`}>
                    {conv.otherUserName || 'Người dùng'}
                  </p>
                  <span className="text-[10px] text-gray-500 shrink-0 ml-2">
                    {conv.lastMessage?.sentAt ? new Date(conv.lastMessage.sentAt).toLocaleTimeString([], {hour: '2-digit', minute:'2-digit'}) : ''}
                  </span>
                </div>
                <div className="flex justify-between items-center gap-2">
                  <p className={`text-xs truncate ${conv.unreadCount > 0 ? 'text-gray-200 font-medium' : 'text-gray-500'}`}>
                    {conv.lastMessage?.senderId === user.id ? 'Bạn: ' : ''}
                    {conv.lastMessage?.messageType === 'TEXT' ? conv.lastMessage.content : 
                     conv.lastMessage?.messageType === 'IMAGE' ? '[Hình ảnh]' :
                     conv.lastMessage?.messageType === 'LOCATION' ? '[Vị trí]' : 'Chưa có tin nhắn'}
                  </p>
                  {conv.unreadCount > 0 && (
                    <span className="w-4 h-4 rounded-full bg-red-500 text-white text-[10px] flex items-center justify-center shrink-0">
                      {conv.unreadCount}
                    </span>
                  )}
                </div>
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
}
