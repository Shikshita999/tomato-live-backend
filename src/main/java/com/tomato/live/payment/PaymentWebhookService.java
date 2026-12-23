package com.tomato.live.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.dto.PaymentWebhookDto.PaymentWebhookRequest;
import com.tomato.live.dto.PaymentWebhookDto.PaymentWebhookResponse;
import com.tomato.live.entity.Order;
import com.tomato.live.entity.PaymentEvent;
import com.tomato.live.entity.PaymentStatus;
import com.tomato.live.exception.BadRequestException;
import com.tomato.live.exception.InvalidSignatureException;
import com.tomato.live.exception.ResourceNotFoundException;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.repository.PaymentEventRepository;
import com.tomato.live.tracking.TrackingService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

@Service
public class PaymentWebhookService {

    private final HmacSignatureVerifier signatureVerifier;
    private final PaymentEventRepository paymentEventRepository;
    private final OrderRepository orderRepository;
    private final TrackingService trackingService;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final TransactionTemplate transactionTemplate;

    public PaymentWebhookService(HmacSignatureVerifier signatureVerifier,
                                 PaymentEventRepository paymentEventRepository,
                                 OrderRepository orderRepository,
                                 TrackingService trackingService,
                                 ObjectMapper objectMapper,
                                 Validator validator,
                                 PlatformTransactionManager transactionManager) {
        this.signatureVerifier = signatureVerifier;
        this.paymentEventRepository = paymentEventRepository;
        this.orderRepository = orderRepository;
        this.trackingService = trackingService;
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public PaymentWebhookResponse processWebhook(String rawPayload, String signatureHeader) {
        if (!signatureVerifier.isValid(rawPayload, signatureHeader)) {
            throw new InvalidSignatureException("Invalid or missing X-Signature HMAC-SHA256 header");
        }

        PaymentWebhookRequest request;
        try {
            request = objectMapper.readValue(rawPayload, PaymentWebhookRequest.class);
        } catch (Exception e) {
            throw new BadRequestException("MALFORMED_WEBHOOK_PAYLOAD", "Unable to parse payment webhook JSON");
        }

        Set<ConstraintViolation<PaymentWebhookRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new BadRequestException("VALIDATION_ERROR", violations.iterator().next().getMessage());
        }

        Optional<PaymentEvent> existing = paymentEventRepository.findById(request.id());
        if (existing.isPresent()) {
            PaymentEvent event = existing.get();
            return new PaymentWebhookResponse(event.getEventId(), event.getOrderId(), "ALREADY_PROCESSED", true);
        }

        try {
            PaymentWebhookResponse response = transactionTemplate.execute(status -> {
                Order order = orderRepository.findByIdForUpdate(request.data().orderId())
                        .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + request.data().orderId()));

                if (request.data().amount().compareTo(order.getAmount()) != 0) {
                    throw new BadRequestException("AMOUNT_MISMATCH",
                            "Webhook amount " + request.data().amount() + " does not match order amount " + order.getAmount());
                }

                String outcomeStatus;
                if ("payment.succeeded".equalsIgnoreCase(request.type())) {
                    if (order.getPaymentStatus() == PaymentStatus.PAID) {
                        paymentEventRepository.save(new PaymentEvent(
                                request.id(), order.getId(), request.type(), request.data().amount(), "DUPLICATE_ORDER_PAID"
                        ));
                        return new PaymentWebhookResponse(request.id(), order.getId(), "ALREADY_PAID", true);
                    }
                    order.setPaymentStatus(PaymentStatus.PAID);
                    order.setPaidAt(Instant.now());
                    orderRepository.save(order);
                    outcomeStatus = "PAID";
                } else {
                    if (order.getPaymentStatus() == PaymentStatus.PENDING) {
                        order.setPaymentStatus(PaymentStatus.FAILED);
                        orderRepository.save(order);
                    }
                    outcomeStatus = "PAYMENT_NOT_SUCCEEDED";
                }

                paymentEventRepository.save(new PaymentEvent(
                        request.id(), order.getId(), request.type(), request.data().amount(), outcomeStatus
                ));

                return new PaymentWebhookResponse(request.id(), order.getId(), outcomeStatus, false);
            });

            if (response != null && !response.duplicate()) {
                trackingService.publishOrderUpdate(response.orderId());
            }
            return response;
        } catch (DataIntegrityViolationException ex) {
            return new PaymentWebhookResponse(request.id(), request.data().orderId(), "ALREADY_PROCESSED", true);
        }
    }
}
