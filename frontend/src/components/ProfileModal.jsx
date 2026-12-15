import React, { useState, useEffect } from 'react';
import { XMarkIcon, CheckCircleIcon, KeyIcon } from '@heroicons/react/24/outline';
import { updateProfileApi, changePasswordApi, startContactChangeApi, confirmContactChangeApi } from '../services/api';
import { useAuth } from '../context/AuthContext';

export default function ProfileModal({ isOpen, onClose }) {
  const { user, updateUser } = useAuth();
  
  const [isChangingPassword, setIsChangingPassword] = useState(false);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [successMsg, setSuccessMsg] = useState(null);

  const [formData, setFormData] = useState({
    fullName: '',
    phone: '',
    email: '',
    companyName: '',
    taxCode: '',
    bankName: '',
    bankAccountNumber: '',
    bankAccountOwner: '',
  });

  const [passwordData, setPasswordData] = useState({
    currentPassword: '',
    newPassword: '',
    confirmNewPassword: ''
  });

  // Sync state with user context when modal opens or user changes
  useEffect(() => {
    if (user && isOpen) {
      setFormData({
        fullName: user.fullName || user.name || '',
        phone: user.phone || '',
        email: user.email || '',
        companyName: user.companyName || '',
        taxCode: user.taxCode || '',
        bankName: user.bankName || '',
        bankAccountNumber: user.bankAccountNumber || '',
        bankAccountOwner: user.bankAccountOwner || '',
      });
      
      setIsChangingPassword(false);
      setPasswordData({ currentPassword: '', newPassword: '', confirmNewPassword: '' });
      setError(null);
      setSuccessMsg(null);
    }
  }, [user, isOpen]);

  if (!isOpen || !user) return null;

  const handleChange = (e) => {
    setFormData({ ...formData, [e.target.name]: e.target.value });
    setError(null);
    setSuccessMsg(null);
  };

  const handlePasswordChange = (e) => {
    setPasswordData({ ...passwordData, [e.target.name]: e.target.value });
    setError(null);
    setSuccessMsg(null);
  };

  const handleSubmitProfile = async (e) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    setSuccessMsg(null);

    try {
      // Email/SĐT mới phải xác nhận bằng mã OTP gửi qua email trước khi lưu
      const emailChanged = (formData.email || '') !== (user.email || '');
      const phoneChanged = (formData.phone || '') !== (user.phone || '');
      let contact = { email: user.email, phone: user.phone };
      if (emailChanged || phoneChanged) {
        await startContactChangeApi(emailChanged ? formData.email : null, phoneChanged ? formData.phone : null);
        const target = emailChanged ? formData.email : user.email;
        const code = window.prompt(`Nhập mã xác nhận 6 số đã gửi tới ${target}:`);
        if (!code) throw new Error('Chưa nhập mã xác nhận, email/SĐT chưa được thay đổi.');
        const confirmed = await confirmContactChangeApi(code.trim());
        contact = { email: confirmed?.data?.email, phone: confirmed?.data?.phone };
      }
      const res = await updateProfileApi({ ...formData, ...contact });
      if (res?.data) {
        const updatedUser = {
          ...user,
          ...res.data,
          name: res.data.fullName || user.name
        };
        updateUser(updatedUser);
        setSuccessMsg("Cập nhật thông tin thành công!");
        setTimeout(() => {
          onClose();
          setSuccessMsg(null);
        }, 1500);
      }
    } catch (err) {
      setError(err.message || "Cập nhật thất bại. Vui lòng thử lại.");
    } finally {
      setLoading(false);
    }
  };

  const handleSubmitPassword = async (e) => {
    e.preventDefault();
    if (passwordData.newPassword.length < 8) {
      setError("Mật khẩu mới phải chứa ít nhất 8 ký tự.");
      return;
    }
    if (passwordData.newPassword !== passwordData.confirmNewPassword) {
      setError("Mật khẩu mới không khớp.");
      return;
    }

    setLoading(true);
    setError(null);
    setSuccessMsg(null);

    try {
      await changePasswordApi(passwordData.currentPassword, passwordData.newPassword);
      setSuccessMsg("Đổi mật khẩu thành công!");
      setTimeout(() => {
        setIsChangingPassword(false);
        setPasswordData({ currentPassword: '', newPassword: '', confirmNewPassword: '' });
        onClose();
        setSuccessMsg(null);
      }, 1500);
    } catch (err) {
      setError(err.message || "Đổi mật khẩu thất bại. Kiểm tra lại mật khẩu hiện tại.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 backdrop-blur-sm p-4 overflow-y-auto pt-20 pb-20">
      <div className="bg-white/95 backdrop-blur-xl border border-white rounded-[32px] shadow-[0_30px_60px_rgba(0,0,0,0.1)] w-full max-w-xl overflow-hidden relative animate-fade-in-up my-auto transition-all duration-300">
        
        <button 
          onClick={onClose}
          className="absolute top-4 right-4 w-10 h-10 flex items-center justify-center rounded-full bg-slate-100 hover:bg-slate-200 transition-colors z-10 text-slate-500 hover:text-slate-900"
        >
          <XMarkIcon className="w-6 h-6" />
        </button>

        <div className="p-8 pt-10">
          <div className="flex items-center justify-between mb-8">
            <div className="flex items-center gap-3">
              <h2 className="text-3xl font-bold text-slate-900">
                {isChangingPassword ? 'Đổi Mật Khẩu' : 'Thông Tin Cá Nhân'}
              </h2>
              {/* Role Badge */}
              {!isChangingPassword && (
                <span className={`px-3 py-1 text-xs font-bold rounded-full ${user.role === 'OWNER' ? 'bg-[#9B00DD]/10 text-[#9B00DD]' : 'bg-[#00C6DD]/10 text-[#00C6DD]'}`}>
                  {user.role === 'OWNER' ? 'HỘ KINH DOANH' : 'KHÁCH HÀNG'}
                </span>
              )}
            </div>
          </div>

          {error && (
            <div className="mb-6 p-4 rounded-xl bg-red-50 border border-red-100 text-red-600 text-sm font-medium animate-fade-in-up">
              {error}
            </div>
          )}
          
          {successMsg && (
            <div className="mb-6 p-4 rounded-xl bg-green-50 border border-green-100 text-green-700 text-sm font-medium flex items-center gap-2 animate-fade-in-up">
              <CheckCircleIcon className="w-5 h-5 flex-shrink-0" />
              {successMsg}
            </div>
          )}

          {isChangingPassword ? (
            /* --- PASSWORD FORM --- */
            <form onSubmit={handleSubmitPassword} className="flex flex-col gap-6 animate-fade-in-up">
              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Mật khẩu hiện tại</label>
                <input 
                  type="password" name="currentPassword" value={passwordData.currentPassword} onChange={handlePasswordChange} required
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>
              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Mật khẩu mới</label>
                <input 
                  type="password" name="newPassword" value={passwordData.newPassword} onChange={handlePasswordChange} required placeholder="Ít nhất 8 ký tự"
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>
              <div className="flex flex-col gap-1.5">
                <label className="text-sm font-semibold text-slate-700 ml-1">Nhập lại mật khẩu mới</label>
                <input 
                  type="password" name="confirmNewPassword" value={passwordData.confirmNewPassword} onChange={handlePasswordChange} required
                  className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                />
              </div>
              <div className="flex items-center gap-4 mt-2">
                <button 
                  type="button" 
                  onClick={() => { setIsChangingPassword(false); setError(null); setSuccessMsg(null); }}
                  className="flex-1 bg-slate-100 hover:bg-slate-200 text-slate-700 font-bold py-4 rounded-2xl transition-colors focus:outline-none"
                >
                  Quay Lại
                </button>
                <button 
                  type="submit" 
                  disabled={loading}
                  className={`flex-1 rounded-2xl px-8 py-4 font-bold text-white text-lg tracking-wide shadow-lg transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 bg-gradient-to-r from-[#00C6DD] to-[#007EA7] ${loading ? 'opacity-70 cursor-not-allowed' : 'hover:scale-[1.02]'}`}
                >
                  {loading ? 'Đang lưu...' : 'Lưu Mật Khẩu'}
                </button>
              </div>
            </form>
          ) : (
            /* --- PROFILE FORM --- */
            <form onSubmit={handleSubmitProfile} className="flex flex-col gap-6 animate-fade-in-up">
              
              <div className="flex flex-col gap-6">
                
                <div className="flex flex-col gap-1.5">
                  <label className="text-sm font-semibold text-slate-700 ml-1">Họ và tên</label>
                  <input 
                    type="text" name="fullName" value={formData.fullName} onChange={handleChange} required
                    className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                  />
                </div>

                <div className="flex flex-col gap-1.5">
                  <label className="text-sm font-semibold text-slate-700 ml-1">Số điện thoại</label>
                  <input 
                    type="tel" name="phone" value={formData.phone} onChange={handleChange} required
                    className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                  />
                </div>

                <div className="flex flex-col gap-1.5">
                  <label className="text-sm font-semibold text-slate-700 ml-1">Email</label>
                  <input 
                    type="email" name="email" value={formData.email} onChange={handleChange} required
                    className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                  />
                </div>

                {/* Conditional Fields based on Role for OWNER only */}
                {user.role === 'OWNER' && (
                  <>
                    <div className="flex flex-col gap-1.5">
                      <label className="text-sm font-semibold text-slate-700 ml-1">Tên Công Ty / Hộ Kinh Doanh</label>
                      <input 
                        type="text" name="companyName" value={formData.companyName} onChange={handleChange} required
                        className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                      />
                    </div>
                    <div className="flex flex-col gap-1.5">
                      <label className="text-sm font-semibold text-slate-700 ml-1">Mã số thuế</label>
                      <input 
                        type="text" name="taxCode" value={formData.taxCode} onChange={handleChange} required
                        className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                      />
                    </div>
                  </>
                )}
              </div>

              {/* Bank Fields For OWNER and ADMIN */}
              {(user.role === 'OWNER' || user.role === 'ADMIN') && (
                <div className="border-t border-slate-200 pt-6 mt-2">
                  <h3 className="text-lg font-bold text-slate-800 mb-4">Thông tin Ngân hàng</h3>
                  <div className="flex flex-col gap-6">
                    <div className="flex flex-col gap-1.5 relative">
                      <label className="text-sm font-semibold text-slate-700 ml-1">Tên Ngân hàng</label>
                      <input 
                        type="text" 
                        name="bankName" 
                        list="vietnam-banks"
                        value={formData.bankName} 
                        onChange={handleChange} 
                        placeholder="VD: Vietcombank, Techcombank, MB Bank..."
                        className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                      />
                      <datalist id="vietnam-banks">
                        <option value="Vietcombank (Ngân hàng TMCP Ngoại thương Việt Nam)" />
                        <option value="VietinBank (Ngân hàng TMCP Công Thương Việt Nam)" />
                        <option value="BIDV (Ngân hàng TMCP Đầu tư và Phát triển Việt Nam)" />
                        <option value="Agribank (Ngân hàng NN&PTNT Việt Nam)" />
                        <option value="Techcombank (Ngân hàng TMCP Kỹ thương Việt Nam)" />
                        <option value="MB (Ngân hàng TMCP Quân đội)" />
                        <option value="VPBank (Ngân hàng TMCP Việt Nam Thịnh Vượng)" />
                        <option value="ACB (Ngân hàng TMCP Á Châu)" />
                        <option value="Sacombank (Ngân hàng TMCP Sài Gòn Thương Tín)" />
                        <option value="TPBank (Ngân hàng TMCP Tiên Phong)" />
                        <option value="HDBank (Ngân hàng TMCP Phát triển TP.HCM)" />
                        <option value="VIB (Ngân hàng TMCP Quốc tế Việt Nam)" />
                        <option value="SeABank (Ngân hàng TMCP Đông Nam Á)" />
                        <option value="MSB (Ngân hàng TMCP Hàng Hải Việt Nam)" />
                        <option value="OCB (Ngân hàng TMCP Phương Đông)" />
                        <option value="LienVietPostBank (Ngân hàng TMCP Bưu Điện Liên Việt)" />
                        <option value="SHB (Ngân hàng TMCP Sài Gòn - Hà Nội)" />
                        <option value="DongA Bank (Ngân hàng TMCP Đông Á)" />
                        <option value="Eximbank (Ngân hàng TMCP Xuất Nhập khẩu Việt Nam)" />
                        <option value="Nam A Bank (Ngân hàng TMCP Nam Á)" />
                        <option value="Timo (Ngân hàng số Timo)" />
                        <option value="Cake (Ngân hàng số Cake by VPBank)" />
                        <option value="TNEX (Ngân hàng số TNEX by MSB)" />
                        <option value="ABBank (Ngân hàng TMCP An Bình)" />
                        <option value="Bac A Bank (Ngân hàng TMCP Bắc Á)" />
                        <option value="BaoViet Bank (Ngân hàng TMCP Bảo Việt)" />
                        <option value="CBBank (Ngân hàng Thương mại TNHH MTV Xây dựng Việt Nam)" />
                        <option value="GPBank (Ngân hàng Thương mại TNHH MTV Dầu Khí Toàn Cầu)" />
                        <option value="Kienlongbank (Ngân hàng TMCP Kiên Long)" />
                        <option value="NCB (Ngân hàng TMCP Quốc Dân)" />
                        <option value="OceanBank (Ngân hàng Thương mại TNHH MTV Đại Dương)" />
                        <option value="PGBank (Ngân hàng TMCP Xăng dầu Petrolimex)" />
                        <option value="Public Bank (Ngân hàng TNHH MTV Public Việt Nam)" />
                        <option value="PVcomBank (Ngân hàng TMCP Đại Chúng Việt Nam)" />
                        <option value="Saigonbank (Ngân hàng TMCP Sài Gòn Công Thương)" />
                        <option value="SCB (Ngân hàng TMCP Sài Gòn)" />
                        <option value="Shinhan Bank (Ngân hàng TNHH MTV Shinhan Việt Nam)" />
                        <option value="Standard Chartered (Ngân hàng TNHH MTV Standard Chartered Việt Nam)" />
                        <option value="UOB (Ngân hàng TNHH MTV UOB Việt Nam)" />
                        <option value="VBSP (Ngân hàng Chính sách Xã hội Việt Nam)" />
                        <option value="VDB (Ngân hàng Phát triển Việt Nam)" />
                        <option value="VietABank (Ngân hàng TMCP Việt Á)" />
                        <option value="Vietbank (Ngân hàng TMCP Việt Nam Thương Tín)" />
                        <option value="VietCapital Bank (Ngân hàng TMCP Bản Việt)" />
                        <option value="VRB (Ngân hàng Liên doanh Việt - Nga)" />
                      </datalist>
                    </div>
                    <div className="flex flex-col gap-1.5">
                      <label className="text-sm font-semibold text-slate-700 ml-1">Số tài khoản</label>
                      <input 
                        type="text" name="bankAccountNumber" value={formData.bankAccountNumber} onChange={handleChange} 
                        className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                      />
                    </div>
                    <div className="flex flex-col gap-1.5">
                      <label className="text-sm font-semibold text-slate-700 ml-1">Tên Chủ tài khoản</label>
                      <input 
                        type="text" name="bankAccountOwner" value={formData.bankAccountOwner} onChange={handleChange} 
                        placeholder="VIẾT HOA KHÔNG DẤU"
                        className="w-full rounded-2xl px-5 py-3.5 outline-none transition-all glass-input-exact bg-white/50 border border-slate-200 focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 text-slate-900"
                      />
                    </div>
                  </div>
                </div>
              )}

              {/* Actions */}
              <div className="flex items-center gap-4 mt-6">
                <button 
                  type="button" 
                  onClick={() => setIsChangingPassword(true)}
                  className="flex-1 bg-slate-100 hover:bg-slate-200 text-slate-700 font-bold py-4 rounded-2xl transition-colors focus:outline-none flex items-center justify-center gap-2"
                >
                  <KeyIcon className="w-5 h-5 text-slate-500" />
                  Đổi Mật Khẩu
                </button>

                <button 
                  type="submit" 
                  disabled={loading}
                  className={`flex-1 rounded-2xl px-8 py-4 font-bold text-white text-lg tracking-wide shadow-lg transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 bg-gradient-to-r from-[#00C6DD] to-[#007EA7] ${loading ? 'opacity-70 cursor-not-allowed' : 'hover:scale-[1.02]'}`}
                >
                  {loading ? 'Đang lưu...' : 'Lưu Thay Đổi'}
                </button>
              </div>

            </form>
          )}

        </div>
      </div>
    </div>
  );
}
