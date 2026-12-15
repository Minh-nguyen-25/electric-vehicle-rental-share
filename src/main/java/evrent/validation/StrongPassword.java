package evrent.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Password policy (P4-4): 8 to 72 characters (bcrypt only reads 72 bytes), not a well-known password,
 * not a single repeated character. No composition rules: length beats symbols.
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = StrongPasswordValidator.class)
public @interface StrongPassword {
    String message() default "Mật khẩu phải từ 8 đến 72 ký tự và không được là mật khẩu phổ biến.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
