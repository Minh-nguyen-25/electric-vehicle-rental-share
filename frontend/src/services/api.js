const BASE_URL = 'http://localhost:8080';

const ACCESS_KEY = 'evrent_token';
const REFRESH_KEY = 'evrent_refresh_token';

// Lưu cặp token từ AuthResponse (login, verify, OAuth, refresh, đổi mật khẩu)
export function storeTokens(authData) {
  if (authData?.token) localStorage.setItem(ACCESS_KEY, authData.token);
  if (authData?.refreshToken) localStorage.setItem(REFRESH_KEY, authData.refreshToken);
}

export function clearTokens() {
  localStorage.removeItem(ACCESS_KEY);
  localStorage.removeItem(REFRESH_KEY);
}

// Một lần refresh dùng chung cho mọi request đang gặp 401 cùng lúc
let refreshInFlight = null;
export function refreshSession() {
  const refreshToken = localStorage.getItem(REFRESH_KEY);
  if (!refreshToken) return Promise.resolve(false);
  if (!refreshInFlight) {
    refreshInFlight = fetch(`${BASE_URL}/auth/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    })
      .then(async (res) => {
        if (!res.ok) return false;
        const body = await res.json().catch(() => null);
        storeTokens(body?.data);
        return !!body?.data?.token;
      })
      .catch(() => false)
      .finally(() => { refreshInFlight = null; });
  }
  return refreshInFlight;
}

// Generic API caller với JWT token support; tự làm mới access token khi nhận 401
async function apiCall(endpoint, options = {}, retried = false) {
  const token = localStorage.getItem(ACCESS_KEY);

  const headers = {
    'Content-Type': 'application/json',
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...options.headers,
  };

  const response = await fetch(`${BASE_URL}${endpoint}`, {
    ...options,
    headers,
  });

  if (response.status === 401 && !retried && token && !endpoint.startsWith('/auth/')) {
    if (await refreshSession()) {
      return apiCall(endpoint, options, true);
    }
    clearTokens();
    window.dispatchEvent(new Event('evrent-session-expired'));
  }

  const data = await response.json().catch(() => null);

  if (!response.ok) {
    // Ưu tiên message từ backend
    let msg = data?.message || data?.error || `Lỗi từ máy chủ (${response.status})`;
    // Lỗi @Valid: backend trả { message: 'Validation failed', data: { field: lỗi } }
    if (data?.data && typeof data.data === 'object' && !Array.isArray(data.data)) {
      const details = Object.entries(data.data).map(([field, err]) => `${field}: ${err}`).join('; ');
      if (details) msg = `Dữ liệu không hợp lệ — ${details}`;
    }
    throw new Error(msg);
  }

  return data;
}

export const logoutApi = () => {
  const refreshToken = localStorage.getItem(REFRESH_KEY);
  clearTokens();
  if (!refreshToken) return Promise.resolve();
  return fetch(`${BASE_URL}/auth/logout`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ refreshToken }),
  }).catch(() => {});
};

// ─── AUTH ───────────────────────────────────────────────────

// Đăng nhập bằng Email hoặc SĐT + mật khẩu
export async function loginApi(username, password) {
  return apiCall('/auth/login', {
    method: 'POST',
    body: JSON.stringify({ username, password }),
  });
}

// Đổi mật khẩu – yêu cầu đăng nhập (Bearer JWT token)
export async function changePasswordApi(currentPassword, newPassword) {
  const res = await apiCall('/auth/change-password', {
    method: 'POST',
    body: JSON.stringify({ currentPassword, newPassword }),
  });
  // Các phiên khác đã bị thu hồi; phiên này nhận token mới
  storeTokens(res?.data);
  return res;
}

// Đăng ký tài khoản mới
export async function registerApi(fullName, phone, email, password, role) {
  return apiCall('/auth/register/phone', {
    method: 'POST',
    body: JSON.stringify({ fullName, phone, email, password, role }),
  });
}

// Xác thực OTP 6 chữ số gửi về email
export async function verifyEmailApi(email, code) {
  return apiCall('/auth/verify-email', {
    method: 'POST',
    body: JSON.stringify({ email, code }),
  });
}

// Gửi lại mã OTP
export async function resendOtpApi(email) {
  return apiCall('/auth/resend-otp', {
    method: 'POST',
    body: JSON.stringify({ email }),
  });
}

// Quên mật khẩu – gửi mật khẩu mới về email
export async function forgotPasswordApi(email) {
  return apiCall('/auth/forgot-password', {
    method: 'POST',
    body: JSON.stringify({ email }),
  });
}

// Đăng nhập bằng Google / Facebook OAuth
// provider: 'google' | 'facebook'
// payload: { accessToken, idToken, providerId, email, fullName, avatarUrl }
export async function oauthLoginApi(provider, payload) {
  return apiCall('/auth/oauth/login', {
    method: 'POST',
    body: JSON.stringify({
      provider,
      accessToken: payload.accessToken || '',
      idToken: payload.idToken || '',
      providerId: payload.providerId || '',
      email: payload.email || '',
      fullName: payload.fullName || '',
      avatarUrl: payload.avatarUrl || '',
    }),
  });
}

// Xác nhận liên kết tài khoản OAuth (nhập mã OTP gửi về email)
export async function confirmOAuthLinkApi(email, code) {
  return apiCall('/auth/oauth/confirm-link', {
    method: 'POST',
    body: JSON.stringify({ email, code }),
  });
}

// Gửi lại mã OTP xác nhận liên kết tài khoản OAuth
export async function resendOAuthLinkOtpApi(email) {
  return apiCall(`/auth/oauth/resend-link-otp?email=${encodeURIComponent(email)}`, {
    method: 'POST',
  });
}

// Bổ sung email khi đăng nhập bằng OAuth mà provider (Facebook) không trả về email
export async function submitOAuthEmailApi(provider, providerId, email) {
  return apiCall('/auth/oauth/submit-email', {
    method: 'POST',
    body: JSON.stringify({ provider, providerId, email }),
  });
}

// ─── PROFILE ─────────────────────────────────────────────────

// Lấy thông tin profile khách hàng đang đăng nhập
export async function getProfileApi() {
  return apiCall('/profiles/me', { method: 'GET' });
}

// Cập nhật thông tin profile khách hàng đang đăng nhập
// Đổi email/SĐT: gửi mã OTP rồi xác nhận
export const startContactChangeApi = (email, phone) =>
  apiCall('/profiles/me/contact-change', { method: 'POST', body: JSON.stringify({ email, phone }) });
export const confirmContactChangeApi = (code) =>
  apiCall('/profiles/me/contact-change/confirm', { method: 'POST', body: JSON.stringify({ code }) });

export async function updateProfileApi(profileData) {
  return apiCall('/profiles/me', {
    method: 'PUT',
    body: JSON.stringify(profileData),
  });
}

// ─── VEHICLES / STATIONS ─────────────────────────────────────

export async function getVehiclesApi(status = '', ownerId = '', startTime = '', endTime = '') {
  const params = new URLSearchParams();
  if (status && status !== 'ALL') params.append('status', status);
  if (ownerId) params.append('ownerId', ownerId);
  if (startTime) params.append('startTime', startTime);
  if (endTime) params.append('endTime', endTime);
  
  const query = params.toString() ? `?${params.toString()}` : '';
  return apiCall(`/vehicles${query}`, { method: 'GET' });
}

export async function getNearbyVehicles(lat, lng, radiusKm = 10) {
  return apiCall(`/vehicles/nearby?lat=${lat}&lng=${lng}&radiusKm=${radiusKm}`, { method: 'GET' });
}

export async function getVehicleByIdApi(id) {
  return apiCall(`/vehicles/${id}`, { method: 'GET' });
}

export async function updateVehicleApi(vehicleId, payload) {
  return apiCall(`/vehicles/${vehicleId}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export async function getMyVehiclesApi() {
  return apiCall('/vehicles/me', { method: 'GET' });
}

export async function createVehicleApi(vehicleData) {
  return apiCall('/vehicles', {
    method: 'POST',
    body: JSON.stringify(vehicleData),
  });
}

export async function getBookedSlotsApi(vehicleId) {
  return apiCall(`/rentals/vehicle/${vehicleId}/booked-slots`, { method: 'GET' });
}

export async function updateVehicleStatusApi(vehicleId, status) {
  return apiCall(`/vehicles/${vehicleId}/status?status=${status}`, {
    method: 'PATCH',
  });
}

export async function getStationsApi() {
  return apiCall('/stations', { method: 'GET' });
}

// ─── REVIEWS ─────────────────────────────────────────────────

export async function getVehicleReviewsApi(vehicleId) {
  return apiCall(`/reviews/vehicle/${vehicleId}`, { method: 'GET' });
}

// ─── COUPONS ─────────────────────────────────────────────────

export async function validateCouponApi(code) {
  return apiCall(`/coupons/validate/${code}`, { method: 'GET' });
}

// ─── NOTIFICATIONS ─────────────────────────────────────────────

export async function getNotificationsApi() {
  return apiCall('/notifications', { method: 'GET' });
}

export async function getUnreadNotificationsCountApi() {
  return apiCall('/notifications/unread-count', { method: 'GET' });
}

export async function markNotificationReadApi(id) {
  return apiCall(`/notifications/${id}/read`, { method: 'PATCH' });
}

export async function markAllNotificationsReadApi() {
  return apiCall('/notifications/read-all', { method: 'PATCH' });
}

// Payment APIs
export const paymentDoneApi = (id) => apiCall(`/rentals/${id}/payment-done`, { method: 'POST' });
export const confirmPaymentApi = (id, orderCode) => apiCall(`/rentals/${id}/confirm-payment`, { method: 'POST', body: JSON.stringify({ orderCode }) });

// ─── HELPER ──────────────────────────────────────────────────

// Parse profile object từ AuthResponse thực tế của Spring Boot:
// { success: true, data: { token: "...", tokenType: "Bearer", expiresInDays: 7, profile: { ... } } }
export function parseAuthResponse(res) {
  // res là toàn bộ JSON body từ backend (ApiResponse<AuthResponse>)
  const authData = res?.data;                        // AuthResponse object
  const token = authData?.token || '';
  storeTokens(authData);
  const profile = authData?.profile || {};

  return {
    token,
    user: {
      id: profile.id || '',
      fullName: profile.fullName || '',
      name: profile.fullName || '',
      email: profile.email || '',
      phone: profile.phone || '',
      role: profile.role || 'USER',
      avatarUrl: profile.avatarUrl || '',
      isVerified: profile.isVerified ?? false,
      emailVerified: profile.emailVerified ?? false,
      cccdNumber: profile.cccdNumber || '',
      licenseNumber: profile.licenseNumber || '',
      licenseClass: profile.licenseClass || '',
      companyName: profile.companyName || '',
      taxCode: profile.taxCode || '',
      bankName: profile.bankName || '',
      bankAccountNumber: profile.bankAccountNumber || '',
      bankAccountOwner: profile.bankAccountOwner || '',
    },
  };
}

// ─── RENTALS & PAYMENTS ──────────────────────────────────────

export async function getMyRentalsApi() {
  return apiCall('/rentals/me', { method: 'GET' });
}

export async function getOwnerRentalsApi(status = '') {
  const query = status ? `?status=${status}` : '';
  return apiCall(`/rentals/owner${query}`, { method: 'GET' });
}

export async function getRentalByIdApi(rentalId) {
  return apiCall(`/rentals/${rentalId}`, { method: 'GET' });
}

export async function createRentalApi(rentalData) {
  return apiCall('/rentals', {
    method: 'POST',
    body: JSON.stringify(rentalData),
  });
}

export async function updateRentalApi(rentalId, updateData) {
  return apiCall(`/rentals/${rentalId}`, {
    method: 'PUT',
    body: JSON.stringify(updateData),
  });
}

export async function cancelRentalApi(rentalId, reason) {
  return apiCall(`/rentals/${rentalId}/cancel`, {
    method: 'POST',
    body: JSON.stringify({ reason }),
  });
}

export async function returnRentalApi(rentalId) {
  return apiCall(`/rentals/${rentalId}/return`, {
    method: 'POST'
  });
}

export async function updateRentalStatusApi(rentalId, status) {
  return apiCall(`/rentals/${rentalId}/status?status=${status}`, {
    method: 'PATCH'
  });
}

export async function createPaymentApi(rentalId, paymentMethod) {
  return apiCall(`/payments/rental/${rentalId}`, {
    method: 'POST',
    body: JSON.stringify({ method: paymentMethod }),
  });
}

export const createReviewApi = (data) => {
    return apiCall('/reviews', {
        method: 'POST',
        body: JSON.stringify(data),
    });
};

export const getOwnerReviewsApi = (ownerId) => {
    return apiCall(`/reviews/owner/${ownerId}`, { method: 'GET' });
};

export const getOwnerReviewStatsApi = (ownerId) => {
    return apiCall(`/reviews/owner/${ownerId}/stats`, { method: 'GET' });
};

// ─── ADMIN ──────────────────────────────────────────────────

export const getAdminDashboardStatsApi = (month, year) =>
  apiCall(`/admin/dashboard/stats?month=${month}&year=${year}`, { method: 'GET' });

export const getAdminLowRatedOwnersApi = (threshold = 4.0, minReviews = 3) =>
  apiCall(`/admin/owners/low-rated?threshold=${threshold}&minReviews=${minReviews}`, { method: 'GET' });

export const banUserApi = (userId, reason) =>
  apiCall(`/admin/users/${userId}/ban`, { method: 'POST', body: JSON.stringify({ reason }) });

export const unbanUserApi = (userId) =>
  apiCall(`/admin/users/${userId}/unban`, { method: 'POST' });

export const getAdminReportsApi = (status) => {
  const query = status ? `?status=${status}` : '';
  return apiCall(`/admin/reports${query}`, { method: 'GET' });
};

export const updateReportApi = (reportId, data) =>
  apiCall(`/admin/reports/${reportId}`, { method: 'PUT', body: JSON.stringify(data) });

export const getAdminFrequentlyReportedUsersApi = (threshold = 3) =>
  apiCall(`/admin/users/frequently-reported?threshold=${threshold}`, { method: 'GET' });

export const getAdminCommissionsApi = (month, year) =>
  apiCall(`/admin/commissions?month=${month}&year=${year}`, { method: 'GET' });

export const generateCommissionsApi = (month, year) =>
  apiCall(`/admin/commissions/generate?month=${month}&year=${year}`, { method: 'POST' });

export const markCommissionPaidApi = (invoiceId) =>
  apiCall(`/admin/commissions/${invoiceId}/paid`, { method: 'POST' });

export const getCommissionDetailsApi = (id) =>
  apiCall(`/commissions/${id}`);

export const getOwnerRevenuesApi = (month, year) =>
  apiCall(`/admin/revenue/owners?month=${month}&year=${year}`);

// ─── REPORTS (User-facing) ──────────────────────────────────

export const createReportApi = (data) =>
  apiCall('/reports', { method: 'POST', body: JSON.stringify(data) });

export const getMyReportsApi = () =>
  apiCall('/reports/me', { method: 'GET' });

// ─── TRIP POSTS (EV Share) ────────────────────────────────────────────────────

export const createTripPostApi = (data) =>
  apiCall('/trip-posts', { method: 'POST', body: JSON.stringify(data) });

export const updateTripPostApi = (id, data) =>
  apiCall(`/trip-posts/${id}`, { method: 'PUT', body: JSON.stringify(data) });

export const getTripPostApi = (id) =>
  apiCall(`/trip-posts/${id}`);

export const searchTripPostsApi = (params) => {
  const query = new URLSearchParams();
  if (params.origin) query.append('origin', params.origin);
  if (params.destination) query.append('destination', params.destination);
  if (params.postType) query.append('postType', params.postType);
  if (params.vehicleType) query.append('vehicleType', params.vehicleType);
  if (params.genderPref) query.append('genderPref', params.genderPref);
  return apiCall(`/trip-posts/search?${query.toString()}`);
};

export const getMyTripPostsApi = () =>
  apiCall('/trip-posts/me');

export const cancelTripPostApi = (id) =>
  apiCall(`/trip-posts/${id}/cancel`, { method: 'PATCH' });

// ─── Trip Chat APIs ────────────────────────────────────────────────────────────
export const getOrCreateConversationApi = (postId, myUserId, otherUserId) =>
  apiCall(`/trip-posts/chat/conversations?postId=${postId}&otherUserId=${otherUserId}`, { method: 'POST' });

export const getMyConversationsApi = () =>
  apiCall('/trip-posts/chat/conversations');

export const getChatMessagesApi = (conversationId, { before, limit = 50 } = {}) => {
  const params = new URLSearchParams({ limit: String(limit) });
  if (before) params.set('before', before);
  return apiCall(`/trip-posts/chat/conversations/${conversationId}/messages?${params}`);
};

export const sendChatMessageApi = (dto) =>
  apiCall('/trip-posts/chat/messages', { method: 'POST', body: JSON.stringify(dto) });

export const uploadChatMediaApi = async (conversationId, file) => {
  await refreshIfExpiringSoon();
  const token = localStorage.getItem(ACCESS_KEY);
  const formData = new FormData();
  formData.append('file', file);
  formData.append('conversationId', conversationId);
  const res = await fetch(`${import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'}/trip-posts/chat/upload`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: formData,
  });
  if (!res.ok) throw new Error('Upload thất bại');
  return res.text(); // returns the URL string
};

export const markChatAsReadApi = (conversationId) =>
  apiCall(`/trip-posts/chat/conversations/${conversationId}/read`, { method: 'PATCH' });

export const requestTripBookingApi = (dto) =>
  apiCall('/trip-bookings/request', { method: 'POST', body: JSON.stringify(dto) });

export const acceptTripBookingApi = (bookingId, conversationId) =>
  apiCall(`/trip-bookings/${bookingId}/accept?conversationId=${conversationId || ''}`, { method: 'POST' });

export const rejectTripBookingApi = (bookingId, conversationId) =>
  apiCall(`/trip-bookings/${bookingId}/reject?conversationId=${conversationId || ''}`, { method: 'POST' });

export const getMyTripBookingsApi = () =>
  apiCall('/trip-bookings/me');

// ─── TRIP REVIEWS (EV Share) ──────────────────────────────────
export const createTripReviewApi = (dto) =>
  apiCall('/trip-interactions/reviews', { method: 'POST', body: JSON.stringify(dto) });

export const getUserTripReviewsApi = (userId) =>
  apiCall(`/trip-interactions/users/${userId}/reviews`);

export const getUserTripRatingApi = (userId) =>
  apiCall(`/trip-interactions/users/${userId}/rating`);

// Dùng cho request không đi qua apiCall (upload, STOMP): làm mới nếu access token sắp hết hạn
export async function refreshIfExpiringSoon(marginSeconds = 60) {
  const token = localStorage.getItem(ACCESS_KEY);
  if (!token) return;
  try {
    const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    if (payload.exp * 1000 - Date.now() < marginSeconds * 1000) await refreshSession();
  } catch {
    await refreshSession();
  }
}

// ─── OWNER APPLICATIONS (D3: admin duyệt chủ xe) ─────────────
export const applyOwnerApi = (data) =>
  apiCall('/owner-applications', { method: 'POST', body: JSON.stringify(data) });
export const getMyOwnerApplicationsApi = () => apiCall('/owner-applications/me');
export const getAdminOwnerApplicationsApi = (status) =>
  apiCall(`/admin/owner-applications${status ? `?status=${status}` : ''}`);
export const approveOwnerApplicationApi = (id, note) =>
  apiCall(`/admin/owner-applications/${id}/approve`, { method: 'POST', body: JSON.stringify({ note: note || null }) });
export const rejectOwnerApplicationApi = (id, note) =>
  apiCall(`/admin/owner-applications/${id}/reject`, { method: 'POST', body: JSON.stringify({ note }) });
