package com.sfit.controller;

import com.sfit.dto.checkout.CheckoutResponse;
import com.sfit.security.AuthenticatedUser;
import com.sfit.service.CheckoutService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final CheckoutService checkoutService;

    public OrderController(CheckoutService checkoutService) {
        this.checkoutService = checkoutService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getMyOrders(@AuthenticationPrincipal AuthenticatedUser authUser) {
        List<CheckoutResponse> orders = checkoutService.getOrdersForUser(authUser.userId());
        return ResponseEntity.ok(Map.of(
                "success", true,
                "count", orders.size(),
                "orders", orders
        ));
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<Map<String, Object>> getOrderById(
            @PathVariable String orderId,
            @AuthenticationPrincipal AuthenticatedUser authUser) {
        boolean isAdmin = "ADMIN".equalsIgnoreCase(authUser.role())
                || "CO_ADMIN".equalsIgnoreCase(authUser.role());
        CheckoutResponse order = checkoutService.getOrderForUser(orderId, authUser.userId(), isAdmin);
        return ResponseEntity.ok(Map.of(
                "success", true,
                "order", order
        ));
    }
}
