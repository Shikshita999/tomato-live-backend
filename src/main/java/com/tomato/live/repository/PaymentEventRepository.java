package com.tomato.live.repository;

import com.tomato.live.entity.PaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, String> {
    List<PaymentEvent> findByOrderId(String orderId);
}
