package com.sfit;

import com.sfit.model.Order;
import com.sfit.model.OrderItem;
import com.sfit.model.Product;
import com.sfit.model.User;
import com.sfit.repository.OrderRepository;
import com.sfit.repository.ProductRepository;
import com.sfit.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class RepositoryDatabaseTest {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Test
    void productSearchQueryFiltersByCategoryAndKeywordAcrossTags() {
        Product p1 = Product.builder()
                .id("p_shirt_1")
                .name("Oxford Cotton Shirt")
                .brand("Roadster")
                .gender("Men")
                .category("Men's Shirts")
                .price(899.0)
                .tags(List.of("Slim Fit", "Officewear"))
                .build();
        Product p2 = Product.builder()
                .id("p_top_1")
                .name("Floral Summer Top")
                .brand("Zara")
                .gender("Women")
                .category("Women's Tops")
                .price(1499.0)
                .tags(List.of("Casual"))
                .build();
        productRepository.saveAllAndFlush(List.of(p1, p2));

        List<Product> all = productRepository.searchProducts(null, null);
        assertEquals(2, all.size());

        List<Product> shirts = productRepository.searchProducts("Men's Shirts", null);
        assertEquals(1, shirts.size());
        assertEquals("p_shirt_1", shirts.get(0).getId());

        List<Product> byTag = productRepository.searchProducts(null, "officewear");
        assertEquals(1, byTag.size());
        assertEquals("p_shirt_1", byTag.get(0).getId());

        List<Product> women = productRepository.findByGenderIgnoreCase("women");
        assertEquals(1, women.size());
        assertEquals("p_top_1", women.get(0).getId());
    }

    @Test
    void userPhoneNumberMustBeUnique() {
        User u1 = User.builder()
                .id("u_1")
                .phoneNumber("9999900001")
                .name("User One")
                .role("USER")
                .build();
        userRepository.saveAndFlush(u1);

        User duplicate = User.builder()
                .id("u_2")
                .phoneNumber("9999900001")
                .name("User Two")
                .role("USER")
                .build();

        assertThrows(DataIntegrityViolationException.class, () -> userRepository.saveAndFlush(duplicate));
    }

    @Test
    void orderPersistsItemsWithCascadeAndRequiresUserId() {
        OrderItem item = OrderItem.builder()
                .productId("p1")
                .name("Denim Shirt")
                .size("L")
                .price(999.0)
                .quantity(2)
                .build();

        Order order = Order.builder()
                .orderId("SF-IND-999111")
                .userId("usr_owner_1")
                .status("CONFIRMED")
                .timestamp("2026-12-14T10:00:00Z")
                .grandTotal(2358.0)
                .items(List.of(item))
                .build();
        orderRepository.saveAndFlush(order);

        List<Order> ownerOrders = orderRepository.findByUserIdOrderByTimestampDesc("usr_owner_1");
        assertEquals(1, ownerOrders.size());
        assertEquals(1, ownerOrders.get(0).getItems().size());
        assertEquals("Denim Shirt", ownerOrders.get(0).getItems().get(0).getName());

        assertTrue(orderRepository.findByUserIdOrderByTimestampDesc("usr_other").isEmpty());

        Order invalidOrder = Order.builder()
                .orderId("SF-IND-999222")
                .status("CONFIRMED")
                .grandTotal(100.0)
                .build(); // missing userId (nullable=false)
        assertThrows(DataIntegrityViolationException.class, () -> orderRepository.saveAndFlush(invalidOrder));
    }
}
