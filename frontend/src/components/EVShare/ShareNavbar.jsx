import React, { useState, useEffect, useRef } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { UserCircleIcon, ArrowRightOnRectangleIcon, ChatBubbleLeftEllipsisIcon } from '@heroicons/react/24/outline';
import AuthModal from '../AuthModal';
import ProfileModal from '../ProfileModal';
import TripChatModal from './TripChatModal';
import PostTripModal from './PostTripModal';
import ChatInboxDropdown from './ChatInboxDropdown';
import MyTripsModal from './MyTripsModal';
import { getMyConversationsApi } from '../../services/api';
import { stompService } from '../../services/stompService';

export default function ShareNavbar({ onPostSuccess }) {
  const { user, logout, isAuthModalOpen, openAuthModal, closeAuthModal } = useAuth();
  const [isProfileModalOpen, setIsProfileModalOpen] = useState(false);
  const [isPostModalOpen, setIsPostModalOpen] = useState(false);
  const [isMyTripsModalOpen, setIsMyTripsModalOpen] = useState(false);
  const [isInboxOpen, setIsInboxOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);
  const [activeChatConv, setActiveChatConv] = useState(null);
  const [toastMessage, setToastMessage] = useState(null);
  const inboxRef = useRef(null);
  const activeChatConvRef = useRef(null);

  useEffect(() => {
    const handleClickOutside = (event) => {
      if (inboxRef.current && !inboxRef.current.contains(event.target)) {
        setIsInboxOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  useEffect(() => {
    activeChatConvRef.current = activeChatConv;
  }, [activeChatConv]);

  useEffect(() => {
    if (!user) return;
    getMyConversationsApi().then(res => {
      const list = Array.isArray(res) ? res : res.data || [];
      const total = list.reduce((sum, conv) => sum + (conv.unreadCount || 0), 0);
      setUnreadCount(total);
    }).catch(e => console.error(e));

    const handleNewMsg = (newMsg) => {
      // Nếu đang mở đúng cuộc trò chuyện này thì không cần báo notification
      if (activeChatConvRef.current && activeChatConvRef.current.id === newMsg.conversationId) {
        return;
      }
      setUnreadCount(prev => prev + 1);
      setToastMessage({
        id: newMsg.id,
        conversationId: newMsg.conversationId,
        otherUserName: newMsg.senderName,
        avatar: newMsg.senderAvatar,
        content: newMsg.messageType === 'TEXT' ? newMsg.content : (newMsg.messageType === 'IMAGE' ? '[Hình ảnh]' : '[Vị trí]')
      });
      setTimeout(() => {
        setToastMessage(prev => prev && prev.id === newMsg.id ? null : prev);
      }, 5000);
    };

    // Gọi connect trước (sẽ bắt đầu kết nối WS)
    // rồi subscribeUserInbox ngay lập tức — hàm này tự xếp hàng chờ nếu chưa kết nối xong
    stompService.connect();
    stompService.subscribeUserInbox(user.id, handleNewMsg);

    return () => {
      if (user?.id) stompService.unsubscribeUserInbox(user.id);
    };
  }, [user]);

  return (
    <>
      <nav className="fixed top-0 left-0 right-0 z-50 bg-[#050d0b]/80 backdrop-blur-lg border-b border-[#79d6b1]/10">
        <div className="max-w-7xl mx-auto px-6 h-20 flex items-center justify-between">
          
          {/* Logo */}
          <Link to="/" className="flex flex-col items-center justify-center relative group cursor-pointer focus:outline-none">
            <div className="text-3xl font-black tracking-widest text-transparent bg-clip-text bg-gradient-to-r from-[#79d6b1] to-[#317967]">
              EV SHARE
            </div>
          </Link>

          {/* Center Links */}
          <div className="hidden md:flex space-x-8 text-sm font-medium tracking-wider text-gray-300">
            <a href="#" className="hover:text-[#79d6b1] transition-colors">TÌM CHUYẾN ĐI</a>
            {user ? (
              <>
                <button
                  onClick={() => setIsPostModalOpen(true)}
                  className="hover:text-[#79d6b1] transition-colors"
                >
                  ĐĂNG CHUYẾN ĐI
                </button>
                <button
                  onClick={() => setIsMyTripsModalOpen(true)}
                  className="hover:text-[#79d6b1] transition-colors"
                >
                  CHUYẾN ĐI CỦA TÔI
                </button>
              </>
            ) : (
              <button
                onClick={openAuthModal}
                className="hover:text-[#79d6b1] transition-colors"
              >
                ĐĂNG CHUYẾN ĐI
              </button>
            )}
          </div>

          {/* Right Actions */}
          <div className="flex items-center space-x-6">
            {!user ? (
              <button
                onClick={openAuthModal}
                className="px-6 py-2 rounded-full border border-[#79d6b1] text-[#79d6b1] hover:bg-[#79d6b1] hover:text-[#050d0b] transition-all font-medium text-sm tracking-wide shadow-[0_0_15px_rgba(121,214,177,0.2)]"
              >
                ĐĂNG NHẬP
              </button>
            ) : (
              <div className="flex items-center space-x-4">
                <div className="relative" ref={inboxRef}>
                  <button 
                    onClick={() => setIsInboxOpen(!isInboxOpen)}
                    className="text-gray-300 hover:text-[#79d6b1] transition-colors relative"
                  >
                    <ChatBubbleLeftEllipsisIcon className="w-6 h-6" />
                    {unreadCount > 0 && <span className="absolute -top-1 -right-1 bg-red-500 text-white text-[10px] w-4 h-4 rounded-full flex items-center justify-center">{unreadCount > 99 ? '99+' : unreadCount}</span>}
                  </button>
                  
                  <ChatInboxDropdown 
                    isOpen={isInboxOpen} 
                    onClose={() => setIsInboxOpen(false)} 
                    unreadCount={unreadCount} 
                    setUnreadCount={setUnreadCount} 
                    onOpenChat={(conv) => setActiveChatConv(conv)}
                    latestMessage={toastMessage}
                  />
                </div>
                
                <button 
                  onClick={() => setIsProfileModalOpen(true)}
                  className="flex items-center space-x-2 text-gray-300 hover:text-[#79d6b1] transition-colors"
                >
                  <UserCircleIcon className="w-8 h-8" />
                  <span className="text-sm font-medium hidden md:block">{user.fullName || 'Người dùng'}</span>
                </button>
                
                <button
                  onClick={logout}
                  className="text-gray-400 hover:text-red-400 transition-colors"
                  title="Đăng xuất"
                >
                  <ArrowRightOnRectangleIcon className="w-6 h-6" />
                </button>
              </div>
            )}
          </div>
        </div>
      </nav>

      <AuthModal isOpen={isAuthModalOpen} onClose={closeAuthModal} />
      <ProfileModal isOpen={isProfileModalOpen} onClose={() => setIsProfileModalOpen(false)} />
      <MyTripsModal isOpen={isMyTripsModalOpen} onClose={() => setIsMyTripsModalOpen(false)} />
      <PostTripModal
        isOpen={isPostModalOpen}
        onClose={() => setIsPostModalOpen(false)}
        onSuccess={() => { setIsPostModalOpen(false); onPostSuccess?.(); }}
      />
      {activeChatConv && (
        <TripChatModal
          conversationId={activeChatConv.id}
          otherUserName={activeChatConv.otherUserName}
          postId={activeChatConv.postId}
          postAuthorId={activeChatConv.postAuthorId}
          onClose={() => {
            setActiveChatConv(null);
            getMyConversationsApi().then(res => {
              const list = Array.isArray(res) ? res : res.data || [];
              const total = list.reduce((sum, conv) => sum + (conv.unreadCount || 0), 0);
              setUnreadCount(total);
            }).catch(e => console.error(e));
          }}
        />
      )}

      {/* GLOBAL TOAST NOTIFICATION */}
      {toastMessage && (
        <div 
          onClick={() => {
            setActiveChatConv({ id: toastMessage.conversationId, otherUserName: toastMessage.otherUserName });
            setToastMessage(null);
          }}
          className="fixed bottom-6 right-6 w-80 bg-[#0a1a16] border border-[#79d6b1]/40 rounded-2xl shadow-[0_10px_40px_rgba(121,214,177,0.15)] p-4 flex items-start gap-3 z-[100] cursor-pointer hover:bg-[#0c241e] transition-colors animate-in slide-in-from-bottom-8 fade-in"
        >
          <div className="w-10 h-10 rounded-full bg-[#10241e] flex items-center justify-center shrink-0 border border-[#79d6b1]/30 text-[#79d6b1] font-bold overflow-hidden">
            {toastMessage.avatar ? <img src={toastMessage.avatar} className="w-full h-full object-cover" /> : toastMessage.otherUserName.charAt(0).toUpperCase()}
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-sm text-[#79d6b1] font-bold truncate">Tin nhắn mới từ {toastMessage.otherUserName}</p>
            <p className="text-xs text-gray-200 mt-1 truncate">{toastMessage.content}</p>
          </div>
          <button onClick={(e) => { e.stopPropagation(); setToastMessage(null); }} className="text-gray-500 hover:text-white">✕</button>
        </div>
      )}
    </>
  );
}
