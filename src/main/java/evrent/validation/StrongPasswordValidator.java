package evrent.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

public class StrongPasswordValidator implements ConstraintValidator<StrongPassword, String> {

    /** Most common leaked passwords of length >= 8 (lower-cased), plus local favourites. */
    private static final Set<String> COMMON = Set.of(
            "12345678", "123456789", "1234567890", "12345678910", "123123123", "11111111", "00000000",
            "88888888", "66666666", "87654321", "password", "password1", "password123", "passw0rd",
            "iloveyou", "qwertyui", "qwerty123", "qwertyuiop", "1q2w3e4r", "1qaz2wsx", "abc12345",
            "abcd1234", "abcdefgh", "aa123456", "asdfghjk", "zxcvbnm1", "princess", "sunshine",
            "football", "baseball", "welcome1", "admin123", "administrator", "letmein1", "trustno1",
            "superman", "starwars", "dragon12", "monkey12", "master12", "computer", "internet",
            "matkhau1", "matkhau123", "anhyeuem", "emyeuanh", "evrent123", "evrent2026", "changeme");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true; // @NotBlank reports missing values
        }
        if (value.length() < 8 || value.getBytes(StandardCharsets.UTF_8).length > 72) {
            return false;
        }
        if (value.chars().distinct().count() == 1) {
            return false;
        }
        return !COMMON.contains(value.toLowerCase(Locale.ROOT));
    }
}
