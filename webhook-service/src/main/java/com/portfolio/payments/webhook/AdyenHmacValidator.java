package com.portfolio.payments.webhook;

import com.portfolio.payments.webhook.AdyenNotification.NotificationRequestItem;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Adyen's HMAC check for standard webhooks. Each item is signed separately: HMAC-SHA256 over
 *   pspReference:originalReference:merchantAccountCode:merchantReference:value:currency:eventCode:success
 * (missing values are empty strings), with the hex HMAC key from the Customer Area, Base64-encoded,
 * and sent in additionalData.hmacSignature.
 */
@Component
public class AdyenHmacValidator {

    private final byte[] key;

    public AdyenHmacValidator(@Value("${adyen.hmac-key}") String hexKey) {
        this.key = HexFormat.of().parseHex(hexKey.trim());
    }

    static String signingString(NotificationRequestItem i) {
        String value = i.amount() == null ? "" : String.valueOf(i.amount().value());
        String currency = i.amount() == null ? "" : i.amount().currency();
        return Stream.of(i.pspReference(), i.originalReference(), i.merchantAccountCode(), i.merchantReference(),
                        value, currency, i.eventCode(), i.success())
                .map(s -> Objects.toString(s, ""))
                .collect(Collectors.joining(":"));
    }

    public String sign(NotificationRequestItem item) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] raw = mac.doFinal(signingString(item).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(raw);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Constant-time compare, so the check doesn't leak how many characters matched. */
    public boolean isValid(NotificationRequestItem item) {
        String given = item.hmacSignature();
        if (given == null || given.isBlank()) return false;
        return MessageDigest.isEqual(sign(item).getBytes(StandardCharsets.US_ASCII),
                given.trim().getBytes(StandardCharsets.US_ASCII));
    }
}
