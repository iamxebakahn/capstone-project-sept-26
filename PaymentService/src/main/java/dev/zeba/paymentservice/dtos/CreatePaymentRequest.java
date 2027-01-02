/*
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// What the caller sends. The amount is in paise: 49900 = ₹499.
public record CreatePaymentRequest(
        @NotBlank @Size(max = 64) String orderRef,
        @Min(100) long amount,
        @Size(max = 255) String description) {
}
*/

package dev.zeba.paymentservice.dtos;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// What the caller sends. The amount is in the smallest unit of the currency: paise for INR, cents for USD.
// Without a gateway the payment goes to RAZORPAY, and without a currency it is INR, so old callers keep working.
public record CreatePaymentRequest(
        @NotBlank @Size(max = 64) String orderRef,
        @Min(100) long amount,
        @Size(max = 255) String description,
        @Size(max = 20) String gateway,
        @Pattern(regexp = "[A-Za-z]{3}") String currency) {

    public String gatewayName() {
        return gateway == null || gateway.isBlank() ? "RAZORPAY" : gateway.trim().toUpperCase();
    }

    public String currencyCode() {
        return currency == null ? "INR" : currency.toUpperCase();
    }
}