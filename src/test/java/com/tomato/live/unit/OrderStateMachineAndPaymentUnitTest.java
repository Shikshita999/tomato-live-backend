package com.tomato.live.unit;

import com.tomato.live.entity.OrderStatus;
import com.tomato.live.payment.HmacSignatureVerifier;
import com.tomato.live.util.GeoUtils;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrderStateMachineAndPaymentUnitTest {

    @Test
    void orderStateMachineAllowsLegalTransitionsAndBlocksIllegalOnes() {
        assertThat(OrderStatus.PLACED.canTransitionTo(OrderStatus.ACCEPTED)).isTrue();
        assertThat(OrderStatus.PLACED.canTransitionTo(OrderStatus.CANCELLED)).isTrue();
        assertThat(OrderStatus.PLACED.canTransitionTo(OrderStatus.DELIVERED)).isFalse();
        assertThat(OrderStatus.PLACED.canTransitionTo(OrderStatus.PICKED_UP)).isFalse();

        assertThat(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.READY)).isTrue();
        assertThat(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.CANCELLED)).isTrue();
        assertThat(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.DELIVERED)).isFalse();

        assertThat(OrderStatus.READY.canTransitionTo(OrderStatus.PICKED_UP)).isTrue();
        assertThat(OrderStatus.READY.canTransitionTo(OrderStatus.CANCELLED)).isTrue();

        assertThat(OrderStatus.PICKED_UP.canTransitionTo(OrderStatus.DELIVERED)).isTrue();
        assertThat(OrderStatus.PICKED_UP.canTransitionTo(OrderStatus.CANCELLED)).isFalse();

        assertThat(OrderStatus.DELIVERED.canTransitionTo(OrderStatus.CANCELLED)).isFalse();
        assertThat(OrderStatus.CANCELLED.canTransitionTo(OrderStatus.ACCEPTED)).isFalse();
    }

    @Test
    void hmacSignatureVerifierAcceptsValidSignatureAndRejectsTamperedPayload() {
        HmacSignatureVerifier verifier = new HmacSignatureVerifier("whsec_aiopen_r2_test");
        String payload = "{\"id\":\"evt_1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"ord-1\",\"amount\":100}}";
        String sig = verifier.computeHexSignature(payload);

        assertThat(verifier.isValid(payload, sig)).isTrue();
        assertThat(verifier.isValid(payload, "sha256=" + sig)).isTrue();
        assertThat(verifier.isValid(payload, "invalid_signature")).isFalse();
        assertThat(verifier.isValid(payload.replace("100", "999"), sig)).isFalse();
    }

    @Test
    void haversineDistanceAndEtaAreReasonable() {
        double dist = GeoUtils.haversineKm(12.9716, 77.5946, 12.9352, 77.6245);
        assertThat(dist).isBetween(4.5, 6.0);
        assertThat(GeoUtils.estimateTravelMinutes(dist)).isBetween(10, 16);
    }
}
