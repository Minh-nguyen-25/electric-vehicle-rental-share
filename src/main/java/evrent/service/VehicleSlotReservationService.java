package evrent.service;

import java.time.LocalDateTime;
import java.util.UUID;

public interface VehicleSlotReservationService {

    /**
     * Thực hiện kiểm tra va chạm và giữ slot nguyên tử trên Redis bằng Lua Script.
     * @return true nếu chiếm slot thành công, false nếu bị trùng lịch
     */
    boolean tryReserveSlot(UUID vehicleId, UUID rentalId, LocalDateTime startTime, LocalDateTime endTime, long gapMinutes);

    /**
     * Xác nhận đơn thành công, chuyển định danh slot từ reservationId tạm thời sang rentalId chính thức trong DB.
     */
    void confirmSlot(UUID vehicleId, UUID reservationId, UUID confirmedRentalId, LocalDateTime startTime, LocalDateTime endTime, long gapMinutes);

    /**
     * Giải phóng slot khi đơn đặt xe bị huỷ, từ chối hoặc đã hoàn thành.
     */
    void releaseSlot(UUID vehicleId, UUID rentalId);

    /**
     * Nạp các slot đang active từ DB lên Redis (dùng khi cache miss hoặc khởi động).
     */
    void syncSlotsFromDb(UUID vehicleId);
}
