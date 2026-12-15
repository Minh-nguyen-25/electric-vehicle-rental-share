import React, { useEffect, useState } from 'react';
import { XMarkIcon, BuildingStorefrontIcon } from '@heroicons/react/24/outline';
import { applyOwnerApi, getMyOwnerApplicationsApi } from '../services/api';

const EMPTY = { companyName: '', taxCode: '', bankName: '', bankAccountNumber: '', bankAccountOwner: '', note: '' };

const STATUS_TEXT = {
  PENDING: 'Hồ sơ đang chờ quản trị viên duyệt.',
  APPROVED: 'Hồ sơ đã được duyệt. Vui lòng đăng nhập lại để dùng tài khoản chủ xe.',
  REJECTED: 'Hồ sơ gần nhất bị từ chối.',
};

// Người dùng nộp hồ sơ để trở thành chủ xe; quản trị viên duyệt trong trang Admin.
export default function OwnerApplicationModal({ isOpen, onClose }) {
  const [form, setForm] = useState(EMPTY);
  const [latest, setLatest] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!isOpen) return;
    setError('');
    getMyOwnerApplicationsApi()
      .then((res) => setLatest(res?.data?.[0] || null))
      .catch(() => setLatest(null));
  }, [isOpen]);

  if (!isOpen) return null;

  const pending = latest?.status === 'PENDING';
  const onChange = (e) => setForm({ ...form, [e.target.name]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setLoading(true);
    setError('');
    try {
      const res = await applyOwnerApi(form);
      setLatest(res?.data || null);
      setForm(EMPTY);
    } catch (err) {
      setError(err.message || 'Gửi hồ sơ thất bại.');
    } finally {
      setLoading(false);
    }
  };

  const field = (name, label, props = {}) => (
    <label className="block text-sm">
      <span className="text-slate-600 font-medium">{label}</span>
      <input name={name} value={form[name]} onChange={onChange} disabled={pending}
        className="mt-1 w-full rounded-xl border border-slate-200 px-3 py-2 focus:outline-none focus:ring-2 focus:ring-[#00C6DD]/40 disabled:bg-slate-50"
        {...props} />
    </label>
  );

  return (
    <div className="fixed inset-0 z-[110] flex items-center justify-center bg-slate-900/40 p-4">
      <div className="w-full max-w-lg rounded-3xl bg-white p-6 shadow-xl">
        <div className="mb-4 flex items-center justify-between">
          <h3 className="flex items-center gap-2 text-lg font-bold text-slate-900">
            <BuildingStorefrontIcon className="h-6 w-6 text-[#00C6DD]" /> Đăng ký làm chủ xe
          </h3>
          <button onClick={onClose} aria-label="Đóng"><XMarkIcon className="h-6 w-6 text-slate-500" /></button>
        </div>

        {latest && (
          <div className={`mb-4 rounded-xl p-3 text-sm ${latest.status === 'REJECTED' ? 'bg-orange-50 text-orange-700' : 'bg-blue-50 text-blue-700'}`}>
            {STATUS_TEXT[latest.status]}
            {latest.status === 'REJECTED' && latest.reviewNote && <> Lý do: {latest.reviewNote}</>}
          </div>
        )}

        {!pending && latest?.status !== 'APPROVED' && (
          <form onSubmit={submit} className="space-y-3">
            {field('companyName', 'Tên hộ kinh doanh / công ty', { required: true, maxLength: 255 })}
            {field('taxCode', 'Mã số thuế', { required: true, pattern: '[0-9]{10}(-[0-9]{3})?', title: '10 số hoặc 10 số-3 số' })}
            {field('bankName', 'Ngân hàng', { required: true, maxLength: 100 })}
            {field('bankAccountNumber', 'Số tài khoản', { required: true, pattern: '[0-9]{6,20}' })}
            {field('bankAccountOwner', 'Chủ tài khoản', { required: true, maxLength: 255 })}
            {field('note', 'Ghi chú (không bắt buộc)', { maxLength: 1000 })}
            {error && <p className="text-sm text-red-600">{error}</p>}
            <button type="submit" disabled={loading}
              className="w-full rounded-full bg-slate-900 py-3 font-bold text-white disabled:opacity-60">
              {loading ? 'Đang gửi...' : 'Gửi hồ sơ'}
            </button>
          </form>
        )}
      </div>
    </div>
  );
}
