package evrent.service.impl;

import evrent.domain.CouponRules;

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
        long amount = orderAmount != null ? orderAmount : 0L;
        LocalDateTime now = LocalDateTime.now();
        return couponRepository.findAll().stream()
                .filter(coupon -> Boolean.TRUE.equals(coupon.getIsActive()))
                .filter(coupon -> CouponRules.isUsable(coupon, amount, now))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Coupon getCouponByCode(String code) {
        String normalized = CouponRules.normalizeCode(code);
        if (normalized == null) {
            throw new BadRequestException("Mã giảm giá không được để trống.");
        }
        return couponRepository.findByCodeAndIsActiveTrue(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy mã giảm giá đang hoạt động: " + normalized));
    }

    @Override
    public Coupon createCoupon(CreateCouponRequest request) {
        securityUtils.requireVerifiedOwnerOrAdmin();
        Coupon coupon = Coupon.builder()
                .code(CouponRules.normalizeCode(request.getCode()))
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
    @Transactional(readOnly = true)
    public Coupon validateCoupon(String code, Long orderAmount) {
        Coupon coupon = getCouponByCode(code);
        CouponRules.requireUsable(coupon, orderAmount != null ? orderAmount : 0L, LocalDateTime.now());
        return coupon;
    }
}
