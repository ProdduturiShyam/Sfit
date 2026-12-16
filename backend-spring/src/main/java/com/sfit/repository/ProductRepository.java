package com.sfit.repository;

import com.sfit.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProductRepository extends JpaRepository<Product, String> {

    /**
     * Normalizes nullable filter parameters to empty strings before running the JPQL query
     * so PostgreSQL (Neon) never evaluates {@code LOWER(NULL)} on an untyped parameter.
     */
    default List<Product> searchProducts(String category, String search) {
        String normalizedCategory = category == null ? "" : category.trim();
        String normalizedSearch = search == null ? "" : search.trim();
        return searchProductsNonNull(normalizedCategory, normalizedSearch);
    }

    @Query("SELECT DISTINCT p FROM Product p LEFT JOIN p.tags t WHERE " +
           "(:category = '' OR :category = 'All' OR LOWER(p.category) = LOWER(:category)) AND " +
           "(:search = '' OR " +
           " LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(p.description) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(p.brand) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(t) LIKE LOWER(CONCAT('%', :search, '%')))")
    List<Product> searchProductsNonNull(@Param("category") String category, @Param("search") String search);

    List<Product> findByGenderIgnoreCase(String gender);
}
