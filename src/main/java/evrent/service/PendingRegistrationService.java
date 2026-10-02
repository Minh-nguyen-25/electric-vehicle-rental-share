package evrent.service;

import evrent.dto.PendingRegistration;

import java.util.Optional;

public interface PendingRegistrationService {

    /**
     * Lưu thông tin đăng ký + OTP vào Redis.
     * Key: register:pending:{email}, TTL: 300s.
     * Chặn nếu email đang trong giai đoạn chờ xác thực.
     */
    void savePending(PendingRegistration pending);

    /**
     * Đọc thông tin đăng ký tạm thời từ Redis theo email.
     */
    Optional<PendingRegistration> findPending(String email);

    /**
     * Kiểm tra email có đang trong trạng thái chờ xác thực không.
     */
    boolean isPending(String email);

    /**
     * Xóa toàn bộ key Redis liên quan đến quá trình đăng ký của email này
     * (pending, cooldown, attempts).
     */
    void clearAll(String email);

    /**
     * Trả về số giây còn lại của phiên pending (để hiển thị cho user).
     */
    long getRemainingTtl(String email);
}
