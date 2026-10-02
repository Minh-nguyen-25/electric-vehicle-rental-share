package evrent.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import evrent.dto.ApiResponse;
import evrent.dto.CreateCouponRequest;
import evrent.entity.Coupon;
import evrent.service.CouponService;

import java.util.List;

@RestController
@RequestMapping("/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<Coupon>>> getAllCoupons() {
        List<Coupon> coupons = couponService.getAllCoupons();
        return ResponseEntity.ok(ApiResponse.success(coupons));
    }

    @GetMapping("/available")
    public ResponseEntity<ApiResponse<List<Coupon>>> getAvailableCoupons(
            @RequestParam(defaultValue = "0") Long amount) {
        List<Coupon> coupons = couponService.getAvailableCoupons(amount);
        return ResponseEntity.ok(ApiResponse.success(coupons));
    }

    @GetMapping("/validate/{code}")
    public ResponseEntity<ApiResponse<Coupon>> validateCoupon(
            @PathVariable String code,
            @RequestParam(defaultValue = "0") Long amount) {
        Coupon coupon = couponService.validateCoupon(code, amount);
        return ResponseEntity.ok(ApiResponse.success(coupon, "Coupon is valid"));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Coupon>> createCoupon(@Valid @RequestBody CreateCouponRequest request) {
        Coupon created = couponService.createCoupon(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Coupon created successfully"));
    }
}
