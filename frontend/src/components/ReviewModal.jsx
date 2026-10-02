import React, { useState, useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { XMarkIcon, StarIcon, PhotoIcon } from '@heroicons/react/24/outline';
import { StarIcon as StarIconSolid } from '@heroicons/react/24/solid';
import { createReviewApi } from '../services/api';

export default function ReviewModal() {
  const [isOpen, setIsOpen] = useState(false);
  const [rental, setRental] = useState(null);
  
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState('');
  const [images, setImages] = useState([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    const handleOpen = (e) => {
      setRental(e.detail.rental);
      setIsOpen(true);
      setRating(5);
      setComment('');
      setImages([]);
    };
    window.addEventListener('OPEN_REVIEW_MODAL', handleOpen);
    return () => window.removeEventListener('OPEN_REVIEW_MODAL', handleOpen);
  }, []);

  const handleImageUpload = (e) => {
    const files = Array.from(e.target.files);
    if (files.length + images.length > 5) {
      alert('Chỉ được tải lên tối đa 5 ảnh.');
      return;
    }
    const promises = files.map(file => {
      return new Promise((resolve) => {
        const reader = new FileReader();
        reader.onloadend = () => resolve(reader.result);
        reader.readAsDataURL(file);
      });
    });
    Promise.all(promises).then(base64s => {
      setImages(prev => [...prev, ...base64s]);
    });
  };

  const removeImage = (idx) => {
    setImages(images.filter((_, i) => i !== idx));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!rating) {
      alert("Vui lòng chọn số sao đánh giá!");
      return;
    }
    setLoading(true);
    try {
      const payload = {
        rentalId: rental.id,
        vehicleId: rental.vehicle.id,
        rating,
        comment,
        images
      };
      const res = await createReviewApi(payload);
      if (res?.success) {
        alert("Đánh giá thành công!");
        window.dispatchEvent(new CustomEvent('REVIEW_SUCCESS'));
        setIsOpen(false);
      } else {
        alert("Có lỗi xảy ra: " + (res?.message || 'Không thể gửi đánh giá'));
      }
    } catch (err) {
      console.error(err);
      alert("Lỗi khi gửi đánh giá.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <AnimatePresence>
      {isOpen && (
        <div className="fixed inset-0 z-[200] flex items-center justify-center p-4">
          <motion.div 
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            className="absolute inset-0 bg-slate-900/40 backdrop-blur-sm"
            onClick={() => setIsOpen(false)}
          />
          <motion.div 
            initial={{ opacity: 0, scale: 0.95, y: 20 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.95, y: 20 }}
            className="relative w-full max-w-lg bg-white rounded-3xl shadow-2xl overflow-hidden flex flex-col"
          >
            <div className="flex justify-between items-center p-6 border-b border-slate-100 bg-slate-50/50">
              <h2 className="text-xl font-bold text-slate-900">Đánh giá Hộ kinh doanh</h2>
              <button onClick={() => setIsOpen(false)} className="p-2 hover:bg-slate-200 rounded-full transition-colors">
                <XMarkIcon className="w-6 h-6 text-slate-500" />
              </button>
            </div>
            
            <form onSubmit={handleSubmit} className="p-6 overflow-y-auto max-h-[80vh]">
              <p className="text-slate-600 mb-6 text-sm">
                Bạn đang đánh giá hộ kinh doanh của xe <strong className="text-slate-900">{rental?.vehicle?.brand} {rental?.vehicle?.model}</strong>
              </p>

              <div className="flex justify-center mb-6 gap-2">
                {[1, 2, 3, 4, 5].map((star) => (
                  <button type="button" key={star} onClick={() => setRating(star)} className="focus:outline-none transition-transform hover:scale-110">
                    {star <= rating ? (
                      <StarIconSolid className="w-10 h-10 text-yellow-400" />
                    ) : (
                      <StarIcon className="w-10 h-10 text-slate-300" />
                    )}
                  </button>
                ))}
              </div>

              <div className="mb-4">
                <label className="block text-sm font-medium text-slate-700 mb-2">Chia sẻ trải nghiệm của bạn</label>
                <textarea
                  rows="4"
                  className="w-full px-4 py-3 rounded-xl border border-slate-200 focus:ring-2 focus:ring-[#00C6DD]/50 outline-none transition-all"
                  placeholder="Tuyệt vời, xe mới và chủ xe thân thiện..."
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                ></textarea>
              </div>

              <div className="mb-6">
                <label className="block text-sm font-medium text-slate-700 mb-2">Thêm hình ảnh (tối đa 5)</label>
                <div className="flex flex-wrap gap-2">
                  {images.map((src, idx) => (
                    <div key={idx} className="relative w-20 h-20 group rounded-xl overflow-hidden border border-slate-200">
                      <img src={src} alt="Upload preview" className="w-full h-full object-cover" />
                      <button type="button" onClick={() => removeImage(idx)} className="absolute inset-0 bg-black/50 text-white flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity">
                        <XMarkIcon className="w-6 h-6" />
                      </button>
                    </div>
                  ))}
                  {images.length < 5 && (
                    <label className="w-20 h-20 flex flex-col items-center justify-center border-2 border-dashed border-slate-300 rounded-xl cursor-pointer hover:border-[#00C6DD] hover:bg-slate-50 transition-colors">
                      <PhotoIcon className="w-6 h-6 text-slate-400" />
                      <input type="file" multiple accept="image/*" className="hidden" onChange={handleImageUpload} />
                    </label>
                  )}
                </div>
              </div>

              <button 
                type="submit" 
                disabled={loading}
                className="w-full py-3.5 rounded-full font-bold text-white bg-gradient-to-r from-[#00C6DD] to-[#00E5FF] hover:from-[#00B4D8] hover:to-[#00C6DD] shadow-lg hover:shadow-xl transition-all disabled:opacity-50"
              >
                {loading ? 'Đang gửi...' : 'Gửi Đánh Giá'}
              </button>
            </form>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
