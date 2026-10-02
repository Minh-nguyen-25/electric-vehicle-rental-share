package evrent.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Đã tắt tính năng tự động hết hạn chuyến đi.
 * Các chuyến đi sẽ hiển thị mãi trừ khi chủ xe tự hủy.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TripTimeoutService {

    private final TripPostService tripPostService;

    // @Scheduled(fixedRate = 300000) -- Đã vô hiệu hóa, không tự chuyển EXPIRED
    public void expireOldTripPosts() {
        // Bỏ qua
    }
}
