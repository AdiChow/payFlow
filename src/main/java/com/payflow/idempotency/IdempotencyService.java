package com.payflow.idempotency;

import com.payflow.payment.Payment;
import com.payflow.payment.PaymentRequest;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class IdempotencyService {

    private final IdempotencyRepository idempotencyRepository;

    public IdempotencyService(IdempotencyRepository idempotencyRepository) {
        this.idempotencyRepository = idempotencyRepository;
    }

    public Optional<IdempotencyRecord> findByKey(String idempotencyKey) {
        return idempotencyRepository.findByIdempotencyKey(idempotencyKey);
    }

    public IdempotencyRecord save(String idempotencyKey, String requestHash, Payment payment) {
        return idempotencyRepository.save(new IdempotencyRecord(idempotencyKey, requestHash, payment));
    }

    public String hashPaymentRequest(PaymentRequest request, String currency) {
        String canonicalRequest = String.join("|",
                request.payerAccountId().toString(),
                request.merchantAccountId().toString(),
                request.amount().stripTrailingZeros().toPlainString(),
                currency
        );

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonicalRequest.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
