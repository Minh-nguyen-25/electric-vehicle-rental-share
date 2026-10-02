import React, { useState } from 'react';
import { XMarkIcon } from '@heroicons/react/24/outline';
import { StarIcon as StarIconSolid } from '@heroicons/react/24/solid';
import { StarIcon } from '@heroicons/react/24/outline';
import { createTripReviewApi } from '../../services/api';

const QUICK_TAGS = [
  'Đúng giờ', 'Thân thiện', 'Xe sạch sẽ', 'Lái xe an toàn',
  'Vui vẻ', 'Nhiệt tình', 'Chuyên nghiệp', 'Giá hợp lý'
];

export default function TripReviewModal({ isOpen, onClose, booking, onSuccess }) {
  const [rating, setRating] = useState(5);
  const [hoverRating, setHoverRating] = useState(0);
  const [selectedTags, setSelectedTags] = useState([]);
  const [comment, setComment] = useState('');
  const [loading, setLoading] = useState(false);

  if (!isOpen || !booking) return null;

  const toggleTag = (tag) => {
    setSelectedTags(prev =>
      prev.includes(tag) ? prev.filter(t => t !== tag) : [...prev, tag]
    );
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!rating) return;
    setLoading(true);
    try {
      const payload = {
        bookingId: booking.id,
        rating,
        tags: selectedTags,
        comment
      };
      const res = await createTripReviewApi(payload);
      if (res && !res.error) {
        onSuccess?.();
        onClose();
      } else {
        alert(res?.message || 'Có lỗi xảy ra khi gửi đánh giá.');
      }
    } catch (err) {
      console.error(err);
      alert('Lỗi khi gửi đánh giá.');
    } finally {
      setLoading(false);
    }
  };

  const displayRating = hoverRating || rating;

  return (
    <div className="fixed inset-0 z-[200] flex items-center justify-center p-4">
      <div className="absolute inset-0 bg-black/80 backdrop-blur-sm" onClick={onClose} />

      <div className="relative w-full max-w-lg bg-[#050d0b] border border-[#79d6b1]/20 rounded-2xl shadow-2xl overflow-hidden flex flex-col animate-in fade-in zoom-in-95">
        {/* Header */}
        <div className="flex justify-between items-center px-6 py-4 border-b border-white/10 bg-[#0a1a16]">
          <h2 className="text-lg font-bold text-white">Đánh giá chuyến đi</h2>
          <button onClick={onClose} className="p-2 rounded-full hover:bg-white/10 transition-colors text-gray-400 hover:text-white">
            <XMarkIcon className="w-5 h-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-6 overflow-y-auto max-h-[75vh] space-y-6">
          {/* Trip info */}
          <div className="bg-white/5 rounded-xl p-4 border border-white/10">
            <p className="text-sm text-gray-400 mb-1">Chuyến đi của</p>
            <p className="text-white font-semibold">{booking.postAuthorName || 'Tài xế'}</p>
            <div className="flex items-center gap-2 mt-2 text-sm text-gray-300">
              <span className="text-green-400">●</span>
              <span className="line-clamp-1">{booking.postOriginName}</span>
            </div>
            <div className="flex items-center gap-2 text-sm text-gray-300">
              <span className="text-red-400">●</span>
              <span className="line-clamp-1">{booking.postDestinationName}</span>
            </div>
          </div>

          {/* Star rating */}
          <div className="text-center">
            <p className="text-sm text-gray-400 mb-3">Bạn đánh giá chuyến đi này thế nào?</p>
            <div className="flex justify-center gap-2">
              {[1, 2, 3, 4, 5].map((star) => (
                <button
                  type="button"
                  key={star}
                  onClick={() => setRating(star)}
                  onMouseEnter={() => setHoverRating(star)}
                  onMouseLeave={() => setHoverRating(0)}
                  className="focus:outline-none transition-transform hover:scale-125"
                >
                  {star <= displayRating ? (
                    <StarIconSolid className="w-10 h-10 text-yellow-400" />
                  ) : (
                    <StarIcon className="w-10 h-10 text-gray-600" />
                  )}
                </button>
              ))}
            </div>
            <p className="text-xs text-gray-500 mt-2">
              {displayRating === 1 && 'Rất tệ'}
              {displayRating === 2 && 'Tệ'}
              {displayRating === 3 && 'Bình thường'}
              {displayRating === 4 && 'Tốt'}
              {displayRating === 5 && 'Tuyệt vời'}
            </p>
          </div>

          {/* Quick tags */}
          <div>
            <p className="text-sm text-gray-400 mb-3">Điều bạn ấn tượng (tùy chọn)</p>
            <div className="flex flex-wrap gap-2">
              {QUICK_TAGS.map(tag => (
                <button
                  type="button"
                  key={tag}
                  onClick={() => toggleTag(tag)}
                  className={`px-3 py-1.5 rounded-full text-xs font-semibold transition-all border ${
                    selectedTags.includes(tag)
                      ? 'bg-[#79d6b1]/20 text-[#79d6b1] border-[#79d6b1]/40'
                      : 'bg-white/5 text-gray-400 border-white/10 hover:border-white/20'
                  }`}
                >
                  {tag}
                </button>
              ))}
            </div>
          </div>

          {/* Comment */}
          <div>
            <label className="block text-sm text-gray-400 mb-2">Chia sẻ thêm (tùy chọn)</label>
            <textarea
              rows="3"
              className="w-full px-4 py-3 rounded-xl bg-white/5 border border-white/10 text-white placeholder-gray-500 focus:ring-2 focus:ring-[#79d6b1]/50 focus:border-[#79d6b1]/30 outline-none transition-all resize-none"
              placeholder="Chuyến đi rất tuyệt, tài xế thân thiện..."
              value={comment}
              onChange={(e) => setComment(e.target.value)}
            />
          </div>

          {/* Submit */}
          <button
            type="submit"
            disabled={loading}
            className="w-full py-3.5 rounded-full font-bold text-black bg-gradient-to-r from-[#79d6b1] to-[#5ec49a] hover:from-[#6dcca5] hover:to-[#4db889] shadow-lg hover:shadow-xl transition-all disabled:opacity-50"
          >
            {loading ? 'Đang gửi...' : 'Gửi Đánh Giá'}
          </button>
        </form>
      </div>
    </div>
  );
}
