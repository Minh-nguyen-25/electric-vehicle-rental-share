package evrent.util;

import java.util.UUID;

public class VietQRUtils {

    /**
     * Generates a VietQR EMV Co. compatible QR payload string
     */
    public static String generateVietQRPayload(UUID rentalId, Long amount) {
        long roundedAmount = amount != null ? amount : 0L;
        String idStr = rentalId != null ? rentalId.toString().substring(0, 8) : "00000000";
        return String.format(
            "00020101021238580010A000000727012700069704220113888899990208QRIBFTTA530370454%d5802VN62210817RENTAL-%s6304",
            roundedAmount,
            idStr
        );
    }
}
