import React, { useState, useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { XMarkIcon, StarIcon, UserCircleIcon } from '@heroicons/react/24/outline';
import { StarIcon as StarIconSolid } from '@heroicons/react/24/solid';
import { getOwnerReviewsApi } from '../services/api';

export default function ReviewsListModal({ isOpen, onClose, ownerId }) {
  const [reviews, setReviews] = useState([]);
  const [loading, setLoading] = useState(true);
  const [filterStar, setFilterStar] = useState(0); // 0 means All

  useEffect(() => {
    if (isOpen && ownerId) {
      setFilterStar(0);
      fetchReviews();
    }
  }, [isOpen, ownerId]);

  const fetchReviews = async () => {
    setLoading(true);
    try {
      const res = await getOwnerReviewsApi(ownerId);
      if (res?.success && Array.isArray(res.data)) {
        setReviews(res.data);
      } else if (Array.isArray(res)) {
        setReviews(res);
      }
    } catch (err) {
      console.error(err);
    } finally {
      setLoading(false);
    }
  };

  const filteredReviews = filterStar === 0 ? reviews : reviews.filter(r => r.rating === filterStar);

  return (
    <AnimatePresence>
      {isOpen && (
        <div className="fixed inset-0 z-[300] flex items-center justify-center p-4">
          <motion.div 
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            className="absolute inset-0 bg-slate-900/60 backdrop-blur-sm"
            onClick={onClose}
          />
          <motion.div 
            initial={{ opacity: 0, scale: 0.95, y: 20 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.95, y: 20 }}
            className="relative w-full max-w-2xl bg-white rounded-3xl shadow-2xl overflow-hidden flex flex-col max-h-[85vh]"
          >
            <div className="flex justify-between items-center p-6 border-b border-slate-100 bg-slate-50/50">
              <h2 className="text-xl font-bold text-slate-900">Tất cả đánh giá</h2>
              <button onClick={onClose} className="p-2 hover:bg-slate-200 rounded-full transition-colors">
                <XMarkIcon className="w-6 h-6 text-slate-500" />
              </button>
            </div>
            
            <div className="bg-white border-b border-slate-100 p-4 flex gap-2 overflow-x-auto custom-scrollbar">
              <button 
                onClick={() => setFilterStar(0)}
                className={`shrink-0 px-4 py-2 rounded-full text-sm font-bold transition-colors ${filterStar === 0 ? 'bg-slate-900 text-white' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'}`}
              >
                Tất cả
              </button>
              {[5, 4, 3, 2, 1].map(star => (
                <button 
                  key={star}
                  onClick={() => setFilterStar(star)}
                  className={`shrink-0 flex items-center gap-1 px-4 py-2 rounded-full text-sm font-bold transition-colors ${filterStar === star ? 'bg-slate-900 text-white' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'}`}
                >
                  {star} <StarIconSolid className="w-4 h-4 text-yellow-400" />
                </button>
              ))}
            </div>

            <div className="p-6 overflow-y-auto flex-1 bg-slate-50/30">
              {loading ? (
                <div className="flex justify-center items-center py-12">
                  <div className="w-8 h-8 border-4 border-[#00C6DD]/30 border-t-[#00C6DD] rounded-full animate-spin"></div>
                </div>
              ) : filteredReviews.length === 0 ? (
                <div className="text-center py-12 text-slate-500">Chưa có đánh giá nào phù hợp.</div>
              ) : (
                <div className="space-y-4">
                  {filteredReviews.map(r => (
                    <div key={r.id} className="bg-white p-5 rounded-2xl border border-slate-100 shadow-sm">
                      <div className="flex items-center justify-between mb-3">
                        <div className="flex items-center gap-3">
                          <div className="w-10 h-10 rounded-full bg-slate-100 flex items-center justify-center">
                            <UserCircleIcon className="w-6 h-6 text-slate-400" />
                          </div>
                          <div>
                            <p className="font-bold text-slate-900 text-sm">{r.reviewerName || 'Khách hàng'}</p>
                            <p className="text-xs text-slate-500">{new Date(r.createdAt).toLocaleString('vi-VN')}</p>
                          </div>
                        </div>
                        <div className="flex">
                          {[1,2,3,4,5].map(s => (
                            s <= r.rating ? 
                            <StarIconSolid key={s} className="w-4 h-4 text-yellow-400" /> : 
                            <StarIcon key={s} className="w-4 h-4 text-slate-300" />
                          ))}
                        </div>
                      </div>
                      
                      {r.comment && <p className="text-sm text-slate-700 mb-3">{r.comment}</p>}
                      
                      {r.images && r.images.length > 0 && (
                        <div className="flex flex-wrap gap-2">
                          {r.images.map((img, i) => (
                            <img key={i} src={img} alt="Review" className="w-20 h-20 rounded-xl object-cover border border-slate-200" />
                          ))}
                        </div>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
