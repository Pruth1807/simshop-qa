package com.simshop;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ProductController {

    enum Category { PLAN, ACCESSORY }

    record Product(long id, String sku, String name, String description, Category category,
                   int priceCents, int stock) {
    }

    record StockLevel(@NotNull @Min(0) @Max(10_000) Integer stock) {
    }

    private final JdbcClient db;

    ProductController(JdbcClient db) {
        this.db = db;
    }

    @GetMapping("/api/products")
    List<Product> list(@RequestParam(required = false) Category category,
                       @RequestParam(defaultValue = "") String search) {
        return db.sql("""
                SELECT * FROM products
                WHERE (CAST(:category AS text) IS NULL OR category = :category)
                  AND strpos(lower(name || ' ' || description), lower(:search)) > 0
                ORDER BY id
                """)
                .param("category", category == null ? null : category.name(), java.sql.Types.VARCHAR)
                .param("search", search.strip())
                .query(Product.class).list();
    }

    @GetMapping("/api/products/{id}")
    Product get(@PathVariable long id) {
        return db.sql("SELECT * FROM products WHERE id = ?").param(id)
                .query(Product.class).optional().orElseThrow(() -> ApiException.notFound("Product"));
    }

    @PutMapping("/api/admin/products/{id}/stock")
    Product setStock(@PathVariable long id, @Valid @RequestBody StockLevel body) {
        db.sql("UPDATE products SET stock = ? WHERE id = ?").params(body.stock(), id).update();
        return get(id);
    }
}
