package evrent.dto;

import lombok.Data;
import evrent.enums.Role;

import java.time.LocalDate;

@Data
public class UpdateProfileRequest {
    private String fullName;
    private String phone;
    private String email;
    private Role role;
    private String avatarUrl;
    private String cccdNumber;
    private LocalDate cccdIssuedDate;
    private String cccdIssuedPlace;
    private String licenseNumber;
    private String licenseClass;
    private LocalDate licenseIssuedDate;
    private String taxCode;
    private String companyName;
    private Boolean isVerified;
    private String cccdFrontPath;
    private String cccdBackPath;
    private String licenseFrontPath;
    private String licenseBackPath;
    private String bankName;
    private String bankAccountNumber;
    private String bankAccountOwner;
}
