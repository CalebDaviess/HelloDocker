package org.example.product.service;

import org.example.product.dto.ProductRequest;
import org.example.product.entity.Product;
import org.example.product.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductServiceTest {

    private ProductService service;
    private InMemoryProductRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryProductRepository();
        service = new ProductService();
        service.products = repository;
    }

    @Test
    void createsAndListsProducts() {
        ProductRequest request = new ProductRequest(
                "Mechanical keyboard",
                "Compact wireless keyboard",
                new BigDecimal("79.99"),
                15
        );

        Product created = service.create(request);

        assertEquals("Mechanical keyboard", created.getName());
        assertEquals("Compact wireless keyboard", created.getDescription());
        assertEquals(new BigDecimal("79.99"), created.getPrice());
        assertEquals(15, created.getStockQuantity());
        assertEquals(1, service.findAll().size());
    }

    @Test
    void updatesExistingProductAndReturnsNullWhenMissing() {
        Product existing = service.create(new ProductRequest(
                "USB-C Hub",
                "6-in-1 adapter",
                new BigDecimal("24.50"),
                8
        ));

        Product updated = service.update(1L, new ProductRequest(
                "USB-C Pro Hub",
                "8-in-1 adapter",
                new BigDecimal("34.99"),
                12
        ));

        assertNotNull(updated);
        assertEquals("USB-C Pro Hub", existing.getName());
        assertEquals(12, existing.getStockQuantity());
        assertNull(service.update(999L, new ProductRequest(
                "Missing",
                "Does not exist",
                new BigDecimal("9.99"),
                1
        )));
    }

    @Test
    void deletesExistingProductAndReturnsFalseWhenMissing() {
        service.create(new ProductRequest(
                "Monitor stand",
                "Aluminium riser",
                new BigDecimal("45.00"),
                4
        ));

        assertTrue(service.delete(1L));
        assertNull(service.findById(1L));
        assertFalse(service.delete(1L));
    }

    private static final class InMemoryProductRepository extends ProductRepository {
        private final Map<Long, Product> store = new LinkedHashMap<>();
        private long nextId = 1L;

        @Override
        public List<Product> listAll() {
            return new ArrayList<>(store.values());
        }

        @Override
        public Product findById(Long id) {
            return store.get(id);
        }

        @Override
        public void persist(Product entity) {
            store.put(nextId++, entity);
        }

        @Override
        public void delete(Product entity) {
            store.values().removeIf(item -> item == entity);
        }
    }
}
