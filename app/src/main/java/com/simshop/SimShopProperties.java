package com.simshop;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("simshop")
public record SimShopProperties(
        @NotBlank @Size(min = 32, message = "must be at least 32 characters") String jwtSecret,
        @NotNull Duration tokenTtl,
        @NotBlank String adminEmail,
        @NotBlank @Size(min = 10) String adminPassword,
        @NotNull Duration paymentWindow) {
}
