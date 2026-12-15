package evrent.dto;

import evrent.enums.DiscountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
public class CreateCouponRequest {
    @NotBlank(message = "Coupon code is required")
    private String code;

    private String description;

    @NotNull(message = "Discount type is required")
    private DiscountType discountType;

    @NotNull(message = "Discount value is required")
    private Double discountValue;

    private Long minAmount;
    private Long maxDiscount;
    private Integer maxUses;
    private LocalDateTime validFrom;
    private LocalDateTime validUntil;
    private UUID createdBy;
}
