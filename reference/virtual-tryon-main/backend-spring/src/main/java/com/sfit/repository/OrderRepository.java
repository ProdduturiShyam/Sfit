package com.sfit.repository;

import com.sfit.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, String> {
    List<Order> findByUserIdOrderByTimestampDesc(String userId);
    Optional<Order> findByOrderId(String orderId);
}
