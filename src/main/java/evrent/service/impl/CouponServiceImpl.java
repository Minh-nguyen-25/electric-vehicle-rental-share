package evrent.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import evrent.dto.CreateCouponRequest;
import evrent.entity.Coupon;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.CouponRepository;
import evrent.security.SecurityUtils;
import evrent.service.CouponService;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class CouponServiceImpl implements CouponService {

    private final CouponRepository couponRepository;
    private final SecurityUtils securityUtils;

    @Override
    @Transactional(readOnly = true)
    public List<Coupon> getAllCoupons() {
        return couponRepository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Coupon> getAvailableCoupons(Long orderAmount) {
        Long amount = orderAmount != null ? orderAmount : 0L;
        return couponRepository.findAll().stream()
                .filter(coupon -> Boolean.TRUE.equals(coupon.getIsActive()))
                .filter(coupon -> isCouponApplicable(coupon, amount))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Coupon getCouponByCode(String code) {
        return couponRepository.findByCodeAndIsActiveTrue(code)
                .orElseThrow(() -> new ResourceNotFoundException("Active coupon not found with code: " + code));
    }

    @Override
    public Coupon createCoupon(CreateCouponRequest request) {
        securityUtils.requireVerifiedOwnerOrAdmin();
        Coupon coupon = Coupon.builder()
                .code(request.getCode().toUpperCase().trim())
                .description(request.getDescription())
                .discountType(request.getDiscountType())
                .discountValue(request.getDiscountValue())
                .minAmount(request.getMinAmount() != null ? request.getMinAmount() : 0L)
                .maxDiscount(request.getMaxDiscount())
                .maxUses(request.getMaxUses() != null ? request.getMaxUses() : 1000)
                .usedCount(0)
                .validFrom(request.getValidFrom())
                .validUntil(request.getValidUntil())
                .isActive(true)
                .createdBy(securityUtils.isAdmin() && request.getCreatedBy() != null
                        ? request.getCreatedBy()
                        : securityUtils.currentProfileId())
                .build();

        return couponRepository.save(coupon);
    }

    @Override
    public Coupon validateCoupon(String code, Long orderAmount) {
        Coupon coupon = getCouponByCode(code);
        Long amount = orderAmount != null ? orderAmount : 0L;
        if (!isCouponApplicable(coupon, amount)) {
            validateCouponOrThrow(coupon, amount);
        }
        return coupon;
    }

    private boolean isCouponApplicable(Coupon coupon, Long orderAmount) {
        LocalDateTime now = LocalDateTime.now();
        return (coupon.getValidFrom() == null || !now.isBefore(coupon.getValidFrom()))
                && (coupon.getValidUntil() == null || !now.isAfter(coupon.getValidUntil()))
                && (coupon.getMinAmount() == null || orderAmount >= coupon.getMinAmount())
                && (coupon.getMaxUses() == null || coupon.getMaxUses() <= 0 || coupon.getUsedCount() < coupon.getMaxUses());
    }

    private void validateCouponOrThrow(Coupon coupon, Long orderAmount) {
        LocalDateTime now = LocalDateTime.now();
        if (coupon.getValidFrom() != null && now.isBefore(coupon.getValidFrom())) {
            throw new BadRequestException("Mã giảm giá chưa được kích hoạt.");
        }
        if (coupon.getValidUntil() != null && now.isAfter(coupon.getValidUntil())) {
            throw new BadRequestException("Mã giảm giá đã hết hạn.");
        }
        if (coupon.getMinAmount() != null && orderAmount < coupon.getMinAmount()) {
            throw new BadRequestException("Số tiền đơn hàng chưa đạt yêu cầu tối thiểu: " + coupon.getMinAmount());
        }
        if (coupon.getMaxUses() != null && coupon.getMaxUses() > 0 && coupon.getUsedCount() >= coupon.getMaxUses()) {
            throw new BadRequestException("Mã giảm giá đã hết lượt sử dụng.");
        }
    }
}
