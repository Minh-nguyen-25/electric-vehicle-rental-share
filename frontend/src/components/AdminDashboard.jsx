import React, { useState, useEffect } from 'react';
import { Users, Building2, DollarSign, FileText, AlertTriangle, Ban, Unlock, Star, TrendingUp, TrendingDown, ChevronLeft, ChevronRight, RefreshCw, Eye, Shield } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import {
  getAdminDashboardStatsApi,
  getAdminLowRatedOwnersApi,
  getAdminFrequentlyReportedUsersApi,
  getAdminReportsApi,
  getAdminCommissionsApi,
  banUserApi,
  unbanUserApi,
  updateReportApi,
  generateCommissionsApi,
  markCommissionPaidApi,
  getOwnerRevenuesApi,
  getAdminOwnerApplicationsApi,
  approveOwnerApplicationApi,
  rejectOwnerApplicationApi
} from '../services/api';

const TABS = [
  { key: 'overview', label: 'Tổng quan', icon: TrendingUp },
  { key: 'revenue', label: 'Doanh thu', icon: DollarSign },
  { key: 'low-rated', label: 'Đánh giá thấp', icon: Star },
  { key: 'reports', label: 'Báo cáo', icon: AlertTriangle },
  { key: 'owner-applications', label: 'Duyệt chủ xe', icon: Users },
];

