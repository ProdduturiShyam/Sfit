package com.sfit.service;

import com.sfit.dto.checkout.*;
import com.sfit.exception.ResourceNotFoundException;
import com.sfit.model.Order;
import com.sfit.model.OrderItem;
import com.sfit.model.Product;
import com.sfit.repository.OrderRepository;
import com.sfit.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final SecureRandom random = new SecureRandom();

    public CheckoutService(OrderRepository orderRepository, ProductRepository productRepository) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
    }

    @Transactional
    public CheckoutResponse processCheckout(CheckoutRequest request, String userId) {
        List<CheckoutItemDto> items = request.getItems();
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Cart cannot be empty");
        }
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("Authenticated user is required to place an order");
        }

        // Resolve authoritative catalog prices where product ID exists in DB to prevent price tampering
        List<OrderItem> orderEntities = items.stream().map(i -> {
            double unitPrice = i.getPrice() != null ? i.getPrice() : 0.0;
            if (i.getId() != null && !i.getId().isBlank()) {
                Product catalogProduct = productRepository.findById(i.getId()).orElse(null);
                if (catalogProduct != null && catalogProduct.getPrice() != null) {
                    unitPrice = catalogProduct.getPrice();
                }
            }
            if (unitPrice <= 0) {
                throw new IllegalArgumentException("Item price must be greater than zero");
            }
            int qty = i.getQuantity() != null && i.getQuantity() > 0 ? i.getQuantity() : 1;

            return OrderItem.builder()
                    .productId(i.getId())
                    .name(i.getName() != null && !i.getName().isBlank() ? i.getName() : "SFit Garment")
                    .size(i.getSelectedSize() != null ? i.getSelectedSize() : "M")
                    .price(unitPrice)
                    .quantity(qty)
                    .image(i.getImage())
                    .build();
        }).collect(Collectors.toList());

        double subtotal = orderEntities.stream()
                .mapToDouble(i -> i.getPrice() * i.getQuantity())
                .sum();

        double gstRate = 0.18;
        long totalGst = Math.round(subtotal * gstRate);
        long cgst = Math.round(totalGst / 2.0);
        long sgst = Math.round(totalGst / 2.0);

        long shippingCharge = subtotal >= 1999 ? 0 : 99;
        double grandTotal = subtotal + totalGst + shippingCharge;

        String orderId = "SF-IND-" + (100000 + random.nextInt(900000));
        LocalDate deliveryDate = LocalDate.now().plusDays(4);
        String formattedDeliveryDate = deliveryDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH));

        CheckoutCustomerDto customer = request.getCustomer() != null ? request.getCustomer() : new CheckoutCustomerDto();
        String paymentMethod = request.getPaymentMethod() != null ? request.getPaymentMethod() : "UPI";
        String upiId = "UPI".equalsIgnoreCase(paymentMethod)
                ? (request.getUpiId() != null && !request.getUpiId().isBlank() ? request.getUpiId() : "user@upi")
                : null;

        String nowIso = Instant.now().toString();
        Order order = Order.builder()
                .orderId(orderId)
                .userId(userId)
                .status("CONFIRMED")
                .timestamp(nowIso)
                .customerName(customer.getFullName())
                .customerPhone(customer.getPhone())
                .customerCity(customer.getCity())
                .customerPincode(customer.getPincode())
                .paymentMethod(paymentMethod)
                .upiId(upiId)
                .subtotal(subtotal)
                .totalGst((double) totalGst)
                .cgst((double) cgst)
                .sgst((double) sgst)
                .shippingCharge((double) shippingCharge)
                .grandTotal(grandTotal)
                .deliveryEstimate(formattedDeliveryDate)
                .items(orderEntities)
                .build();

        orderRepository.save(order);
        log.info("[SFit Checkout] Order {} created for user {}. Total: ₹{}", orderId, userId, grandTotal);

        return toResponse(order, customer);
    }

    @Transactional(readOnly = true)
    public List<CheckoutResponse> getOrdersForUser(String userId) {
        return orderRepository.findByUserIdOrderByTimestampDesc(userId).stream()
                .map(o -> toResponse(o, null))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public CheckoutResponse getOrderForUser(String orderId, String userId, boolean isAdmin) {
        Order order = orderRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (!isAdmin && !order.getUserId().equals(userId)) {
            throw new AccessDeniedException("You are not authorized to access this order");
        }
        return toResponse(order, null);
    }

    @Transactional(readOnly = true)
    public List<CheckoutResponse> getAllOrders() {
        return orderRepository.findAll().stream()
                .map(o -> toResponse(o, null))
                .collect(Collectors.toList());
    }

    private CheckoutResponse toResponse(Order order, CheckoutCustomerDto originalCustomer) {
        CheckoutCustomerDto customerDto = originalCustomer != null ? originalCustomer : CheckoutCustomerDto.builder()
                .fullName(order.getCustomerName())
                .phone(order.getCustomerPhone())
                .city(order.getCustomerCity())
                .pincode(order.getCustomerPincode())
                .build();

        long totalGst = order.getTotalGst() != null ? Math.round(order.getTotalGst()) : 0L;
        long cgst = order.getCgst() != null ? Math.round(order.getCgst()) : 0L;
        long sgst = order.getSgst() != null ? Math.round(order.getSgst()) : 0L;
        long shippingCharge = order.getShippingCharge() != null ? Math.round(order.getShippingCharge()) : 0L;

        InvoiceDto invoice = InvoiceDto.builder()
                .currency("₹")
                .itemsCount(order.getItems() != null ? order.getItems().size() : 0)
                .subtotal(order.getSubtotal() != null ? order.getSubtotal() : 0.0)
                .gstRate("18%")
                .cgst(cgst)
                .sgst(sgst)
                .totalGst(totalGst)
                .shippingCharge(shippingCharge)
                .grandTotal(order.getGrandTotal() != null ? order.getGrandTotal() : 0.0)
                .build();

        PaymentDetailsDto paymentDetails = PaymentDetailsDto.builder()
                .method(order.getPaymentMethod())
                .upiId(order.getUpiId())
                .transactionStatus("SUCCESS")
                .gateway("Mock Razorpay / UPI Express")
                .build();

        List<ReceiptItemDto> receiptItems = order.getItems().stream().map(i -> ReceiptItemDto.builder()
                .id(i.getProductId())
                .name(i.getName())
                .size(i.getSize())
                .price(i.getPrice())
                .quantity(i.getQuantity())
                .image(i.getImage())
                .build()).collect(Collectors.toList());

        return CheckoutResponse.builder()
                .success(true)
                .orderId(order.getOrderId())
                .status(order.getStatus())
                .timestamp(order.getTimestamp())
                .customer(customerDto)
                .paymentDetails(paymentDetails)
                .invoice(invoice)
                .items(receiptItems)
                .deliveryEstimate(order.getDeliveryEstimate())
                .build();
    }
}
