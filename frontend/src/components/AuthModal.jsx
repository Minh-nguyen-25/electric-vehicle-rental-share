import React, { useState, useEffect } from 'react';
import { XMarkIcon, CheckCircleIcon } from '@heroicons/react/24/outline';
import { loginApi, registerApi, verifyEmailApi, resendOtpApi, oauthLoginApi, confirmOAuthLinkApi, resendOAuthLinkOtpApi, submitOAuthEmailApi, parseAuthResponse } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useGoogleLogin } from '@react-oauth/google';

export default function AuthModal({ isOpen, onClose, onForceProfile, onOwnerApply }) {
  const { login } = useAuth();
  
  // viewState can be 'LOGIN', 'REGISTER', 'OTP', 'OTP_LINK_OAUTH', or 'OAUTH_REQUIRE_EMAIL'
  const [viewState, setViewState] = useState('LOGIN');
  const [oauthMissingEmailData, setOauthMissingEmailData] = useState({ provider: '', providerId: '' });
  
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [successMsg, setSuccessMsg] = useState(null);
  
  const [cooldown, setCooldown] = useState(0);

  useEffect(() => {
    let timer;
    if (cooldown > 0) {
      timer = setTimeout(() => setCooldown(cooldown - 1), 1000);
    }
    return () => clearTimeout(timer);
  }, [cooldown]);
  // Form states
  const [formData, setFormData] = useState({
    username: '', // Used for login
    password: '',
    confirmPassword: '',
    fullName: '',
    phone: '',
    email: '',
    role: 'USER', // 'USER' or 'OWNER'
    otpCode: '',
  });

  // Initialize Facebook SDK
  useEffect(() => {
    window.fbAsyncInit = function() {
      window.FB.init({
        appId      : import.meta.env.VITE_FACEBOOK_APP_ID || '',
        cookie     : true,
        xfbml      : true,
        version    : 'v18.0'
      });
    };

    (function(d, s, id){
       var js, fjs = d.getElementsByTagName(s)[0];
       if (d.getElementById(id)) {return;}
       js = d.createElement(s); js.id = id;
       js.src = "https://connect.facebook.net/vi_VN/sdk.js";
       fjs.parentNode.insertBefore(js, fjs);
     }(document, 'script', 'facebook-jssdk'));
  }, []);

  const loginWithGoogle = useGoogleLogin({
    onSuccess: async (tokenResponse) => {
      try {
        setLoading(true);
        setError(null);
        const res = await oauthLoginApi('google', { accessToken: tokenResponse.access_token });
        if (res?.data?.requireEmailInput) {
          setOauthMissingEmailData({
            provider: res.data.provider,
            providerId: res.data.providerId,
          });
          setFormData((prev) => ({ ...prev, email: '', otpCode: '' }));
          setViewState('OAUTH_REQUIRE_EMAIL');
          return;
        }
        if (res?.data?.requireLinkingVerification) {
          setFormData((prev) => ({ ...prev, email: res.data.pendingEmail, otpCode: '' }));
          setSuccessMsg(res.data.message || 'Mã OTP đã được gửi về email của bạn để xác nhận liên kết tài khoản Google.');
          setViewState('OTP_LINK_OAUTH');
          setCooldown(60);
          return;
        }
        const { token, user } = parseAuthResponse(res);
        login(token, user);
        onClose();
        if (user.role === 'OWNER' && (!user.taxCode || !user.bankAccountNumber)) {
          setTimeout(() => onForceProfile && onForceProfile(), 300);
        }
      } catch (err) {
        setError(err.message || 'Xác thực Google thất bại.');
      } finally {
        setLoading(false);
      }
    },
    onError: () => setError('Đăng nhập Google bị hủy hoặc thất bại.')
  });

  if (!isOpen) return null;

  const handleChange = (e) => {
    setFormData({ ...formData, [e.target.name]: e.target.value });
    setError(null);
  };

  const handleRoleChange = (role) => {
    setFormData({ ...formData, role });
  };

  const validateRegistration = () => {
    const { fullName, phone, email, password, confirmPassword } = formData;
    if (!fullName.trim()) return "Họ tên không được để trống.";
    
    const phoneRegex = /^(0[3|5|7|8|9])+([0-9]{8})$/;
    if (!phoneRegex.test(phone)) return "Số điện thoại không hợp lệ (Phải bắt đầu bằng 0 và có 10 số).";
    
    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
    if (!emailRegex.test(email)) return "Địa chỉ email không hợp lệ.";
    
    if (password.length < 8) return "Mật khẩu phải chứa ít nhất 8 ký tự.";
    if (password !== confirmPassword) return "Mật khẩu nhập lại không khớp.";
    
    return null; // Valid
  };

  const loginWithFacebook = () => {
    console.log('App ID being used:', import.meta.env.VITE_FACEBOOK_APP_ID);
    if (!import.meta.env.VITE_FACEBOOK_APP_ID) {
      setError('Lỗi hệ thống: Không tìm thấy Facebook App ID trong cấu hình (.env).');
      return;
    }
    try {
      if (!window.FB || typeof window.FB.login !== 'function') {
        setError('Trình chặn quảng cáo đang chặn Facebook SDK. Vui lòng tắt AdBlock hoặc dùng trình duyệt Ẩn danh.');
        return;
      }
    } catch (e) {
      setError('Lỗi khởi tạo Facebook: ' + e.message);
      return;
    }
    
    console.log('Calling FB.login...');
    window.FB.login((response) => {
      const processLogin = async () => {
        console.log('FB.login response:', response);
        if (response.authResponse) {
          try {
            setLoading(true);
            setError(null);
            const res = await oauthLoginApi('facebook', { accessToken: response.authResponse.accessToken });
            if (res?.data?.requireEmailInput) {
              setOauthMissingEmailData({
                provider: res.data.provider,
                providerId: res.data.providerId,
              });
              setFormData((prev) => ({ ...prev, email: '', otpCode: '' }));
              setViewState('OAUTH_REQUIRE_EMAIL');
              return;
            }
            if (res?.data?.requireLinkingVerification) {
              setFormData((prev) => ({ ...prev, email: res.data.pendingEmail, otpCode: '' }));
              setSuccessMsg(res.data.message || 'Mã OTP đã được gửi về email của bạn để xác nhận liên kết tài khoản Facebook.');
              setViewState('OTP_LINK_OAUTH');
              setCooldown(60);
              return;
            }
            const { token, user } = parseAuthResponse(res);
            login(token, user);
            onClose();
            if (user.role === 'OWNER' && (!user.taxCode || !user.bankAccountNumber)) {
              setTimeout(() => onForceProfile && onForceProfile(), 300);
            }
          } catch (err) {
            setError(err.message || 'Xác thực Facebook thất bại.');
          } finally {
            setLoading(false);
          }
        } else {
          setError('Đăng nhập Facebook bị hủy hoặc thất bại.');
        }
      };
      processLogin();
    }, { scope: 'public_profile,email' });
  };

  const handleOAuth = async (provider) => {
    if (provider === 'google') {
      loginWithGoogle();
    } else if (provider === 'facebook') {
      loginWithFacebook();
    }
  };

  const handleLoginSubmit = async (e) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res = await loginApi(formData.username, formData.password);
      const { token, user } = parseAuthResponse(res);
      login(token, user);
      onClose();
      if (user.role === 'OWNER' && (!user.taxCode || !user.bankAccountNumber)) {
        setTimeout(() => onForceProfile && onForceProfile(), 300);
      }
    } catch (err) {
      setError(err.message || 'Sai tài khoản hoặc mật khẩu.');
    } finally {
      setLoading(false);
    }
  };

  const handleRegisterSubmit = async (e) => {
    e.preventDefault();
    const validationError = validateRegistration();
    if (validationError) {
      setError(validationError);
      return;
    }

    setLoading(true);
    setError(null);
    try {
      await registerApi(
        formData.fullName,
        formData.phone,
        formData.email,
        formData.password,
        formData.role
      );
      // Success, move to OTP view
      setSuccessMsg("Đăng ký thành công! Vui lòng kiểm tra Email để lấy mã xác thực.");
      setViewState('OTP');
      setCooldown(60);
    } catch (err) {
      setError(err.message || 'Đăng ký thất bại. Số điện thoại hoặc Email có thể đã tồn tại.');
    } finally {
      setLoading(false);
    }
  };

  const handleResendOtp = async () => {
    if (cooldown > 0) return;
    setLoading(true);
    setError(null);
    setSuccessMsg(null);
    try {
      if (viewState === 'OTP_LINK_OAUTH') {
        await resendOAuthLinkOtpApi(formData.email);
      } else {
        await resendOtpApi(formData.email);
      }
      setSuccessMsg("Đã gửi lại mã xác thực mới vào email của bạn.");
      setCooldown(60);
      setFormData({ ...formData, otpCode: '' }); // Clear old otp
    } catch (err) {
      setError(err.message || 'Gửi lại mã thất bại.');
    } finally {
      setLoading(false);
    }
  };

  const handleOtpSubmit = async (e) => {
    e.preventDefault();
    if (formData.otpCode.length !== 6) {
      setError("Mã xác thực phải gồm đúng 6 chữ số.");
      return;
    }

    setLoading(true);
    setError(null);
    try {
      let res;
      if (viewState === 'OTP_LINK_OAUTH') {
        res = await confirmOAuthLinkApi(formData.email, formData.otpCode);
      } else {
        res = await verifyEmailApi(formData.email, formData.otpCode);
      }
      const { token, user } = parseAuthResponse(res);
      login(token, user);
      onClose();
      if (user.role === 'OWNER') {
        setTimeout(() => onForceProfile && onForceProfile(), 300);
      } else if (formData.role === 'OWNER') {
        // Đăng ký tài khoản luôn là USER; mở form hồ sơ chủ xe để admin duyệt
        setTimeout(() => onOwnerApply && onOwnerApply(), 300);
      }
    } catch (err) {
      setError(err.message || 'Mã xác thực không đúng hoặc đã hết hạn.');
    } finally {
      setLoading(false);
    }
  };

  const handleOAuthEmailSubmit = async (e) => {
    e.preventDefault();
    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
    if (!emailRegex.test(formData.email)) {
      setError("Địa chỉ email không hợp lệ.");
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const res = await submitOAuthEmailApi(
        oauthMissingEmailData.provider,
        oauthMissingEmailData.providerId,
        formData.email
      );
      setSuccessMsg(res.data?.message || 'Mã xác thực đã được gửi về email của bạn.');
      setViewState('OTP_LINK_OAUTH');
      setCooldown(60);
    } catch (err) {
      setError(err.message || 'Gửi email xác thực thất bại.');
    } finally {
      setLoading(false);
    }
  };

  const handleOtpChange = (index, value) => {
    const val = value.replace(/[^0-9]/g, '');
    if (!val && value !== '') return;

    let currentOtp = formData.otpCode.padEnd(6, ' ').split('');
    currentOtp[index] = val || ' ';
    const newOtpString = currentOtp.join('').trim();
    
    setFormData({ ...formData, otpCode: newOtpString });
    setError(null);

    // Auto focus next
    if (val && index < 5) {
      const nextInput = document.getElementById(`otp-${index + 1}`);
      if (nextInput) {
        nextInput.focus();
      }
    }
  };

  const handleOtpKeyDown = (index, e) => {
    if (e.key === 'Backspace' && (!formData.otpCode[index] || formData.otpCode[index] === ' ') && index > 0) {
      const prevInput = document.getElementById(`otp-${index - 1}`);
      if (prevInput) {
        prevInput.focus();
      }
    }
  };

  // Renders the correct form based on state
  const renderForm = () => {
    if (viewState === 'OAUTH_REQUIRE_EMAIL') {
      return (
        <form onSubmit={handleOAuthEmailSubmit} className="flex flex-col gap-4 animate-fade-in-up">
          <div className="flex flex-col gap-2 mb-2">
            <label className="text-sm font-semibold text-slate-700">
              Địa chỉ Email của bạn
            </label>
            <p className="text-xs text-slate-500 mb-1 leading-relaxed">
              Tài khoản <span className="font-semibold text-slate-700">{oauthMissingEmailData.provider}</span> của bạn chưa chia sẻ email. Vui lòng cung cấp email chính xác để nhận thông báo đặt xe, hợp đồng và hóa đơn điện tử.
            </p>
            <input
              type="email"
              name="email"
              placeholder="ví dụ: tenban@gmail.com"
              value={formData.email}
              onChange={handleChange}
              required
              className="w-full px-4 py-3.5 rounded-2xl bg-white border border-slate-200 focus:outline-none focus:ring-2 focus:ring-[#00C6DD] focus:border-transparent transition-all text-slate-800"
            />
          </div>
          <button 
            type="submit" 
            disabled={loading || !formData.email}
            className={`w-full rounded-2xl px-8 py-4 font-bold text-white text-lg tracking-wide shadow-lg hover:scale-[1.02] transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-offset-white bg-gradient-to-r from-[#00C6DD] to-[#007EA7] focus:ring-[#00C6DD]/40 ${loading || !formData.email ? 'opacity-70 cursor-not-allowed' : ''}`}
          >
            {loading ? 'Đang gửi mã...' : 'Tiếp Tục & Nhận Mã OTP'}
          </button>

          <div className="text-center mt-2">
            <button 
              type="button" 
              onClick={() => { setViewState('LOGIN'); setError(null); }}
              className="text-sm text-slate-500 hover:text-slate-800 transition-colors"
            >
              Quay lại Đăng nhập
            </button>
          </div>
        </form>
      );
    }

    if (viewState === 'OTP' || viewState === 'OTP_LINK_OAUTH') {
      return (
        <form onSubmit={handleOtpSubmit} className="flex flex-col gap-4 animate-fade-in-up">
          <div className="flex flex-col gap-2 items-center text-center mb-4">
            <label className="text-sm font-semibold text-slate-700">
              {viewState === 'OTP_LINK_OAUTH' ? 'Nhập mã 6 chữ số để xác nhận liên kết gửi tới' : 'Nhập mã 6 chữ số vừa được gửi tới'} <br/> <span className="text-[#00C6DD] font-bold">{formData.email}</span>
            </label>
            <div className="flex justify-center gap-2 md:gap-3">
              {[0, 1, 2, 3, 4, 5].map((index) => (
                <input
                  key={index}
                  id={`otp-${index}`}
                  type="text"
                  maxLength="1"
                  value={formData.otpCode.padEnd(6, ' ')[index] !== ' ' ? formData.otpCode.padEnd(6, ' ')[index] : ''}
                  onChange={(e) => handleOtpChange(index, e.target.value)}
                  onKeyDown={(e) => handleOtpKeyDown(index, e)}
                  onFocus={(e) => e.target.select()}
                  className="w-12 h-14 md:w-14 md:h-16 text-center text-2xl font-bold glass-input-exact rounded-xl bg-white/50 border border-slate-300 hover:bg-white focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/60 focus:border-transparent outline-none transition-all shadow-sm"
                />
              ))}
            </div>
          </div>
          <button 
            type="submit" 
            disabled={loading || formData.otpCode.length < 6}
            className={`w-full rounded-2xl px-8 py-4 font-bold text-white text-lg tracking-wide shadow-lg hover:scale-[1.02] transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-offset-white bg-gradient-to-r from-[#00C6DD] to-[#007EA7] focus:ring-[#00C6DD]/40 ${loading || formData.otpCode.length < 6 ? 'opacity-70 cursor-not-allowed' : ''}`}
          >
            {loading ? 'Đang xác thực...' : (viewState === 'OTP_LINK_OAUTH' ? 'Xác Nhận Liên Kết' : 'Xác Nhận Kích Hoạt')}
          </button>

          <div className="text-center mt-2 flex flex-col items-center gap-3">
            <button 
              type="button" 
              onClick={handleResendOtp}
              disabled={cooldown > 0 || loading}
              className={`text-sm font-semibold transition-colors ${cooldown > 0 ? 'text-slate-400 cursor-not-allowed' : 'text-[#00C6DD] hover:text-[#007EA7]'}`}
            >
              {cooldown > 0 ? `Gửi lại mã sau (${cooldown}s)` : 'Gửi lại mã xác thực'}
            </button>
            <button 
              type="button" 
              onClick={() => setViewState('LOGIN')}
              className="text-sm text-slate-500 hover:text-slate-800 transition-colors"
            >
              Quay lại Đăng nhập
            </button>
          </div>
        </form>
      );
    }

    if (viewState === 'REGISTER') {
      return (
        <form onSubmit={handleRegisterSubmit} className="flex flex-col gap-4 animate-fade-in-up">
          {/* Role Toggle */}
          <div className="flex bg-slate-100 p-1.5 rounded-2xl mb-2">
            <button
              type="button"
              onClick={() => handleRoleChange('USER')}
              className={`flex-1 py-2.5 rounded-xl text-sm font-semibold transition-all duration-300 ${formData.role === 'USER' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500 hover:text-slate-700'}`}
            >
              Người Dùng
            </button>
            <button
              type="button"
              onClick={() => handleRoleChange('OWNER')}
              className={`flex-1 py-2.5 rounded-xl text-sm font-semibold transition-all duration-300 ${formData.role === 'OWNER' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500 hover:text-slate-700'}`}
            >
              Hộ Kinh Doanh
            </button>
          </div>
          {formData.role === 'OWNER' && (
            <p className="-mt-2 mb-3 text-xs text-slate-500">
              Tài khoản được tạo trước, sau đó bạn nộp hồ sơ kinh doanh để quản trị viên duyệt quyền cho thuê xe.
            </p>
          )}

          <div className="flex flex-col gap-1.5">
            <label className="text-sm font-semibold text-slate-700 ml-1">Họ và tên</label>
            <input 
              type="text" name="fullName" value={formData.fullName} onChange={handleChange} required placeholder={formData.role === 'OWNER' ? "Tên hộ kinh doanh / Cá nhân" : "Nguyễn Văn A"}
              className="w-full glass-input-exact rounded-2xl px-5 py-3.5 bg-white/50 border border-slate-200 hover:bg-white focus:bg-white focus:ring-2 focus:ring-[#9B00DD]/30 focus:border-transparent outline-none transition-all"
            />
          </div>
          
          <div className="flex flex-col gap-1.5">
            <label className="text-sm font-semibold text-slate-700 ml-1">Số điện thoại</label>
            <input 
              type="tel" name="phone" value={formData.phone} onChange={handleChange} required placeholder="0912345678" 
              className="w-full glass-input-exact rounded-2xl px-5 py-3.5 bg-white/50 border border-slate-200 hover:bg-white focus:bg-white focus:ring-2 focus:ring-[#9B00DD]/30 focus:border-transparent outline-none transition-all"
            />
          </div>

          <div className="flex flex-col gap-1.5">
            <label className="text-sm font-semibold text-slate-700 ml-1">Email</label>
            <input 
              type="email" name="email" value={formData.email} onChange={handleChange} required placeholder="example@gmail.com" 
              className="w-full glass-input-exact rounded-2xl px-5 py-3.5 bg-white/50 border border-slate-200 hover:bg-white focus:bg-white focus:ring-2 focus:ring-[#9B00DD]/30 focus:border-transparent outline-none transition-all"
            />
          </div>

          <div className="flex flex-col gap-1.5">
            <label className="text-sm font-semibold text-slate-700 ml-1">Mật khẩu</label>
            <input 
              type="password" name="password" value={formData.password} onChange={handleChange} required placeholder="Ít nhất 8 ký tự" 
              className="w-full glass-input-exact rounded-2xl px-5 py-3.5 bg-white/50 border border-slate-200 hover:bg-white focus:bg-white focus:ring-2 focus:ring-[#9B00DD]/30 focus:border-transparent outline-none transition-all"
            />
          </div>

          <div className="flex flex-col gap-1.5">
            <label className="text-sm font-semibold text-slate-700 ml-1">Nhập lại mật khẩu</label>
            <input 
              type="password" name="confirmPassword" value={formData.confirmPassword} onChange={handleChange} required placeholder="Nhập lại mật khẩu" 
              className="w-full glass-input-exact rounded-2xl px-5 py-3.5 bg-white/50 border border-slate-200 hover:bg-white focus:bg-white focus:ring-2 focus:ring-[#9B00DD]/30 focus:border-transparent outline-none transition-all"
            />
          </div>

          <button 
            type="submit" 
            disabled={loading}
            className={`w-full rounded-2xl px-8 py-4 mt-2 font-bold text-white text-lg tracking-wide shadow-lg hover:scale-[1.02] transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-offset-white bg-gradient-to-r from-[#9B00DD] to-[#4A00E0] focus:ring-[#9B00DD]/40 ${loading ? 'opacity-70 cursor-not-allowed' : ''}`}
          >
            {loading ? 'Đang xử lý...' : 'Đăng Ký Tài Khoản'}
          </button>
        </form>
      );
    }

    // Default: LOGIN
    return (
      <form onSubmit={handleLoginSubmit} className="flex flex-col gap-4 animate-fade-in-up">
        <div className="flex flex-col gap-1.5">
          <label className="text-sm font-semibold text-slate-700 ml-1">Email hoặc Số điện thoại</label>
          <input 
            type="text" name="username" value={formData.username} onChange={handleChange} required placeholder="Nhập email hoặc số điện thoại" 
            className="w-full glass-input-exact rounded-2xl px-5 py-3.5 bg-white/50 border border-slate-200 hover:bg-white focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 focus:border-transparent outline-none transition-all"
          />
        </div>

        <div className="flex flex-col gap-1.5">
          <label className="text-sm font-semibold text-slate-700 ml-1">Mật khẩu</label>
          <input 
            type="password" name="password" value={formData.password} onChange={handleChange} required placeholder="••••••••" 
            className="w-full glass-input-exact rounded-2xl px-5 py-3.5 bg-white/50 border border-slate-200 hover:bg-white focus:bg-white focus:ring-2 focus:ring-[#00C6DD]/30 focus:border-transparent outline-none transition-all"
          />
        </div>

        <div className="flex justify-end mt-[-8px]">
          <button type="button" className="text-sm text-[#00C6DD] hover:text-[#007EA7] font-medium transition-colors">
            Quên mật khẩu?
          </button>
        </div>

        <button 
          type="submit" 
          disabled={loading}
          className={`w-full rounded-2xl px-8 py-4 mt-2 font-bold text-white text-lg tracking-wide shadow-lg hover:scale-[1.02] transition-transform duration-300 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-offset-white bg-gradient-to-r from-[#00C6DD] to-[#007EA7] focus:ring-[#00C6DD]/40 ${loading ? 'opacity-70 cursor-not-allowed' : ''}`}
        >
          {loading ? 'Đang xử lý...' : 'Đăng Nhập'}
        </button>
      </form>
    );
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 backdrop-blur-sm p-4 overflow-y-auto pt-20 pb-20">
      <div className="bg-white/95 backdrop-blur-xl border border-white rounded-[32px] shadow-[0_30px_60px_rgba(0,0,0,0.1)] w-full max-w-lg overflow-hidden relative animate-fade-in-up my-auto">
        
        <button 
          onClick={onClose}
          className="absolute top-4 right-4 w-10 h-10 flex items-center justify-center rounded-full bg-slate-100 hover:bg-slate-200 transition-colors z-10 text-slate-500 hover:text-slate-900"
        >
          <XMarkIcon className="w-6 h-6" />
        </button>

        <div className="p-8 pt-10">
          <div className="text-center mb-8">
            <h2 className="text-3xl font-bold text-slate-900">
              {viewState === 'LOGIN' && 'Đăng Nhập'}
              {viewState === 'REGISTER' && 'Tạo Tài Khoản'}
              {viewState === 'OTP' && 'Xác Thực Tài Khoản'}
              {viewState === 'OTP_LINK_OAUTH' && 'Xác Thực Liên Kết'}
              {viewState === 'OAUTH_REQUIRE_EMAIL' && 'Cung Cấp Email'}
            </h2>
            <p className="text-slate-500 mt-2 text-sm">
              {viewState === 'LOGIN' && 'Chào mừng bạn trở lại với EV Rent'}
              {viewState === 'REGISTER' && 'Trải nghiệm dịch vụ xe điện đẳng cấp ngay hôm nay'}
              {viewState === 'OTP' && 'Vui lòng kiểm tra hộp thư của bạn'}
              {viewState === 'OTP_LINK_OAUTH' && 'Vui lòng kiểm tra hộp thư email để lấy mã xác nhận liên kết'}
              {viewState === 'OAUTH_REQUIRE_EMAIL' && 'Vui lòng cung cấp email để nhận thông báo và hợp đồng thuê xe'}
            </p>
          </div>

          {error && (
            <div className="mb-6 p-4 rounded-xl bg-red-50 border border-red-100 text-red-600 text-sm font-medium animate-fade-in-up">
              {error}
            </div>
          )}
          
          {successMsg && (viewState === 'OTP' || viewState === 'OTP_LINK_OAUTH') && (
            <div className="mb-6 p-4 rounded-xl bg-green-50 border border-green-100 text-green-700 text-sm font-medium flex items-center gap-2 animate-fade-in-up">
              <CheckCircleIcon className="w-5 h-5 flex-shrink-0" />
              {successMsg}
            </div>
          )}

          {/* Form Area */}
          {renderForm()}

          {/* OAuth Buttons & Footer (Only show in LOGIN view) */}
          {viewState === 'LOGIN' && (
            <>
              <div className="flex items-center my-6">
                <div className="flex-grow border-t border-slate-200"></div>
                <span className="mx-4 text-sm text-slate-400 font-medium">hoặc đăng nhập bằng</span>
                <div className="flex-grow border-t border-slate-200"></div>
              </div>

              <div className="flex flex-row gap-4">
                <button type="button" onClick={() => handleOAuth('google')} className="flex-1 flex items-center justify-center gap-3 rounded-2xl px-2 py-3.5 bg-white border border-slate-200 hover:bg-slate-50 transition-colors shadow-sm text-slate-700 font-semibold">
                  <svg className="w-5 h-5" viewBox="0 0 24 24"><path d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z" fill="#4285F4"/><path d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.16v2.84C3.99 20.53 7.7 23 12 23z" fill="#34A853"/><path d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.16C1.43 8.55 1 10.22 1 12s.43 3.45 1.16 4.93l2.85-2.22.83-.62z" fill="#FBBC05"/><path d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.16 7.07l3.68 2.84c.87-2.6 3.3-4.53 6.16-4.53z" fill="#EA4335"/></svg>
                  Google
                </button>
                <button type="button" onClick={() => handleOAuth('facebook')} className="flex-1 flex items-center justify-center gap-3 rounded-2xl px-2 py-3.5 bg-[#1877F2] hover:bg-[#166FE5] transition-colors shadow-sm text-white font-semibold">
                  <svg className="w-5 h-5 fill-current" viewBox="0 0 24 24"><path d="M24 12.073c0-6.627-5.373-12-12-12s-12 5.373-12 12c0 5.99 4.388 10.954 10.125 11.854v-8.385H7.078v-3.469h3.047V9.43c0-3.007 1.792-4.669 4.533-4.669 1.312 0 2.686.235 2.686.235v2.953H15.83c-1.491 0-1.956.925-1.956 1.874v2.25h3.328l-.532 3.469h-2.796v8.385C19.612 23.027 24 18.062 24 12.073z"/></svg>
                  Facebook
                </button>
              </div>
            </>
          )}

          {/* Toggle View Links */}
          {viewState !== 'OTP' && viewState !== 'OTP_LINK_OAUTH' && viewState !== 'OAUTH_REQUIRE_EMAIL' && (
            <div className="mt-8 text-center">
              {viewState === 'LOGIN' ? (
                <p className="text-sm text-slate-600">
                  Bạn chưa có tài khoản?{' '}
                  <button type="button" onClick={() => { setViewState('REGISTER'); setError(null); }} className="text-[#00C6DD] font-bold hover:underline focus:outline-none">
                    Đăng ký ngay
                  </button>
                </p>
              ) : (
                <p className="text-sm text-slate-600">
                  Bạn đã có tài khoản?{' '}
                  <button type="button" onClick={() => { setViewState('LOGIN'); setError(null); }} className="text-[#9B00DD] font-bold hover:underline focus:outline-none">
                    Đăng nhập
                  </button>
                </p>
              )}
            </div>
          )}

        </div>
      </div>
    </div>
  );
}
