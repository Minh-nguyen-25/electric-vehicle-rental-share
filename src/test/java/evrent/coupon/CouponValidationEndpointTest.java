package evrent.coupon;

import evrent.entity.Coupon;
import evrent.enums.DiscountType;
import evrent.repository.CouponRepository;
import evrent.support.AbstractIntegrationTest;
import evrent.support.TestAuthHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CouponValidationEndpointTest extends AbstractIntegrationTest {

    @Autowired CouponRepository couponRepository;
    @Autowired TestAuthHelper auth;

    @Test
    void validationAcceptsAnyLetterCaseAndExplainsWhyACouponCannotBeUsed() throws Exception {
        String code = "P7" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        couponRepository.save(Coupon.builder().code(code).discountType(DiscountType.PERCENT).discountValue(10.0)
                .minAmount(500_000L).maxUses(10).usedCount(0).isActive(true).build());
        String expired = code + "X";
        couponRepository.save(Coupon.builder().code(expired).discountType(DiscountType.PERCENT).discountValue(10.0)
                .maxUses(10).usedCount(0).isActive(true).validUntil(LocalDateTime.now().minusDays(1)).build());
        String token = auth.bearerToken(auth.createVerifiedRenter());

        mockMvc.perform(get("/coupons/validate/{code}", code.toLowerCase()).param("amount", "600000")
                        .header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.code").value(code));
        mockMvc.perform(get("/coupons/validate/{code}", code).param("amount", "100000").header("Authorization", token))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/coupons/validate/{code}", expired).param("amount", "600000").header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Mã giảm giá đã hết hạn."));
        mockMvc.perform(get("/coupons/validate/{code}", "NOPE" + code).header("Authorization", token))
                .andExpect(status().isNotFound());
    }
}
