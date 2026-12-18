package com.sfit.controller;

import com.sfit.dto.checkout.CheckoutResponse;
import com.sfit.repository.OrderRepository;
import com.sfit.repository.ProductRepository;
import com.sfit.repository.UserRepository;
import com.sfit.service.CheckoutService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'CO_ADMIN')")
public class AdminController {

    private final CheckoutService checkoutService;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;

    public AdminController(
            CheckoutService checkoutService,
            UserRepository userRepository,
            ProductRepository productRepository,
            OrderRepository orderRepository) {
        this.checkoutService = checkoutService;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
    }

    @GetMapping("/orders")
    public ResponseEntity<Map<String, Object>> listAllOrders() {
        List<CheckoutResponse> orders = checkoutService.getAllOrders();
        return ResponseEntity.ok(Map.of("success", true, "count", orders.size(), "orders", orders));
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getStats() {
        return ResponseEntity.ok(Map.of(
                "success", true,
                "users", userRepository.count(),
                "products", productRepository.count(),
                "orders", orderRepository.count()
        ));
    }
}
