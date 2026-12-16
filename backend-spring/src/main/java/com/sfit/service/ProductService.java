package com.sfit.service;

import com.sfit.exception.ResourceNotFoundException;
import com.sfit.model.Product;
import com.sfit.repository.ProductRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Cacheable(value = "products", key = "(#category ?: 'ALL') + '|' + (#search ?: '') + '|' + (#sort ?: '')", sync = true)
    public List<Product> getProducts(String category, String search, String sort) {
        String normalizedCategory = (category == null || category.isBlank()) ? "" : category.trim();
        String normalizedSearch = (search == null || search.isBlank()) ? "" : search.trim();

        List<Product> products = new ArrayList<>(
                productRepository.searchProducts(normalizedCategory, normalizedSearch)
        );

        if ("price-low".equalsIgnoreCase(sort)) {
            products.sort(Comparator.comparing(p -> p.getPrice() != null ? p.getPrice() : 0.0));
        } else if ("price-high".equalsIgnoreCase(sort)) {
            products.sort(Comparator.comparing((Product p) -> p.getPrice() != null ? p.getPrice() : 0.0).reversed());
        } else if ("rating".equalsIgnoreCase(sort)) {
            products.sort(Comparator.comparing((Product p) -> p.getRating() != null ? p.getRating() : 0.0).reversed());
        }

        return products;
    }

    @Cacheable(value = "productById", key = "#id", sync = true)
    public Product getProductById(String id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    }

    @Cacheable(value = "allProducts", sync = true)
    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }
}