export default function AdminDashboard() {
  const { user } = useAuth();
  const [activeTab, setActiveTab] = useState('overview');
  const [month, setMonth] = useState(new Date().getMonth() + 1);
  const [year, setYear] = useState(new Date().getFullYear());
  const [stats, setStats] = useState(null);
  const [lowRatedOwners, setLowRatedOwners] = useState([]);
  const [reportedUsers, setReportedUsers] = useState([]);
  const [reports, setReports] = useState([]);
  const [ownerRevenues, setOwnerRevenues] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [banModal, setBanModal] = useState({ show: false, userId: null, userName: '' });
  const [banReason, setBanReason] = useState('');
  const [ownerApplications, setOwnerApplications] = useState([]);

  useEffect(() => {
    if (activeTab === 'overview') loadStats();
    else if (activeTab === 'low-rated') loadLowRated();
    else if (activeTab === 'reports') loadReports();
    else if (activeTab === 'owner-applications') loadOwnerApplications();
    else if (activeTab === 'revenue') {
      loadRevenues();
      loadStats(); // also load stats for total revenue
    }
  }, [activeTab, month, year]);

  const loadOwnerApplications = async () => {
    setLoading(true);
    try {
      const res = await getAdminOwnerApplicationsApi('PENDING');
      setOwnerApplications(res?.data || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const decideOwnerApplication = async (app, approve) => {
    try {
      if (approve) {
        if (!window.confirm(`Duyệt "${app.companyName}" thành chủ xe?`)) return;
        await approveOwnerApplicationApi(app.id);
      } else {
        const note = window.prompt('Lý do từ chối:');
        if (!note) return;
        await rejectOwnerApplicationApi(app.id, note);
      }
      loadOwnerApplications();
    } catch (err) {
      setError(err.message);
    }
  };

  const loadStats = async () => {
    setLoading(true);
    try {
      const res = await getAdminDashboardStatsApi(month, year);
      setStats(res.data);
    } catch (e) { setError(e.message); }
    setLoading(false);
  };

  const loadLowRated = async () => {
    setLoading(true);
    try {
      const res = await getAdminLowRatedOwnersApi(4.0, 3);
      setLowRatedOwners(res.data || []);
    } catch (e) { setError(e.message); }
    setLoading(false);
  };

  const loadReports = async () => {
    setLoading(true);
    try {
      const [reportsRes, reportedRes] = await Promise.all([
        getAdminReportsApi(),
        getAdminFrequentlyReportedUsersApi(3),
      ]);
      setReports(reportsRes.data || []);
      setReportedUsers(reportedRes.data || []);
    } catch (e) { setError(e.message); }
    setLoading(false);
  };

  const loadRevenues = async () => {
    setLoading(true);
    try {
      const res = await getOwnerRevenuesApi(month, year);
      setOwnerRevenues(res.data || []);
    } catch (e) { setError(e.message); }
    setLoading(false);
  };

  const handleBan = async () => {
    try {
      await banUserApi(banModal.userId, banReason);
      setBanModal({ show: false, userId: null, userName: '' });
      setBanReason('');
      if (activeTab === 'low-rated') loadLowRated();
      else loadReports();
    } catch (e) { setError(e.message); }
  };

  const handleUnban = async (userId) => {
    try {
      await unbanUserApi(userId);
      if (activeTab === 'low-rated') loadLowRated();
      else loadReports();
    } catch (e) { setError(e.message); }
  };

  const handleGenerateCommissions = async () => {
    try {
      await generateCommissionsApi(month, year);
      loadCommissions();
    } catch (e) { setError(e.message); }
  };

  const handleMarkPaid = async (id) => {
    try {
      await markCommissionPaidApi(id);
      loadCommissions();
    } catch (e) { setError(e.message); }
  };

  const formatMoney = (amount) => {
    if (!amount) return '0đ';
    return new Intl.NumberFormat('vi-VN').format(amount) + 'đ';
  };

  const prevMonth = () => {
    if (month === 1) { setMonth(12); setYear(y => y - 1); }
    else setMonth(m => m - 1);
  };

  const nextMonth = () => {
    if (month === 12) { setMonth(1); setYear(y => y + 1); }
    else setMonth(m => m + 1);
  };

  const GrowthBadge = ({ value }) => {
    if (value === 0 || value === undefined) return <span className="text-gray-400 text-xs">--</span>;
    const isPositive = value > 0;
    return (
      <span className={`inline-flex items-center gap-0.5 text-xs font-medium px-1.5 py-0.5 rounded-full ${isPositive ? 'bg-emerald-50 text-emerald-600' : 'bg-red-50 text-red-600'}`}>
        {isPositive ? <TrendingUp size={12} /> : <TrendingDown size={12} />}
        {isPositive ? '+' : ''}{value}%
      </span>
    );
  };

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 pt-40 pb-8 mt-4">
      {/* Header */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 mb-8">
        <div>
          <h1 className="text-2xl font-bold text-gray-900 flex items-center gap-2">
            <Shield className="text-blue-600" size={28} />
            Admin Dashboard
          </h1>
          <p className="text-sm text-gray-500 mt-1">Quản lý hệ thống EV Rent Vietnam</p>
        </div>
        <div className="flex items-center gap-2 bg-white border border-slate-200 rounded-xl px-2 py-1 shadow-sm focus-within:ring-2 focus-within:ring-blue-500/20 transition-all">
          <button onClick={prevMonth} className="p-2 text-slate-500 hover:text-slate-800 hover:bg-slate-100 rounded-lg transition-colors"><ChevronLeft size={18} /></button>
          
          <div className="relative">
            <input 
              type="month"
              value={`${year}-${String(month).padStart(2, '0')}`}
              onChange={(e) => { 
                if (e.target.value) {
                  const [y, m] = e.target.value.split('-'); 
                  setYear(parseInt(y)); 
                  setMonth(parseInt(m)); 
                }
              }}
              className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
              title="Chọn tháng"
            />
            <span className="text-sm font-bold text-slate-700 min-w-[110px] text-center inline-block cursor-pointer px-2">
              Tháng {String(month).padStart(2, '0')}/{year}
            </span>
          </div>

          <button onClick={nextMonth} className="p-2 text-slate-500 hover:text-slate-800 hover:bg-slate-100 rounded-lg transition-colors"><ChevronRight size={18} /></button>
        </div>
      </div>

      {/* Tabs */}
      <div className="flex flex-wrap md:flex-nowrap gap-1 bg-gray-100/80 p-1 mb-8 rounded-xl border border-slate-100">
        {TABS.map(tab => (
          <button
            key={tab.key}
            onClick={() => setActiveTab(tab.key)}
            className={`flex items-center gap-1.5 px-4 py-2 rounded-md text-sm font-medium transition-all ${
              activeTab === tab.key
                ? 'bg-white text-blue-600 shadow-sm'
                : 'text-gray-500 hover:text-gray-700'
            }`}
          >
            <tab.icon size={16} />
            {tab.label}
          </button>
        ))}
      </div>

      {error && (
        <div className="bg-red-50 border border-red-200 text-red-700 px-4 py-3 rounded-lg mb-4 text-sm">
          {error}
          <button onClick={() => setError('')} className="float-right font-bold">×</button>
        </div>
      )}

      {loading && (
        <div className="flex justify-center py-12">
          <RefreshCw className="animate-spin text-blue-500" size={32} />
        </div>
      )}

      {/* Overview Tab */}
      {activeTab === 'overview' && stats && !loading && (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {[
            { label: 'Tổng người dùng', value: stats.totalUsers, growth: stats.usersGrowthPercent, icon: Users, color: 'blue' },
            { label: 'Hộ kinh doanh', value: stats.totalOwners, growth: stats.ownersGrowthPercent, icon: Building2, color: 'emerald' },
            { label: 'Tổng doanh thu', value: formatMoney(stats.totalRevenue), growth: stats.revenueGrowthPercent, icon: DollarSign, color: 'amber' },
            { label: 'Tổng đơn thuê', value: stats.totalRentals, growth: stats.rentalsGrowthPercent, icon: FileText, color: 'purple' },
          ].map((card, i) => (
            <div key={i} className="bg-white rounded-xl border p-5 shadow-sm hover:shadow-md transition-shadow">
              <div className="flex items-center justify-between mb-3">
                <div className={`p-2 rounded-lg bg-${card.color}-50`}>
                  <card.icon className={`text-${card.color}-600`} size={20} />
                </div>
                <GrowthBadge value={card.growth} />
              </div>
              <p className="text-2xl font-bold text-gray-900">{card.value}</p>
              <p className="text-sm text-gray-500 mt-1">{card.label}</p>
            </div>
          ))}
        </div>
      )}

      {/* Low-Rated Owners Tab */}
      {activeTab === 'low-rated' && !loading && (
        <div className="bg-white rounded-xl border shadow-sm overflow-hidden">
          <div className="px-5 py-4 border-b bg-gray-50">
            <h2 className="font-semibold text-gray-900">Hộ kinh doanh đánh giá thấp (dưới 4 sao)</h2>
            <p className="text-xs text-gray-500 mt-0.5">Tối thiểu 3 đánh giá</p>
          </div>
          {lowRatedOwners.length === 0 ? (
            <div className="px-5 py-12 text-center text-gray-400">Không có hộ kinh doanh nào đánh giá dưới 4 sao</div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-gray-50 text-gray-500 text-xs uppercase">
                  <tr>
                    <th className="px-5 py-3 text-left">Hộ kinh doanh</th>
                    <th className="px-5 py-3 text-left">Email</th>
                    <th className="px-5 py-3 text-center">Đánh giá TB</th>
                    <th className="px-5 py-3 text-center">Số reviews</th>
                    <th className="px-5 py-3 text-center">Trạng thái</th>
                    <th className="px-5 py-3 text-center">Hành động</th>
                  </tr>
                </thead>
                <tbody className="divide-y">
                  {lowRatedOwners.map(owner => (
                    <tr key={owner.ownerId} className="hover:bg-gray-50">
                      <td className="px-5 py-3 font-medium">{owner.fullName}</td>
                      <td className="px-5 py-3 text-gray-500">{owner.email}</td>
                      <td className="px-5 py-3 text-center">
                        <span className="inline-flex items-center gap-1 text-amber-600 font-medium">
                          <Star size={14} fill="currentColor" />{owner.averageRating}
                        </span>
                      </td>
                      <td className="px-5 py-3 text-center text-gray-500">{owner.reviewCount}</td>
                      <td className="px-5 py-3 text-center">
                        {owner.banned
                          ? <span className="px-2 py-0.5 rounded-full text-xs bg-red-100 text-red-700">Đã cấm</span>
                          : <span className="px-2 py-0.5 rounded-full text-xs bg-green-100 text-green-700">Hoạt động</span>}
                      </td>
                      <td className="px-5 py-3 text-center">
                        {owner.banned ? (
                          <button onClick={() => handleUnban(owner.ownerId)} className="text-blue-600 hover:text-blue-800 text-xs font-medium inline-flex items-center gap-1">
                            <Unlock size={14} /> Bỏ cấm
                          </button>
                        ) : (
                          <button onClick={() => setBanModal({ show: true, userId: owner.ownerId, userName: owner.fullName })} className="text-red-600 hover:text-red-800 text-xs font-medium inline-flex items-center gap-1">
                            <Ban size={14} /> Cấm
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {/* Reports Tab */}
      {activeTab === 'reports' && !loading && (
        <div className="space-y-6">
          {/* Frequently Reported Users */}
          <div className="bg-white rounded-xl border shadow-sm overflow-hidden">
            <div className="px-5 py-4 border-b bg-gray-50">
              <h2 className="font-semibold text-gray-900">Người dùng bị báo cáo nhiều (≥3 lần)</h2>
            </div>
            {reportedUsers.length === 0 ? (
              <div className="px-5 py-12 text-center text-gray-400">Không có người dùng nào bị báo cáo nhiều</div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-gray-50 text-gray-500 text-xs uppercase">
                    <tr>
                      <th className="px-5 py-3 text-left">Người dùng</th>
                      <th className="px-5 py-3 text-left">Role</th>
                      <th className="px-5 py-3 text-center">Số lần báo cáo</th>
                      <th className="px-5 py-3 text-left">Lý do</th>
                      <th className="px-5 py-3 text-center">Trạng thái</th>
                      <th className="px-5 py-3 text-center">Hành động</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y">
                    {reportedUsers.map(u => (
                      <tr key={u.userId} className="hover:bg-gray-50">
                        <td className="px-5 py-3">
                          <div className="font-medium">{u.fullName}</div>
                          <div className="text-xs text-gray-400">{u.email}</div>
                        </td>
                        <td className="px-5 py-3">
                          <span className={`px-2 py-0.5 rounded-full text-xs ${u.role === 'OWNER' ? 'bg-blue-100 text-blue-700' : 'bg-gray-100 text-gray-700'}`}>
                            {u.role}
                          </span>
                        </td>
                        <td className="px-5 py-3 text-center">
                          <span className="px-2 py-0.5 rounded-full text-xs bg-red-100 text-red-700 font-medium">{u.reportCount}</span>
                        </td>
                        <td className="px-5 py-3 text-gray-500 text-xs max-w-xs truncate">
                          {(u.reasons || []).join(', ')}
                        </td>
                        <td className="px-5 py-3 text-center">
                          {u.banned
                            ? <span className="px-2 py-0.5 rounded-full text-xs bg-red-100 text-red-700">Đã cấm</span>
                            : <span className="px-2 py-0.5 rounded-full text-xs bg-green-100 text-green-700">Hoạt động</span>}
                        </td>
                        <td className="px-5 py-3 text-center">
                          {u.banned ? (
                            <button onClick={() => handleUnban(u.userId)} className="text-blue-600 hover:text-blue-800 text-xs font-medium inline-flex items-center gap-1">
                              <Unlock size={14} /> Bỏ cấm
                            </button>
                          ) : (
                            <button onClick={() => setBanModal({ show: true, userId: u.userId, userName: u.fullName })} className="text-red-600 hover:text-red-800 text-xs font-medium inline-flex items-center gap-1">
                              <Ban size={14} /> Cấm vĩnh viễn
                            </button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          {/* All Reports */}
          <div className="bg-white rounded-xl border shadow-sm overflow-hidden">
            <div className="px-5 py-4 border-b bg-gray-50">
              <h2 className="font-semibold text-gray-900">Tất cả báo cáo ({reports.length})</h2>
            </div>
            {reports.length === 0 ? (
              <div className="px-5 py-12 text-center text-gray-400">Chưa có báo cáo nào</div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-gray-50 text-gray-500 text-xs uppercase">
                    <tr>
                      <th className="px-5 py-3 text-left">Người báo cáo</th>
                      <th className="px-5 py-3 text-left">Người bị BC</th>
                      <th className="px-5 py-3 text-left">Lý do</th>
                      <th className="px-5 py-3 text-center">Trạng thái</th>
                      <th className="px-5 py-3 text-left">Ngày tạo</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y">
                    {reports.map(r => (
                      <tr key={r.id} className="hover:bg-gray-50">
                        <td className="px-5 py-3">{r.reporter?.fullName || r.reporterId}</td>
                        <td className="px-5 py-3">{r.reportedUser?.fullName || r.reportedUserId}</td>
                        <td className="px-5 py-3 text-gray-500 max-w-xs truncate">{r.reason}</td>
                        <td className="px-5 py-3 text-center">
                          <span className={`px-2 py-0.5 rounded-full text-xs ${
                            r.status === 'PENDING' ? 'bg-yellow-100 text-yellow-700' :
                            r.status === 'REVIEWED' ? 'bg-blue-100 text-blue-700' :
                            r.status === 'RESOLVED' ? 'bg-green-100 text-green-700' :
                            'bg-gray-100 text-gray-700'
                          }`}>{r.status}</span>
                        </td>
                        <td className="px-5 py-3 text-gray-400 text-xs">
                          {r.createdAt ? new Date(r.createdAt).toLocaleDateString('vi-VN') : ''}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Revenue Tab */}
      {activeTab === 'owner-applications' && !loading && (
        <div className="bg-white rounded-xl border border-gray-200 overflow-hidden">
          <div className="px-5 py-4 border-b border-gray-100">
            <h2 className="font-semibold text-gray-900">Hồ sơ chờ duyệt ({ownerApplications.length})</h2>
          </div>
          {ownerApplications.length === 0 ? (
            <p className="px-5 py-8 text-center text-sm text-gray-500">Không có hồ sơ nào đang chờ.</p>
          ) : (
            <table className="w-full text-sm">
              <thead className="bg-gray-50 text-gray-500">
                <tr>
                  <th className="px-5 py-3 text-left">Người nộp</th>
                  <th className="px-5 py-3 text-left">Hộ kinh doanh</th>
                  <th className="px-5 py-3 text-left">MST</th>
                  <th className="px-5 py-3 text-left">Tài khoản</th>
                  <th className="px-5 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {ownerApplications.map(app => (
                  <tr key={app.id}>
                    <td className="px-5 py-3">{app.applicantName}<div className="text-xs text-gray-400">{app.applicantEmail}</div></td>
                    <td className="px-5 py-3">{app.companyName}{app.note && <div className="text-xs text-gray-400">{app.note}</div>}</td>
                    <td className="px-5 py-3">{app.taxCode}</td>
                    <td className="px-5 py-3">{app.bankName} · {app.bankAccountNumber}<div className="text-xs text-gray-400">{app.bankAccountOwner}</div></td>
                    <td className="px-5 py-3 text-right whitespace-nowrap">
                      <button onClick={() => decideOwnerApplication(app, true)} className="px-3 py-1.5 rounded-lg bg-emerald-50 text-emerald-700 font-medium mr-2">Duyệt</button>
                      <button onClick={() => decideOwnerApplication(app, false)} className="px-3 py-1.5 rounded-lg bg-red-50 text-red-600 font-medium">Từ chối</button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      {activeTab === 'revenue' && !loading && (
        <div className="space-y-6">
          <div className="bg-gradient-to-r from-blue-600 to-blue-800 rounded-xl p-6 text-white shadow-lg flex items-center justify-between">
            <div>
              <h2 className="text-lg font-medium text-blue-100">Tổng doanh thu hệ thống (Đã thu)</h2>
              <div className="text-3xl font-bold mt-1">
                {formatMoney(ownerRevenues.filter(r => r.status === 'PAID').reduce((acc, curr) => acc + (curr.commission || 0), 0))}
              </div>
              <p className="text-sm text-blue-200 mt-2">Phí duy trì đã thu được tháng {String(month).padStart(2, '0')}/{year}</p>
            </div>
            <div className="p-4 bg-white/10 rounded-full">
              <DollarSign size={48} className="text-white/80" />
            </div>
          </div>

          <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
            <div className="px-5 py-4 border-b bg-gray-50">
              <h3 className="font-semibold text-gray-900">Doanh thu chi tiết theo Hộ kinh doanh</h3>
              <p className="text-xs text-gray-500 mt-0.5">Bảng kê chi tiết mức doanh thu và phí duy trì 15% hệ thống thu.</p>
            </div>
            
            {ownerRevenues.length === 0 ? (
              <div className="px-5 py-12 text-center text-gray-400">Không có dữ liệu doanh thu cho tháng này</div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-gray-50 text-gray-500 text-xs uppercase border-b border-slate-200">
                    <tr>
                      <th className="px-5 py-4 text-left font-semibold">Hộ kinh doanh</th>
                      <th className="px-5 py-4 text-right font-semibold">Doanh thu HKD</th>
                      <th className="px-5 py-4 text-right font-semibold">Phí duy trì (15%)</th>
                      <th className="px-5 py-4 text-center font-semibold">Trạng thái</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {ownerRevenues.map(r => (
                      <tr key={r.ownerId} className="hover:bg-blue-50/50 transition-colors">
                        <td className="px-5 py-4">
                          <div className="font-bold text-slate-800">{r.companyName || r.ownerName}</div>
                          <div className="text-xs text-slate-500">{r.ownerEmail}</div>
                        </td>
                        <td className="px-5 py-4 text-right font-black text-slate-600 text-base">{formatMoney(r.revenue)}</td>
                        <td className="px-5 py-4 text-right font-bold text-blue-600">{formatMoney(r.commission)}</td>
                        <td className="px-5 py-4 text-center">
                          <span className={`px-2.5 py-1 rounded-full text-xs font-semibold ${
                            r.status === 'PAID' ? 'bg-green-100 text-green-700' :
                            r.status === 'PENDING' ? 'bg-yellow-100 text-yellow-700' :
                            r.status === 'OVERDUE' ? 'bg-red-100 text-red-700' :
                            'bg-gray-100 text-gray-600'
                          }`}>
                            {r.status === 'PAID' ? 'Đã thu' : 
                             r.status === 'PENDING' ? 'Chờ thanh toán' : 
                             r.status === 'OVERDUE' ? 'Quá hạn' : 'Chưa chốt'}
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Ban Modal */}
      {banModal.show && (
        <div className="fixed inset-0 bg-black/40 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-xl shadow-2xl w-full max-w-md p-6">
            <h3 className="text-lg font-semibold text-gray-900 mb-1">Cấm người dùng</h3>
            <p className="text-sm text-gray-500 mb-4">Bạn đang cấm <strong>{banModal.userName}</strong> khỏi hệ thống.</p>
            <textarea
              value={banReason}
              onChange={(e) => setBanReason(e.target.value)}
              placeholder="Nhập lý do cấm..."
              className="w-full border rounded-lg p-3 text-sm mb-4 h-24 resize-none focus:ring-2 focus:ring-red-300 focus:border-red-400 outline-none"
            />
            <div className="flex gap-2 justify-end">
              <button onClick={() => { setBanModal({ show: false, userId: null, userName: '' }); setBanReason(''); }}
                className="px-4 py-2 text-sm text-gray-600 hover:bg-gray-100 rounded-lg">Hủy</button>
              <button onClick={handleBan} disabled={!banReason.trim()}
                className="px-4 py-2 text-sm bg-red-600 text-white rounded-lg hover:bg-red-700 disabled:opacity-50">Xác nhận cấm</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
